package com.roms.service;

import com.roms.model.*;
import com.roms.repository.*;
import com.roms.enums.*;
import com.roms.database.TransactionManager;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class OrderService {

    private final AuthenticationService authenticationService;
    private final OrderRepository orderRepository;
    private final RestaurantTableRepository tableRepository;
    private final MenuService menuService;
    private final TableVisitRepository visitRepository;

    // Maximum number of attempts to submit an order in case
    // of conflicting daily order numbers.
    private static final int MAX_SUBMISSION_ATTEMPTS = 3;

    public OrderService(
            OrderRepository orderRepository,
            RestaurantTableRepository tableRepository,
            TableVisitRepository visitRepository,
            MenuService menuService,
            AuthenticationService authenticationService) {

        this.orderRepository = orderRepository;
        this.tableRepository = tableRepository;
        this.visitRepository = visitRepository;
        this.menuService = menuService;
        this.authenticationService = java.util.Objects.requireNonNull(authenticationService);
    }

    // RETRIEVALS
    // Used to find an order by order ID. Orders can be seen by the kitchen staff only after
    // being submitted.
    public Order getOrderById(int orderId) {

        AuthenticationService.UserProfile user = authenticationService.requireAuthenticatedUser();
        Order order = orderRepository
                .findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Order does not exist"));

        if (user.role() == UserRole.KITCHEN_STAFF && order.getSubmittedAt() == null) {
            throw new IllegalStateException("Kitchen staff cannot access unsubmitted orders");
        }

        return order;
    }

    // Based on the role of the signed-in employee, lists orders visible to them, including
    // closed and cancelled orders.
    public List<Order> getAllOrders() {

        authenticationService.requireAuthenticatedUser();
        return filterOrdersByRole(orderRepository.findAll());
    }

    // Displays active orders (not closed or cancelled) depending on the role of the employee
    // logged in.
    public List<Order> getOpenOrders() {

        authenticationService.requireAuthenticatedUser();
        return filterOrdersByRole(orderRepository.findAllOpen());
    }

    // Lists visible orders with the requested status.
    public List<Order> getOrdersByStatus(OrderStatus status) {

        authenticationService.requireAuthenticatedUser();

        if (status == null) {
            throw new IllegalArgumentException("Order status cannot be null");
        }

        return filterOrdersByRole(orderRepository.findByStatus(status));
    }

    // Lists current and previous orders assigned to a table.
    public List<Order> getOrdersByTable(int tableId) {

        requireOrderManagementAccess();
        getTableById(tableId);

        return orderRepository.findByTableId(tableId);
    }

    // Orders are listed based on the date they were submitted.
    public List<Order> getOrdersByDate(LocalDate orderDate) {

        requireOrderManagementAccess();

        if (orderDate == null) {
            throw new IllegalArgumentException("Order date cannot be null");
        }

        return orderRepository.findByOrderDate(orderDate);
    }

    // Retrieves the restaurant table that corresponds to the provided table ID.
    private RestaurantTable getTableById(int tableId) {

        return tableRepository
                .findById(tableId)
                .orElseThrow(() -> new IllegalArgumentException("Table does not exist"));
    }

    // For an existing customer visit (open or closed), lists the visible orders associated with
    // the visit.
    public List<Order> getOrdersByVisit(int visitId) {

        requireOrderManagementAccess();

        visitRepository
                .findById(visitId)
                .orElseThrow(() -> new IllegalArgumentException("Customer visit does not exist"));

        return orderRepository.findByVisitId(visitId);
    }

    // Retrieves an item of the order or rejects the ID if it doesn’t belong to the order.
    private OrderItem getOrderItem(Order order, int orderItemId) {

        for (OrderItem item : order.getItems()) {

            if (item.getOrderItemID() == orderItemId) {
                return item;
            }
        }

        throw new IllegalArgumentException("Order item does not exist in this order");
    }

    // Within the menu configuration for the combo, looks up and returns the group requested.
    private ComboGroup getComboGroup(MenuItem menuItem, int groupId) {

        if (!menuItem.isCombo()) {
            throw new IllegalArgumentException("Menu item is not a combo");
        }

        for (ComboGroup group : menuItem.getComboGroups()) {

            if (group.getGroupId() == groupId) {
                return group;
            }
        }

        throw new IllegalArgumentException("Combo group does not exist in this menu item");
    }

    /*
    For the specified group, retrieves the ComboChoice associated with the supplied menu item
    ID. For example, attempting to select fries from the drink group when they are offered in
    the side group but not in the drink group will result in an exception.
    */
    private ComboChoice getComboChoice(ComboGroup group, int menuItemId) {

        for (ComboChoice choice : group.getChoices()) {

            if (choice.getMenuItem().getMenuItemId() == menuItemId) {
                return choice;
            }
        }

        throw new IllegalArgumentException("Menu item is not a valid choice for this combo group");
    }

    // Looks up the customer’s selection for the specified combo group, throwing an exception if
    // no selection is available.
    private OrderComboSelection getComboSelection(OrderItem orderItem, int groupId) {

        for (OrderComboSelection selection : orderItem.getComboSelections()) {

            if (selection.getGroup().getGroupId() == groupId) {
                return selection;
            }
        }

        throw new IllegalArgumentException("No selection exists for this combo group");
    }

    // ORDER CREATION
    // Generates a draft order for an open visit on an occupied table. A visit can have only one
    // draft order associated with it.

    public Order createOrder(int tableId) {

        requireOrderManagementAccess();

        return TransactionManager.inTransaction(() -> {
            RestaurantTable table = getTableById(tableId);

            if (table.getStatus() != TableStatus.OCCUPIED) {
                throw new IllegalStateException("Table must be occupied before creating an order");
            }

            TableVisit visit = visitRepository
                    .findOpenByTableId(tableId)
                    .orElseThrow(() -> new IllegalStateException("Table does not have an open visit"));

            if (orderRepository.existsDraftOrderByVisitId(visit.getVisitId())) {
                throw new IllegalStateException("Customer visit already contains a draft order");
            }

            Order order = new Order(visit, LocalDateTime.now());
            orderRepository.insert(order);
            return order;
        });
    }

    // ORDER ITEM MANAGEMENT
    // Inserts an item on an editable order with its current price.
    public void addOrderItem(int orderId, int menuItemId, int quantity) {

        requireOrderManagementAccess();
        Order order = getOrderById(orderId);
        order.ensureFoodEditable();

        if (!menuService.isMenuItemOrderable(menuItemId)) {
            throw new IllegalStateException("Menu item is currently unavailable");
        }

        MenuItem menuItem = menuService.getMenuItemById(menuItemId);
        OrderItem orderItem = new OrderItem(menuItem, quantity, menuItem.getPrice());
        order.addItem(orderItem);
        orderRepository.update(order);
    }

    // Removes an order item with any combo choices and customizations with it.
    public void removeOrderItem(int orderId, int orderItemId) {

        requireOrderManagementAccess();
        Order order = getOrderById(orderId);
        order.ensureFoodEditable();
        getOrderItem(order, orderItemId);
        order.removeItem(orderItemId);
        orderRepository.update(order);
    }

    // Changes the quantity of an item on an editable order.
    public void updateItemQuantity(int orderId, int orderItemId, int quantity) {

        requireOrderManagementAccess();
        Order order = getOrderById(orderId);
        order.ensureFoodEditable();
        OrderItem orderItem = getOrderItem(order, orderItemId);

        // Availability is only checked when quantity is increased. A customer may decrease the
        // quantity of an item that is out of stock in the kitchen.
        if (quantity > orderItem.getQuantity()) {
            validateOrderItem(orderItem);
        }

        orderItem.setQuantity(quantity);
        orderRepository.update(order);
    }

    // CUSTOMISATION MANAGEMENT
    // Creates a customisation at its additional charge after validating that the customisation
    // is permitted on that item.
    private OrderItemCustomisation createCustomisation(int menuItemId, int optionId) {

        MenuItem menuItem = menuService.getMenuItemById(menuItemId);
        CustomisationOption option = validateCustomisation(menuItem, optionId);
        return new OrderItemCustomisation(option, option.getAdditionalPrice());
    }

    // Applies a customisation to an item in an editable order.
    public void addCustomisation(int orderId, int orderItemId, int optionId) {

        requireOrderManagementAccess();
        Order order = getOrderById(orderId);
        order.ensureFoodEditable();
        OrderItem orderItem = getOrderItem(order, orderItemId);

        if (orderItem.getMenuItem().isCombo()) {
            throw new IllegalArgumentException("Customise the individual " + "combo selections instead");
        }

        OrderItemCustomisation customisation =
                createCustomisation(orderItem.getMenuItem().getMenuItemId(), optionId);
        orderItem.addCustomisation(customisation);
        orderRepository.update(order);
    }

    // Removes a customisation on an item in an editable order.
    public void removeCustomisation(int orderId, int orderItemId, int optionId) {

        requireOrderManagementAccess();
        Order order = getOrderById(orderId);
        order.ensureFoodEditable();
        OrderItem orderItem = getOrderItem(order, orderItemId);

        if (orderItem.getMenuItem().isCombo()) {
            throw new IllegalArgumentException("Remove customisations from " + "the combo selections instead");
        }

        orderItem.removeCustomisation(optionId);
        orderRepository.update(order);
    }

    // COMBO SELECTION MANAGEMENT
    // Sets the choice for a combo group on an editable order.
    public void setComboSelection(int orderId, int orderItemId, int groupId, int menuItemId) {

        requireOrderManagementAccess();
        Order order = getOrderById(orderId);
        order.ensureFoodEditable();
        OrderItem orderItem = getOrderItem(order, orderItemId);
        OrderComboSelection existingSelection = getExistingSelection(groupId, orderItem);

        // If the customer chooses the same item from the menu again, keep their current
        // selection, price, and customisations.
        if (existingSelection != null && existingSelection.getMenuItem().getMenuItemId() == menuItemId) {
            return;
        }

        MenuItem combo = menuService.getMenuItemById(orderItem.getMenuItem().getMenuItemId());
        ComboGroup group = getComboGroup(combo, groupId);
        ComboChoice choice = getComboChoice(group, menuItemId);

        if (!menuService.isMenuItemOrderable(menuItemId)) {
            throw new IllegalStateException("Selected combo component is " + "currently unavailable");
        }

        MenuItem component = menuService.getMenuItemById(menuItemId);

        /*
        ComboChoice reflects any additional charge of choosing that item within the combo. For
        example, upgrading to poutine may cost $2 on the combo, but poutine may be $7 on its
        own.
        */
        OrderComboSelection newSelection = new OrderComboSelection(group, component, choice.getAdditionalPrice());

        /*
        Removing a choice will remove any customisations of that choice. This is because, for
        example, if a customer selects extra gravy on a choice of fries and then changes their
        side, the gravy is removed as well.
        */

        if (existingSelection != null) {
            orderItem.removeComboSelection(groupId);
        }

        orderItem.addComboSelection(newSelection);
        orderRepository.update(order);
    }

    // This returns the customer’s choice of a specified combo group, or null if no choice has
    // been made.
    private static OrderComboSelection getExistingSelection(int groupId, OrderItem orderItem) {

        for (OrderComboSelection existing : orderItem.getComboSelections()) {

            if (existing.getGroup().getGroupId() == groupId) {
                return existing;
            }
        }

        return null;
    }

    // Deletes the selected component, including its customisations, from a combo group.
    public void removeComboSelection(int orderId, int orderItemId, int groupId) {

        requireOrderManagementAccess();
        Order order = getOrderById(orderId);
        order.ensureFoodEditable();
        OrderItem orderItem = getOrderItem(order, orderItemId);
        getComboSelection(orderItem, groupId);
        orderItem.removeComboSelection(groupId);
        orderRepository.update(order);
    }

    // COMBO CUSTOMISATIONS
    // Adds an allowed customisation to the selected component for a particular combo group.
    public void addComboSelectionCustomisation(int orderId, int orderItemId, int groupId, int optionId) {

        requireOrderManagementAccess();
        Order order = getOrderById(orderId);
        order.ensureFoodEditable();
        OrderItem orderItem = getOrderItem(order, orderItemId);
        OrderComboSelection selection = getComboSelection(orderItem, groupId);
        OrderItemCustomisation customisation =
                createCustomisation(selection.getMenuItem().getMenuItemId(), optionId);
        selection.addCustomisation(customisation);
        orderRepository.update(order);
    }

    // Deletes a customisation on the selected component for a particular combo group.
    public void removeComboSelectionCustomisation(int orderId, int orderItemId, int groupId, int optionId) {

        requireOrderManagementAccess();
        Order order = getOrderById(orderId);
        order.ensureFoodEditable();
        OrderItem orderItem = getOrderItem(order, orderItemId);
        OrderComboSelection selection = getComboSelection(orderItem, groupId);
        selection.removeCustomisation(optionId);
        orderRepository.update(order);
    }

    // ORDER VALIDATION
    // Checks the item ordered, and the options selected on it, against the current menu.
    private void validateOrderItem(OrderItem orderItem) {

        int menuItemId = orderItem.getMenuItem().getMenuItemId();

        if (!menuService.isMenuItemOrderable(menuItemId)) {
            throw new IllegalStateException("Menu item is currently unavailable: "
                    + orderItem.getMenuItem().getName());
        }

        MenuItem menuItem = menuService.getMenuItemById(menuItemId);

        // Normally items hold customisations. In a combo, each individual selected item can
        // have customisations.
        if (menuItem.isCombo()) {

            validateComboSelections(orderItem, menuItem);
        } else {

            for (OrderItemCustomisation customisation : orderItem.getSelectedCustomisations()) {
                validateCustomisation(menuItem, customisation.getOption().getOptionId());
            }
        }
    }

    // Verifies existing selections against the current combo configuration. The system verifies
    // missing selections from required groups separately before submitting the order.
    private void validateComboSelections(OrderItem orderItem, MenuItem combo) {
        for (OrderComboSelection selection : orderItem.getComboSelections()) {

            int groupId = selection.getGroup().getGroupId();
            int menuItemId = selection.getMenuItem().getMenuItemId();

            // The selection object saves what the customer picked. To confirm that the choice
            // is valid for the current group configuration use its group ID and menu item ID.
            ComboGroup group = getComboGroup(combo, groupId);
            getComboChoice(group, menuItemId);

            if (!menuService.isMenuItemOrderable(menuItemId)) {
                throw new IllegalStateException("Selected combo component is " + "currently unavailable: "
                        + selection.getMenuItem().getName());
            }

            MenuItem component = menuService.getMenuItemById(menuItemId);

            for (OrderItemCustomisation customisation : selection.getSelectedCustomisations()) {
                validateCustomisation(component, customisation.getOption().getOptionId());
            }
        }
    }

    // Returns a customisation option only if it is active and on the selected menu item.
    private CustomisationOption validateCustomisation(MenuItem menuItem, int optionId) {

        CustomisationOption option = menuService.getCustomisationOptionById(optionId);

        if (!option.isActive()) {
            throw new IllegalStateException("Customisation option is currently unavailable");
        }

        for (CustomisationOption assignedOption : menuItem.getCustomisations()) {

            if (assignedOption.getOptionId() == optionId) {
                return option;
            }
        }

        // The customisation exists but is not allowed for the selected menu item.
        // For example: Extra cheese is not an available customisation for a brownie.
        throw new IllegalArgumentException("Customisation is not allowed for " + "this menu item");
    }

    // Verifies that the order contains at least one item, that every item and its selected
    // options are still orderable, and that all required combo selections have been made.
    private void validateOrderForSubmission(Order order) {

        if (order.getItems().isEmpty()) {
            throw new IllegalStateException("Order must contain at least one item");
        }

        for (OrderItem orderItem : order.getItems()) {

            validateOrderItem(orderItem);

            if (!orderItem.getMenuItem().isCombo()) {
                continue;
            }

            MenuItem combo = menuService.getMenuItemById(orderItem.getMenuItem().getMenuItemId());

            /*
            Validate the selected groups against the current menu. For example, if a drink
            choice is not made, then a user cannot submit the order even if both burger and
            fries selections have been made.
            */

            for (ComboGroup group : combo.getComboGroups()) {
                getComboSelection(orderItem, group.getGroupId());
            }
        }
    }

    // ORDER LIFECYCLE MANAGEMENT
    /*
    Submits a draft order to the kitchen, and gets the daily order number for it.

    Two waiters might attempt to submit orders using number 43 if 42 is the last order number
    for the day. For any given date, the database permits only one order with that number. We
    roll back the unsuccessful transaction and attempt the submission again with the next
    available number.
    */
    public void submitOrder(int orderId) {

        requireOrderManagementAccess();

        for (int attempt = 1; attempt <= MAX_SUBMISSION_ATTEMPTS; attempt++) {

            try {
                TransactionManager.inTransaction(() -> {

                    // Before each submission attempt, retrieve the order from the database. The
                    // following checks can then verify its draft status and whether its items
                    // and selected options are still available.
                    Order order = getOrderById(orderId);

                    if (order.getStatus() != OrderStatus.DRAFT) {
                        throw new IllegalStateException("Only draft orders can be submitted");
                    }

                    validateOrderForSubmission(order);
                    LocalDateTime submittedAt = LocalDateTime.now();
                    LocalDate orderDate = submittedAt.toLocalDate();
                    int dailyOrderNumber = orderRepository.getNextDailyOrderNumber(orderDate);
                    order.submit(dailyOrderNumber, orderDate, submittedAt);
                    orderRepository.update(order);
                });

                return;

            } catch (RepositoryException e) {

                // Only retry when submission fails because of a conflicting daily order number.
                // Other failures are reported immediately. MAX_SUBMISSION_ATTEMPTS controls the
                // maximum number of submission attempts.
                if (!isDailyOrderNumberConflict(e) || attempt == MAX_SUBMISSION_ATTEMPTS) {
                    throw e;
                }
            }
        }
    }

    // Checks if the database exception being caught is due to a duplicate daily order number.
    private boolean isDailyOrderNumberConflict(Throwable exception) {

        Throwable cause = exception;

        // getCause() gives the next exception in the chain. SQL exceptions can be checked to
        // see if any of them is for duplicate daily order number.
        while (cause != null) {

            if (cause instanceof SQLException sqlException) {

                // Error code 1062 is returned by MySQL for duplicate key violations. Name of
                // the constraint is also verified to ensure other constraint violations do not
                // retry the order submission.
                if (sqlException.getErrorCode() == 1062
                        && sqlException.getMessage() != null
                        && sqlException.getMessage().contains("uq_co_date_number")) {

                    return true;
                }
            }

            cause = cause.getCause();
        }

        return false;
    }

    // Updates order status, based on the employee’s authorization.
    public void updateOrderStatus(int orderId, OrderStatus newStatus) {

        requireOrderStatusAccess(newStatus);
        Order order = getOrderById(orderId);

        // Before starting on an order check to make sure the order is complete. After order is
        // submitted waiter may modify the order.
        if (order.getStatus() == OrderStatus.PENDING && newStatus == OrderStatus.PREPARING) {
            validateOrderForSubmission(order);
        }

        order.updateStatus(newStatus);
        orderRepository.update(order);
    }

    // Cancels unpaid draft or pending orders.
    public void cancelOrder(int orderId) {

        requireOrderManagementAccess();
        Order order = getOrderById(orderId);
        order.cancel(LocalDateTime.now());
        orderRepository.update(order);
    }

    // Allows only managers and waiters to perform order management operations.
    private void requireOrderManagementAccess() {

        authenticationService.requireRole(UserRole.WAITER, UserRole.MANAGER);
    }

    // Checks to see if the employee has rights to change the status of the order to the status
    // requested.
    private void requireOrderStatusAccess(OrderStatus status) {

        if (status == null) {
            throw new IllegalArgumentException("Order status cannot be null");
        }

        // Kitchen staff prepare orders, whereas waiters serve them.
        // Managers can perform both operations.
        switch (status) {
            case PREPARING, READY -> {
                authenticationService.requireRole(UserRole.KITCHEN_STAFF, UserRole.MANAGER);
            }

            case SERVED -> {
                requireOrderManagementAccess();
            }

            default -> {
                throw new IllegalArgumentException("Requested status cannot be assigned directly");
            }
        }
    }

    // Keeps orders that have not been submitted to the kitchen from the kitchen staff view.
    private List<Order> filterOrdersByRole(List<Order> orders) {

        AuthenticationService.UserProfile user = authenticationService.requireAuthenticatedUser();

        if (user.role() == UserRole.KITCHEN_STAFF) {
            return orders.stream()
                    .filter(order -> order.getSubmittedAt() != null)
                    .toList();
        }

        return orders;
    }
}
