package com.roms.service;

import com.roms.model.*;
import com.roms.repository.*;
import com.roms.enums.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

public class BillingService {

    private final TableVisitRepository visitRepository;
    private final OrderRepository orderRepository;

    // Standard tax rate assumed for our application.
    private static final BigDecimal TAX_RATE = new BigDecimal("0.13");

    public BillingService(
            TableVisitRepository visitRepository,
            OrderRepository orderRepository) {

        this.visitRepository = visitRepository;
        this.orderRepository = orderRepository;

    }

    /*
        ==============================
            RETRIEVAL AND VALIDATION
        ==============================
    */

    // -------- Get Finalised Bill --------

    public Bill getBill(int visitId) {

        // Retrieve the customer visit.
        TableVisit visit = getVisitById(visitId);

        // Ensure that a finalised bill exists for this visit.
        if (visit.getBill() == null) {
            throw new IllegalStateException("Visit does not have a finalised bill");
        }

        // Return the previously finalised bill.
        return visit.getBill();
    }

    // -------- Get Visit By ID --------

    private TableVisit getVisitById(int visitId) {

        // Retrieve the customer visit and verify that it exists.
        return visitRepository.findById(visitId).orElseThrow(
                () -> new IllegalArgumentException("Customer visit does not exist"));

    }

    // -------- Get Orders For Billing --------

    private List<Order> getOrdersForBilling(TableVisit visit) {

        // Prevent generating a new bill for a closed visit.
        if (!visit.isOpen()) {
            throw new IllegalStateException("Visit has already been closed");
        }

        // Retrieve every order belonging to the visit.
        List<Order> orders = orderRepository.findByVisitId(visit.getVisitId());

        // Keep track of order IDs to prevent the same order from being
        // included in the bill twice.
        Set<Integer> orderIds = new HashSet<>();

        // Determine whether the visit contains at least one non-cancelled order.
        // Initially assume that the visit contains no orders that require payment.
        boolean hasBillableOrder = false;

        for (Order order : orders) {

            // Ensure that each order belongs to the requested visit.
            if (order == null ||
                    order.getVisit().getVisitId() != visit.getVisitId()) {
                throw new IllegalStateException("Order does not belong to this visit");
            }

            // Prevent the same order from being included in the bill multiple times
            // in the combined bill
            if (!orderIds.add(order.getOrderId())) {
                throw new IllegalStateException("Duplicate order found during billing");
            }

            // Cancelled orders do not require payment.
            if (order.getStatus() != OrderStatus.CANCELLED) {
                hasBillableOrder = true;
            }
        }

        // Visits containing no orders or only cancelled orders should
        // be closed without generating a bill.
        if (!hasBillableOrder) {
            throw new IllegalStateException("Visit contains no billable orders");
        }

        return orders;
    }


    /*
        ==============================
            FINANCIAL CALCULATIONS
        ==============================
    */

    // -------- Calculate Combined Subtotal --------

    private BigDecimal calculateSubtotal(List<Order> orders) {

        BigDecimal subtotal = BigDecimal.ZERO;

        // Go through every order belonging to the visit.
        for (Order order : orders) {

            // Exclude cancelled orders from the combined subtotal.
            if (order.getStatus() != OrderStatus.CANCELLED) {

                // Add the individual order's subtotal.
                subtotal = subtotal.add(order.calculateSubtotal());
            }
        }
        return subtotal;
    }

    // -------- Calculate Discount Amount --------

    private BigDecimal calculateDiscount(BigDecimal subtotal, Discount discount) {

        // If no discount has been applied, the discount amount is zero.
        if (discount == null) {
            return BigDecimal.ZERO;
        }

        BigDecimal discountAmount;

        // Calculate a percentage-based discount.
        if (discount.getType() == DiscountType.PERCENTAGE) {

            // For example: a 10% discount on a $50 subtotal results in a
            // discount amount of $5
            // movePointLeft(2) moves the decimal point to the left by 2
            // positions. For example, 125.5 becomes 1.255
            // Equivalent to .divide(100) or divide by 100 in this case.
            // Also avoids the IntelliJ warning.
            discountAmount = subtotal.multiply(
                    discount.getValue()).movePointLeft(2);

        } else {

            // For fixed discounts, the value itself represents
            // the amount to be deducted.
            discountAmount = discount.getValue();
        }

        // Round the discount amount to two decimal places (nearest cent).
        // setScale( n, RoundingMode.HALF_UP)
        // n : number of digits to appear after decimal,
        // RoundingMode.HALF_UP: After n digits, if the first discarded
        // digit is 5 or greater, round up, otherwise round down
        // For example, n = 2, amount = 1.224 -> 1.22 (round down due to 4)
        // n = 3, amount = 2.9947 -> 2.995 (round up due to 7)
        discountAmount = discountAmount.setScale(2, RoundingMode.HALF_UP);

        // Prevent the discount amount from exceeding the subtotal.
        // .min: Compares two values and returns whichever is smaller
        // Used to prevent a negative balance
        // For example: discount = $15, subtotal = $75, .min returns $15
        // discount = $35, subtotal = $25, .min returns $25
        return discountAmount.min(subtotal);
    }

    // -------- Calculate Tax Amount --------

    private BigDecimal calculateTax(
            BigDecimal discountedSubtotal) {

        // Calculate tax using the subtotal after discounts.
        BigDecimal taxAmount =
                discountedSubtotal.multiply(TAX_RATE);

        // Round the tax amount to two decimal places.
        return taxAmount.setScale(2, RoundingMode.HALF_UP);
    }

    // -------- Calculate Combined Bill --------

    private Bill calculateBill(TableVisit visit, List<Order> orders) {

        // Calculate the combined subtotal of all non-cancelled orders
        // belonging to the visit.
        BigDecimal subtotal = calculateSubtotal(orders);

        // Calculate the discount applied to the visit.
        BigDecimal discountAmount = calculateDiscount(subtotal, visit.getDiscount());

        // Subtract the discount before calculating tax.
        BigDecimal discountedSubtotal = subtotal.subtract(discountAmount);

        // Calculate the applicable tax on the discounted subtotal
        BigDecimal taxAmount = calculateTax(discountedSubtotal);

        // Calculate the final amount payable by the customer.
        BigDecimal total = discountedSubtotal.add(taxAmount);

        // Create an immutable financial summary of the visit.
        return new Bill(subtotal, discountAmount, taxAmount, total);
    }

    // -------- Preview Combined Bill --------

    public Bill previewBill(int visitId) {

        // Retrieve the customer visit.
        TableVisit visit = getVisitById(visitId);

        // Retrieve and validate the orders belonging to this customer visit.
        List<Order> orders = getOrdersForBilling(visit);

        // Calculate and return the bill without recording payment
        // or closing the customer visit
        return calculateBill(visit, orders);
    }

    // -------- Finalise Combined Bill --------

    public Bill finaliseBill(int visitId) {

        // Retrieve the customer visit that will be settled.
        TableVisit visit = getVisitById(visitId);

        // Retrieve and validate all orders belonging to the visit.
        List<Order> orders = getOrdersForBilling(visit);

        // Calculate the final financial summary of the visit.
        Bill bill = calculateBill(visit, orders);

        // Record the time at which payment is finalised.
        LocalDateTime closedAt = LocalDateTime.now();

        // Validate every order, mark non-cancelled orders as paid
        // and close the customer visit.
        visit.finaliseBill(bill, orders, closedAt);

        // Persist the updated payment status and closing time
        // of every non-cancelled order.
        for (Order order : orders) {
            if (order.getStatus() != OrderStatus.CANCELLED) {
                orderRepository.update(order);
            }
        }

        // Persist the finalised bill and visit closing time.
        visitRepository.update(visit);

        // Return the finalised bill for receipt generation.
        return bill;
    }

}