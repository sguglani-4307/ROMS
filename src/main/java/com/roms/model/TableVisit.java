package com.roms.model;

import com.roms.enums.OrderStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public class TableVisit {

    private int visitId;
    private final RestaurantTable table;
    private final LocalDateTime openedAt;

    private LocalDateTime closedAt;
    private Discount discount;
    private Bill bill;

    // Create a new customer visit with a temporary ID.
    public TableVisit(RestaurantTable table, LocalDateTime openedAt) {

        this(TemporaryIds.next(), table, openedAt);
    }

    // Initialize a visit using the supplied ID.
    public TableVisit(int visitId, RestaurantTable table, LocalDateTime openedAt) {

        // Every visit must belong to a table and
        // have a valid starting time.
        if (table == null || openedAt == null) {
            throw new IllegalArgumentException("Table and opening time cannot be null");
        }

        if (visitId == 0) {
            throw new IllegalArgumentException("ID cannot be zero");
        }

        this.visitId = visitId;
        this.table = table;
        this.openedAt = openedAt;

        // A newly created visit has not been closed, and no discount
        // or bill has been assigned.
        this.closedAt = null;
        this.discount = null;
        this.bill = null;
    }

    // Replace the temporary ID with the permanent database ID.
    public void assignGeneratedId(int generatedId) {

        if (visitId >= 0 || generatedId <= 0) {
            throw new IllegalStateException("Only a new object can receive a " +
                    "positive generated ID");
        }

        this.visitId = generatedId;
    }

    // -------- Getters --------

    // -------- Getters --------

    public int getVisitId() {
        return visitId;
    }

    public RestaurantTable getTable() {
        return table;
    }

    public LocalDateTime getOpenedAt() {
        return openedAt;
    }

    public LocalDateTime getClosedAt() {
        return closedAt;
    }

    public Discount getDiscount() {
        return discount;
    }

    public Bill getBill() {
        return bill;
    }

    // Check whether the visit is still open.
    public boolean isOpen() {
        return closedAt == null;
    }

    // -------- Assign Discount --------

    public void setDiscount(Discount discount) {

        // Discounts cannot be changed after
        // the visit has been closed.
        if (!isOpen()) {
            throw new IllegalStateException("Cannot change discount for a closed visit");
        }

        // An inactive discount cannot be applied.
        if (discount != null && !discount.isActive()) {
            throw new IllegalArgumentException("Cannot apply an inactive discount");
        }

        // Assigning null removes the existing discount.
        this.discount = discount;
    }

    // -------- Finalise Bill --------

    public void finaliseBill(Bill bill, List<Order> orders, LocalDateTime closedAt) {

        // Ensure that the visit can still be billed.
        if (!isOpen()) {
            throw new IllegalStateException("Visit has already been closed");
        }

        // Ensure that a bill has been provided.
        if (bill == null) {
            throw new IllegalArgumentException("Bill cannot be null");
        }

        // Ensure that the visit is not being closed before it was opened.
        validateClosingTime(closedAt);

        // Calculate the combined subtotal of all orders.
        // This also checks whether every order is ready to be included in the final bill.
        BigDecimal subtotal = validateOrdersForBilling(orders, closedAt);

        // Ensure that the bill includes the correct combined subtotal
        // of all non-cancelled orders.
        if (bill.subtotal().compareTo(subtotal) != 0) {
            throw new IllegalArgumentException("Bill subtotal does not match visit subtotal");
        }

        // All checks have passed. Mark each non-cancelled order as paid and closed.
        for (Order order : orders) {
            if (order.getStatus() != OrderStatus.CANCELLED) {
                order.markPaidAndClose(closedAt);
            }
        }

        // Store the combined bill and close the visit.
        this.bill = bill;
        this.closedAt = closedAt;
    }

    // -------- Validate Orders For Billing --------

    private BigDecimal validateOrdersForBilling(List<Order> orders, LocalDateTime closedAt) {

        if (orders == null || orders.isEmpty()) {
            throw new IllegalArgumentException("Visit must contain orders before billing");
        }

        BigDecimal subtotal = BigDecimal.ZERO;

        // Check whether the visit contains at least one non-cancelled order.
        boolean hasBillableOrder = false;

        for (Order order : orders) {

            // Ensure that every provided order belongs to the current visit.
            validateOrderOwnership(order);

            // Cancelled orders are excluded from the bill.
            if (order.getStatus() == OrderStatus.CANCELLED) {

                // The visit cannot be closed before the order was cancelled.
                if (closedAt.isBefore(order.getClosedAt())) {
                    throw new IllegalArgumentException("Visit cannot close " +
                            "before an order was cancelled");
                }
                continue;
            }

            // Ensure that the order has been served, has not been paid and can be closed.
            order.validatePaymentAndClosing(closedAt);

            // Add the order's subtotal to the combined subtotal of the visit.
            subtotal = subtotal.add(order.calculateSubtotal());

            hasBillableOrder = true;
        }

        // A visit containing only cancelled orders does not require a bill.
        if (!hasBillableOrder) {
            throw new IllegalStateException("Visit contains no billable orders");
        }

        return subtotal;
    }

    // -------- Close Visit Without Payment --------
    // In case a customer leaves without ordering anything
    // or cancels it before preparation begins
    public void closeWithoutBill(List<Order> orders, LocalDateTime closedAt) {

        // A visit cannot be closed more than once.
        if (!isOpen()) {
            throw new IllegalStateException("Visit has already been closed");
        }

        validateClosingTime(closedAt);

        // An empty list is permitted, but the list itself must not be null.
        if (orders == null) {
            throw new IllegalArgumentException("Order list cannot be null");
        }

        // A visit can be closed without payment only if every order
        // belonging to it was cancelled.
        for (Order order : orders) {

            validateOrderOwnership(order);

            if (order.getStatus() != OrderStatus.CANCELLED) {
                throw new IllegalStateException("Visit contains " +
                        "non-cancelled orders");
            }

            // Ensure that the visit is not being closed before
            // the order was cancelled.
            if (closedAt.isBefore(order.getClosedAt())) {
                throw new IllegalArgumentException("Visit cannot close" +
                        " before an order was cancelled");
            }
        }

        // Close the visit without creating a bill.
        this.closedAt = closedAt;
    }

    // -------- Validate Order Ownership --------

    private void validateOrderOwnership(Order order) {

        // Prevent an order from another visit from being included in this visit.
        if (order == null || order.getVisit().getVisitId() != visitId) {

            throw new IllegalArgumentException("Order does not belong to this visit");
        }
    }

    // -------- Validate Closing Time --------

    private void validateClosingTime(LocalDateTime closedAt) {

        // A closing time must be provided and cannot be earlier than the opening time.
        if (closedAt == null || closedAt.isBefore(openedAt)) {
            throw new IllegalArgumentException("Invalid visit closing time");
        }
    }

    // Reconstruct an existing customer visit using the information stored in the database
    // without reopening the visit or recalculating its bill.
    public static TableVisit restore(int visitId, RestaurantTable table,
            LocalDateTime openedAt, LocalDateTime closedAt, Discount discount, Bill bill) {

        if (visitId <= 0 || (closedAt != null && openedAt != null
                && closedAt.isBefore(openedAt))) {

            throw new IllegalArgumentException("Invalid saved visit");
        }

        TableVisit visit = new TableVisit(visitId, table, openedAt);

        // Restore the previously saved attributes.
        visit.closedAt = closedAt;
        visit.discount = discount;
        visit.bill = bill;

        return visit;
    }
}