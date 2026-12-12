package com.roms.model;

/*
 * A customer's complete order.
 * Manages: its items, preparation and payment status, and lifecycle
 */

import com.roms.enums.OrderStatus;
import com.roms.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class Order {
    private int orderId;
    private Integer dailyOrderNumber;
    private LocalDate orderDate;

    // Identifies the customer visit to which this order belongs.
    private final TableVisit visit;

    private OrderStatus status;
    private PaymentStatus paymentStatus;
    private final LocalDateTime createdAt;
    private LocalDateTime submittedAt;
    private LocalDateTime closedAt;
    private final List<OrderItem> items;

    // Create a new order with a temporary ID.
    public Order(TableVisit visit, LocalDateTime createdAt) {
        this(TemporaryIds.next(), visit, createdAt);
    }

    public Order(int orderId, TableVisit visit, LocalDateTime createdAt) {

        this(orderId, visit, createdAt, false);
    }

    // Shared constructor used for both new orders and reconstruction of
    // previously saved orders.
    private Order(int orderId, TableVisit visit, LocalDateTime createdAt, boolean restoring) {

        // Every order must belong to a customer visit
        // and have a valid creation time.
        if (visit == null || createdAt == null) {
            throw new IllegalArgumentException("Visit and creation time cannot be null");
        }

        // New orders cannot be created for closed visits.
        // Existing orders belonging to closed visits can be restored.
        if (!restoring && !visit.isOpen()) {
            throw new IllegalStateException("Cannot create an order for a closed visit");
        }

        // An order cannot be created before its visit began.
        if (createdAt.isBefore(visit.getOpenedAt())) {
            throw new IllegalArgumentException("Order cannot be created before the visit began");
        }

        if (orderId == 0) {
            throw new IllegalArgumentException("ID cannot be zero");
        }

        this.orderId = orderId;
        this.visit = visit;
        this.createdAt = createdAt;

        // Every newly created order starts as an unpaid draft.
        this.status = OrderStatus.DRAFT;
        this.paymentStatus = PaymentStatus.UNPAID;

        // These values are assigned when the order is submitted or closed.
        this.dailyOrderNumber = null;
        this.orderDate = null;
        this.submittedAt = null;
        this.closedAt = null;

        // A newly created order contains no food items.
        this.items = new ArrayList<>();
    }

    // Replace the temporary ID with the permanent database ID.
    public void assignGeneratedId(int generatedId) {

        if (orderId >= 0 || generatedId <= 0) {
            throw new IllegalStateException("Only a new object can receive a positive generated ID");
        }

        this.orderId = generatedId;
    }

    // Getters

    public int getOrderId() {
        return orderId;
    }

    public Integer getDailyOrderNumber() {
        return dailyOrderNumber;
    }

    public LocalDate getOrderDate() {
        return orderDate;
    }

    // Return the customer visit associated with this order.
    public TableVisit getVisit() {
        return visit;
    }

    // Retrieve the restaurant table through the customer visit.
    public RestaurantTable getTable() {
        return visit.getTable();
    }

    public OrderStatus getStatus() {
        return status;
    }

    public PaymentStatus getPaymentStatus() {
        return paymentStatus;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }

    public LocalDateTime getClosedAt() {
        return closedAt;
    }

    public List<OrderItem> getItems() {
        return List.copyOf(items);
    }

    // Allow food modifications only before kitchen acceptance or payment.
    public void ensureFoodEditable() {
        if (paymentStatus == PaymentStatus.PAID) {
            throw new IllegalStateException("Cannot modify a paid order");
        }

        if (status != OrderStatus.DRAFT && status != OrderStatus.PENDING) {
            throw new IllegalStateException("Only draft and pending orders can be modified");
        }
    }

    // Add items while the order is unpaid and its status is either DRAFT or PENDING
    public void addItem(OrderItem item) {

        ensureFoodEditable();

        if (item == null) {
            throw new IllegalArgumentException("Item can not be null");
        }

        // Each order item will have a unique ID even if they refer to the same menu item
        for (OrderItem existing : items) {
            if (existing.getOrderItemID() == item.getOrderItemID()) {
                throw new IllegalArgumentException("Order item already exists");
            }
        }

        items.add(item);
    }

    // Remove items while the order is unpaid and its status
    // is either DRAFT or PENDING
    public void removeItem(int orderItemId) {

        ensureFoodEditable();

        items.removeIf(item -> item.getOrderItemID() == orderItemId);
        /*
        Search the order item from items list and remove it if a match
        against the provided id is found
        */
    }

    public BigDecimal calculateSubtotal() {
        BigDecimal subtotal = BigDecimal.ZERO;
        for (OrderItem item : items) {
            subtotal = subtotal.add(item.calculateLineTotal());
        }
        return subtotal;
    }

    // Submit the order to the kitchen
    public void submit(int dailyOrderNumber, LocalDate orderDate, LocalDateTime submittedAt) {

        if (status != OrderStatus.DRAFT) {
            throw new IllegalStateException("Only draft orders can be submitted to the kitchen");
        }

        validateOrderContents();

        if (dailyOrderNumber <= 0) {
            throw new IllegalArgumentException("Daily order number must be positive");
        }

        if (submittedAt == null || orderDate == null) {
            throw new IllegalArgumentException("Submission date and time cannot be null");
        }

        if (submittedAt.isBefore(createdAt) || !orderDate.equals(submittedAt.toLocalDate())) {
            throw new IllegalArgumentException("Invalid submission date or time");
        }

        this.dailyOrderNumber = dailyOrderNumber;
        this.submittedAt = submittedAt;
        this.orderDate = orderDate;

        this.status = OrderStatus.PENDING;
    }

    // Move an order through kitchen workflow (valid transitions)
    public void updateStatus(OrderStatus newStatus) {
        if (newStatus == null) {
            throw new IllegalArgumentException("New status cannot be null");
        }

        boolean validTransition =
                /* Status changes from PENDING to PREPARING */
                (status == OrderStatus.PENDING && newStatus == OrderStatus.PREPARING)
                        ||

                        /* OR from PREPARING to READY */
                        (status == OrderStatus.PREPARING && newStatus == OrderStatus.READY)
                        ||

                        /* OR from READY to SERVED */
                        (status == OrderStatus.READY && newStatus == OrderStatus.SERVED);

        // Do not allow status changes that do not follow the
        // allowed order preparation sequence.
        if (!validTransition) {
            throw new IllegalStateException("Invalid Transition");
        }

        // Ensure that the order is still complete before the kitchen begins preparing it
        // since an employee may have modified it after submission
        if (newStatus == OrderStatus.PREPARING) {
            validateOrderContents();
        }

        status = newStatus;
    }

    // Ensure that the order contains at least one item and that
    // all required combo selections have been made
    private void validateOrderContents() {

        // An order must contain at least one item.
        if (items.isEmpty()) {
            throw new IllegalStateException("Order must contain at least one item");
        }

        // Go through each item belonging to the order.
        for (OrderItem item : items) {

            // Skip regular items as they do not require combo selections.
            // Chicken Burger: not a combo (false)
            // !(false) -> true, move to the next item directly
            if (!item.getMenuItem().isCombo()) {
                continue;
            }

            // Combo Validation:
            // A combo must contain at least one combo group, before it
            // can be submitted as part of an order
            if (item.getMenuItem().getComboGroups().isEmpty()) {
                throw new IllegalStateException("Combo contains no groups");
            }

            /*
               Ensure that the customer has selected an item from
               each required combo group.
               ComboGroup: What the restaurant requires the customer to select
               For example:
               Main Course - ID 1
               Side - ID 2
               Drink -ID 3
            */
            for (ComboGroup group : item.getMenuItem().getComboGroups()) {

                // Initially assume customer has not made a selection from
                // the current combo group
                boolean hasSelection = false;

                /*
                    Go through the customer's combo selections for the current combo
                    OrderComboSelection: What the customer has actually selected
                    For example:
                    Cheeseburger - Group ID 1
                    Poutine - Group ID 2
                    No Drink Selection
                */
                for (OrderComboSelection selection : item.getComboSelections()) {

                    // Comparing what the customer is required to select: group.getGroupId()
                    // Against what they have actually selected : selection.getGroup().getGroupId()
                    // Check whether the customer's selection belongs to the combo group
                    // currently being checked
                    if (selection.getGroup().getGroupId() == group.getGroupId()) {

                        // A selection has been found for the current group
                        hasSelection = true;
                        break;
                    }
                }

                // Reject the order if the customer has not selected an
                // item from the current group.
                if (!hasSelection) {
                    throw new IllegalStateException("Missing selection for combo group: " + group.getName());
                }
            }
        }
    }

    // Mark this order as paid and closed after the customer's combined
    // bill has been validated.
    void markPaidAndClose(LocalDateTime closedAt) {

        // Ensure that the order is eligible for payment before changing either
        // of its attributes.
        validatePaymentAndClosing(closedAt);

        // Record that the order has been paid.
        this.paymentStatus = PaymentStatus.PAID;

        // Record when the order was closed.
        this.closedAt = closedAt;
    }

    // Ensure that the order can be paid and closed as part of
    // the customer's combined bill.
    void validatePaymentAndClosing(LocalDateTime closedAt) {

        // An order must be served before it can be paid.
        if (status != OrderStatus.SERVED) {
            throw new IllegalStateException("Order must be served before payment");
        }

        // Prevent the same order from being paid twice.
        if (paymentStatus == PaymentStatus.PAID) {
            throw new IllegalStateException("Order has already been paid");
        }

        // Prevent an already closed order from being closed again.
        if (this.closedAt != null) {
            throw new IllegalStateException("Order has already been closed");
        }

        // Ensure that a closing time has been provided.
        if (closedAt == null) {
            throw new IllegalArgumentException("Closing time cannot be null");
        }

        // An order cannot be closed before it was created.
        if (closedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("Closing time cannot be before creation time");
        }

        // An order cannot be closed before it was submitted.
        if (submittedAt != null && closedAt.isBefore(submittedAt)) {
            throw new IllegalArgumentException("Closing time cannot be before submission time");
        }
    }

    // Cancel the order
    public void cancel(LocalDateTime cancelledAt) {

        // Only unpaid draft and pending orders can be cancelled.
        ensureFoodEditable();

        if (cancelledAt == null) {
            throw new IllegalArgumentException("Cancellation time cannot be null");
        }

        if (cancelledAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("Cancellation time cannot be before creation time");
        }

        // If the order has already been submitted, ensure that
        // the cancellation time is not before its submission time.
        if (submittedAt != null && cancelledAt.isBefore(submittedAt)) {
            throw new IllegalArgumentException("Cancellation time cannot be before submission time");
        }

        // Mark the order as cancelled.
        this.status = OrderStatus.CANCELLED;

        // Record when the order was cancelled.
        this.closedAt = cancelledAt;
    }

    // Reconstruct an existing order without repeating its original submission,
    // preparation or payment operations.
    public static Order restore(
            int orderId,
            TableVisit visit,
            LocalDateTime createdAt,
            Integer dailyOrderNumber,
            LocalDate orderDate,
            OrderStatus status,
            PaymentStatus paymentStatus,
            LocalDateTime submittedAt,
            LocalDateTime closedAt,
            List<OrderItem> items) {

        if (orderId <= 0 || status == null || paymentStatus == null) {

            throw new IllegalArgumentException("Invalid saved order identity or status");
        }

        // Allow reconstruction of orders belonging to closed visits.
        Order order = new Order(orderId, visit, createdAt, true);

        // Restore the previously saved attributes.
        order.dailyOrderNumber = dailyOrderNumber;
        order.orderDate = orderDate;
        order.status = status;
        order.paymentStatus = paymentStatus;
        order.submittedAt = submittedAt;
        order.closedAt = closedAt;

        // Restore all items belonging to the order.
        order.items.addAll(List.copyOf(items));

        return order;
    }
}
