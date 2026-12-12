package com.roms.service;

import com.roms.model.*;
import com.roms.repository.*;
import com.roms.enums.*;
import com.roms.database.TransactionManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

public class BillingService {

    private final AuthenticationService authenticationService;

    private final TableVisitRepository visitRepository;
    private final OrderRepository orderRepository;

    // Standard tax rate assumed for our application.
    private static final BigDecimal TAX_RATE = new BigDecimal("0.13");

    public BillingService(
            TableVisitRepository visitRepository,
            OrderRepository orderRepository,
            AuthenticationService authenticationService) {

        this.visitRepository = visitRepository;
        this.orderRepository = orderRepository;
        this.authenticationService = java.util.Objects.requireNonNull(authenticationService);
    }

    // RETRIEVAL AND VALIDATION

    // Returns the bill which has been generated for this visit.
    public Bill getBill(int visitId) {

        requireBillingAccess();

        TableVisit visit = getVisitById(visitId);

        if (visit.getBill() == null) {
            throw new IllegalStateException("Visit does not have a finalised bill");
        }

        return visit.getBill();
    }

    // Loads the visit for billing purposes.
    private TableVisit getVisitById(int visitId) {

        return visitRepository
                .findById(visitId)
                .orElseThrow(() -> new IllegalArgumentException("Customer visit does not exist"));
    }

    // Before returning the complete order list, including cancelled orders, it validates the
    // customer visit and its orders. At least one order must not be cancelled.
    private List<Order> getOrdersForBilling(TableVisit visit) {

        if (!visit.isOpen()) {
            throw new IllegalStateException("Visit has already been closed");
        }

        List<Order> orders = orderRepository.findByVisitId(visit.getVisitId());

        // Keep track of order IDs to prevent the same order from being
        // included in the bill twice.
        Set<Integer> orderIds = new HashSet<>();

        boolean hasBillableOrder = false;

        for (Order order : orders) {

            if (order == null || order.getVisit().getVisitId() != visit.getVisitId()) {
                throw new IllegalStateException("Order does not belong to this visit");
            }

            // Set.add() will return false if the order ID is in the set. Rejecting the order
            // list will avoid overcharging the user.
            if (!orderIds.add(order.getOrderId())) {
                throw new IllegalStateException("Duplicate order found during billing");
            }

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

    // FINANCIAL CALCULATIONS

    // Sums non-canceled visit order subtotals.
    private BigDecimal calculateSubtotal(List<Order> orders) {

        BigDecimal subtotal = BigDecimal.ZERO;

        for (Order order : orders) {

            if (order.getStatus() != OrderStatus.CANCELLED) {

                subtotal = subtotal.add(order.calculateSubtotal());
            }
        }
        return subtotal;
    }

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
            discountAmount = subtotal.multiply(discount.getValue()).movePointLeft(2);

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

    // After discounts, the tax on the subtotal is calculated and the amount is rounded to the
    // nearest cent.
    private BigDecimal calculateTax(BigDecimal discountedSubtotal) {

        BigDecimal taxAmount = discountedSubtotal.multiply(TAX_RATE);

        return taxAmount.setScale(2, RoundingMode.HALF_UP);
    }

    // Calculates the total visit subtotal, discount, tax and total bill amount.
    private Bill calculateBill(TableVisit visit, List<Order> orders) {

        BigDecimal subtotal = calculateSubtotal(orders);

        BigDecimal discountAmount = calculateDiscount(subtotal, visit.getDiscount());

        // Tax is calculated on the subtotal less discount. If subtotal is $50 and discount is
        // $5, then tax at 13% is applied on $45 which is $5.85.
        BigDecimal discountedSubtotal = subtotal.subtract(discountAmount);

        BigDecimal taxAmount = calculateTax(discountedSubtotal);

        BigDecimal total = discountedSubtotal.add(taxAmount);

        return new Bill(subtotal, discountAmount, taxAmount, total);
    }

    // Calculates and returns the visit bill, without taking payment and without closing the
    // visit.
    public Bill previewBill(int visitId) {

        requireBillingAccess();

        return TransactionManager.inTransaction(() -> {
            TableVisit visit = getVisitById(visitId);

            List<Order> orders = getOrdersForBilling(visit);

            return calculateBill(visit, orders);
        });
    }

    // Saves the final bill and records payment for the visit's non-cancelled orders.

    public Bill finaliseBill(int visitId) {

        requireBillingAccess();

        /*
        The order payments, the visit closure, and the final bill are all stored in the same
        transaction. The previous order updates are rolled back if saving the bill fails.
        */
        return TransactionManager.inTransaction(() -> {
            TableVisit visit = getVisitById(visitId);

            List<Order> orders = getOrdersForBilling(visit);

            Bill bill = calculateBill(visit, orders);

            LocalDateTime closedAt = LocalDateTime.now();

            // TableVisit verifies that the combined subtotal of non-cancelled orders matches
            // the bill's subtotal and that they are eligible for payment before marking them as
            // paid.
            visit.finaliseBill(bill, orders, closedAt);

            for (Order order : orders) {
                if (order.getStatus() != OrderStatus.CANCELLED) {
                    orderRepository.update(order);
                }
            }

            visitRepository.update(visit);

            return bill;
        });
    }

    // Only waiters and managers can perform these operations.
    private void requireBillingAccess() {

        authenticationService.requireRole(UserRole.WAITER, UserRole.MANAGER);
    }
}
