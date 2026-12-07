package com.roms.service;

import com.roms.model.*;
import com.roms.repository.*;
import com.roms.enums.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class OrderService {

    private final OrderRepository orderRepository;
    private final RestaurantTableRepository tableRepository;
    private final MenuService menuService;
    private final TableVisitRepository visitRepository;


    public OrderService(
            OrderRepository orderRepository,
            RestaurantTableRepository tableRepository,
            TableVisitRepository visitRepository,
            MenuService menuService) {

        this.orderRepository = orderRepository;
        this.tableRepository = tableRepository;
        this.visitRepository = visitRepository;
        this.menuService = menuService;
    }

    /*
        ==============================
                  RETRIEVALS
        ==============================
    */

    // -------- Get Order By ID --------

    public Order getOrderById(int orderId) {

        return orderRepository.findById(orderId).orElseThrow(() ->
                new IllegalArgumentException("Order does not exist"));
    }

    // -------- Get All Orders --------

    public List<Order> getAllOrders() {

        // Retrieve all orders, including completed and cancelled orders.
        return orderRepository.findAll();
    }

    // -------- Get Open Orders --------

    public List<Order> getOpenOrders() {

        // Retrieve orders that have not been closed or cancelled.
        return orderRepository.findAllOpen();
    }

    // -------- Get Orders By Status --------

    public List<Order> getOrdersByStatus(OrderStatus status) {

        if (status == null) {
            throw new IllegalArgumentException("Order status cannot be null");
        }

        // Retrieve orders that currently have the specified status.
        return orderRepository.findByStatus(status);
    }

    // -------- Get Orders By Table --------

    public List<Order> getOrdersByTable(int tableId) {

        // Verify that the restaurant table exists.
        getTableById(tableId);

        // Retrieve all orders associated with the table.
        return orderRepository.findByTableId(tableId);
    }

    // -------- Get Orders By Date --------

    public List<Order> getOrdersByDate(LocalDate orderDate) {

        if (orderDate == null) {
            throw new IllegalArgumentException("Order date cannot be null");
        }

        // Retrieve orders that were submitted on the given date.
        return orderRepository.findByOrderDate(orderDate);
    }

    // -------- Retrieve Restaurant Table --------

    private RestaurantTable getTableById(int tableId) {

        return tableRepository.findById(tableId).orElseThrow(() ->
                new IllegalArgumentException("Table does not exist"));
    }

    // -------- Get Orders By Visit --------

    public List<Order> getOrdersByVisit(int visitId) {

        // Verify that the customer visit exists.
        visitRepository.findById(visitId).orElseThrow(
                () -> new IllegalArgumentException("Customer visit does not exist"));

        // Retrieve all orders belonging to the specified visit.
        return orderRepository.findByVisitId(visitId);
    }

    // -------- Retrieve Order Item --------

    private OrderItem getOrderItem(Order order, int orderItemId) {

        // Go through all items belonging to the order.
        for (OrderItem item : order.getItems()) {

            // Return the item whose ID matches the provided ID.
            if (item.getOrderItemID() == orderItemId) {
                return item;
            }
        }

        // Reject the request if the item does not belong to this order.
        throw new IllegalArgumentException(
                "Order item does not exist in this order");
    }

    // -------- Retrieve Combo Group --------

    private ComboGroup getComboGroup(MenuItem menuItem, int groupId) {

        // Only combo menu items contain combo groups.
        if (!menuItem.isCombo()) {
            throw new IllegalArgumentException("Menu item is not a combo");
        }

        // Go through all groups belonging to the combo.
        for (ComboGroup group : menuItem.getComboGroups()) {

            // Return the group whose ID matches the provided ID.
            if (group.getGroupId() == groupId) {
                return group;
            }
        }

        // The requested group does not belong to this combo.
        // A dessert group is not available for a meal combo that
        // only contains main, side and drink
        throw new IllegalArgumentException("Combo group does not exist in this menu item");

    }

    // -------- Retrieve Combo Choice --------

    private ComboChoice getComboChoice(ComboGroup group, int menuItemId) {

        // Go through all choices belonging to the combo group.
        for (ComboChoice choice : group.getChoices()) {

            // Return the choice that references the menu item
            // selected by the customer.
            if (choice.getMenuItem().getMenuItemId() == menuItemId) {
                return choice;
            }
        }

        // The requested menu item is not an allowed choice within this combo group.
        // For example: Fries are not a valid choice in a drink group
        throw new IllegalArgumentException("Menu item is not a valid choice for this combo group");

    }

    // -------- Retrieve Customer's Combo Selection --------

    private OrderComboSelection getComboSelection(OrderItem orderItem, int groupId) {

        // Go through all selections made for this order item.
        for (OrderComboSelection selection : orderItem.getComboSelections()) {

            // Return the customer's selection belonging to the requested combo group.
            if (selection.getGroup().getGroupId() == groupId) {
                return selection;
            }
        }

        // The customer has not made a selection from this group.
        throw new IllegalArgumentException("No selection exists for this combo group");

    }

    /*
        ==============================
                ORDER CREATION
        ==============================
    */

    // -------- Create Order --------

    public Order createOrder(int orderId, int tableId) {

        // Prevent the creation of orders with duplicate IDs.
        if (orderRepository.existsById(orderId)) {
            throw new IllegalArgumentException("Order ID already exists");
        }

        // Retrieve the table and verify that it exists.
        RestaurantTable table = getTableById(tableId);

        // Orders can only be created for tables currently occupied by customers.
        if (table.getStatus() != TableStatus.OCCUPIED) {
            throw new IllegalStateException("Table must be occupied before creating an order");
        }

        // Retrieve the current customer visit for this table.
        // An order must belong to an open visit.
        TableVisit visit = visitRepository.findOpenByTableId(tableId)
                .orElseThrow(() -> new IllegalStateException("Table does not have an open visit"));

        // Prevent the creation of another draft order if the visit already
        // contains an unfinished draft.
        if (orderRepository.existsDraftOrderByVisitId(visit.getVisitId())) {
            throw new IllegalStateException("Customer visit already contains a draft order");
        }

        // Create a new order belonging to the current visit.
        Order order = new Order(orderId, visit, LocalDateTime.now());

        // Save the newly created order in the database.
        orderRepository.insert(order);

        // Return the new order so that items can be added to it.
        return order;
    }


    /*
        ==============================
            ORDER ITEM MANAGEMENT
        ==============================
    */

    // -------- Add Order Item --------

    public void addOrderItem(
            int orderId, int orderItemId, int menuItemId, int quantity) {

        // Retrieve the order to which the item will be added.
        Order order = getOrderById(orderId);

        // Ensure that the order can still be modified.
        order.ensureFoodEditable();

        // Check whether the selected menu item can currently
        // be ordered by customers.
        if (!menuService.isMenuItemOrderable(menuItemId)) {
            throw new IllegalStateException("Menu item is currently unavailable");
        }

        // Retrieve the menu item and its current price.
        MenuItem menuItem = menuService.getMenuItemById(menuItemId);

        // Create an order item using the current menu price.
        // The constructor also checks whether the quantity is valid.
        OrderItem orderItem = new OrderItem(
                orderItemId,
                menuItem,
                quantity,
                menuItem.getPrice()
        );

        // Add the item to the order.
        // The Order class prevents duplicate order item IDs.
        order.addItem(orderItem);

        // Save the order and its updated contents.
        orderRepository.update(order);
    }

    // -------- Remove Order Item --------

    public void removeOrderItem(int orderId, int orderItemId) {

        // Retrieve the order from which the item will be removed.
        Order order = getOrderById(orderId);

        // Ensure that the order can still be modified.
        order.ensureFoodEditable();

        // Verify that the item being removed belongs to this order.
        getOrderItem(order, orderItemId);

        // Remove the item along with its selections and customisations.
        order.removeItem(orderItemId);

        // Save the updated order.
        orderRepository.update(order);
    }

    // -------- Update Item Quantity --------

    public void updateItemQuantity(int orderId, int orderItemId, int quantity) {

        // Retrieve the order containing the item.
        Order order = getOrderById(orderId);

        // Ensure that the order can still be modified.
        order.ensureFoodEditable();

        // Find the item whose quantity will be changed.
        OrderItem orderItem = getOrderItem(order, orderItemId);

        // If the customer requests more units of the item, ensure that the
        // item and its selected options can still be ordered.
        if (quantity > orderItem.getQuantity()) {
            validateOrderItem(orderItem);
        }

        // Update the quantity.
        // The model prevents zero or negative quantities.
        orderItem.setQuantity(quantity);

        // Save the updated order.
        orderRepository.update(order);
    }


    /*
        ==============================
            CUSTOMISATION MANAGEMENT
        ==============================
    */

    // -------- Create Customisation (Helper method) --------

    // Create a customisation after checking that it is active and
    // allowed for the specified menu item.
    private OrderItemCustomisation createCustomisation(
            int menuItemId, int optionId) {

        // Retrieve the latest information about the menu item.
        MenuItem menuItem = menuService.getMenuItemById(menuItemId);

        // Ensure that the requested customisation is active
        // and assigned to this menu item.
        CustomisationOption option = validateCustomisation(menuItem, optionId);

        // Create the customisation using its current additional price.
        return new OrderItemCustomisation(option, option.getAdditionalPrice());

    }

    // -------- Add Customisation --------

    public void addCustomisation(
            int orderId, int orderItemId, int optionId) {

        // Retrieve the order and ensure it can still be modified.
        Order order = getOrderById(orderId);
        order.ensureFoodEditable();

        // Find the item to which the customisation will be added.
        OrderItem orderItem = getOrderItem(order, orderItemId);

        // Combos must be customised through their individual selections.
        if (orderItem.getMenuItem().isCombo()) {
            throw new IllegalArgumentException("Customise the individual " +
                    "combo selections instead");
        }

        // Validate and create the requested customisation.
        OrderItemCustomisation customisation =
                createCustomisation(orderItem.getMenuItem().getMenuItemId(), optionId);

        // Add the customisation directly to the regular order item.
        orderItem.addCustomisation(customisation);

        // Save the updated order.
        orderRepository.update(order);

    }

    // -------- Remove Customisation --------

    public void removeCustomisation(int orderId, int orderItemId, int optionId) {

        // Retrieve the order and ensure it can still be modified.
        Order order = getOrderById(orderId);
        order.ensureFoodEditable();

        // Find the item from which the customisation will be removed.
        OrderItem orderItem = getOrderItem(order, orderItemId);

        // Customisations for combos must be removed from their individual
        // selected components.
        if (orderItem.getMenuItem().isCombo()) {
            throw new IllegalArgumentException("Remove customisations from " +
                    "the combo selections instead");
        }

        // Remove the customisation using its option ID.
        orderItem.removeCustomisation(optionId);

        // Save the updated order.
        orderRepository.update(order);
    }


    /*
        ==============================
            COMBO SELECTION MANAGEMENT
        ==============================
    */

    // -------- Set Combo Selection --------

    public void setComboSelection(
            int orderId, int orderItemId, int selectionId, int groupId, int menuItemId) {

        // Retrieve the order and ensure it can still be modified.
        Order order = getOrderById(orderId);
        order.ensureFoodEditable();

        // Find the combo ordered by the customer.
        OrderItem orderItem = getOrderItem(order, orderItemId);

        // Initially assume that the customer has not made a selection
        // from the requested combo group.
        OrderComboSelection existingSelection =
                getExistingSelection(selectionId, groupId, orderItem);

        // If the customer selects the same menu item again,
        // keep the existing selection, price and customisations.
        if (existingSelection != null &&
                existingSelection.getMenuItem().getMenuItemId() == menuItemId) {
            return;
        }

        // Retrieve the current configuration of the combo.
        MenuItem combo =
                menuService.getMenuItemById(orderItem.getMenuItem().getMenuItemId());

        // Verify that the requested group belongs to the combo.
        ComboGroup group = getComboGroup(combo, groupId);

        // Verify that the selected menu item is offered as a choice within
        // the requested group.
        ComboChoice choice = getComboChoice(group, menuItemId);

        // Ensure that the selected menu item can currently be ordered.
        if (!menuService.isMenuItemOrderable(menuItemId)) {
            throw new IllegalStateException("Selected combo component is " +
                    "currently unavailable");
        }

        // Retrieve the current information about the selected item.
        MenuItem component = menuService.getMenuItemById(menuItemId);

        // Create the new selection using the additional price assigned to this
        // particular combo choice.
        OrderComboSelection newSelection = new OrderComboSelection(
                selectionId,
                group,
                component,
                choice.getAdditionalPrice());

        // If the customer already selected an item from this group,
        // remove that selection and its associated customisations.
        // Otherwise, there is nothing to remove.
        if (existingSelection != null) {
            orderItem.removeComboSelection(groupId);
        }

        // Add the customer's new selection.
        orderItem.addComboSelection(newSelection);

        // Save the order after all changes have been made.
        orderRepository.update(order);

    }

    // -------- Get Existing Selection --------
    // Find the customer's existing selection for the requested combo group,
    // Also ensure that the proposed selection ID is not being used by a
    // selection from another group
    private static OrderComboSelection getExistingSelection(
            int selectionId, int groupId, OrderItem orderItem) {

        // Initially assume that no selection exists for the requested combo group
        OrderComboSelection existingSelection = null;

        // Go through the customer's existing combo selections.
        for (OrderComboSelection existing : orderItem.getComboSelections()) {

            // Find out whether the customer has already selected an item from this group.
            if (existing.getGroup().getGroupId() == groupId) {

                // Store the existing selection for the requested group
                existingSelection = existing;

            } else if (existing.getSelectionId() == selectionId) {

                // Prevent selections from different groups from sharing
                // the same selection ID.
                throw new IllegalArgumentException(
                        "Combo selection ID already exists");
            }
        }
        return existingSelection;
    }

    // -------- Remove Combo Selection --------

    public void removeComboSelection(int orderId, int orderItemId, int groupId) {

        // Retrieve the order and ensure it can still be modified.
        Order order = getOrderById(orderId);
        order.ensureFoodEditable();

        // Find the ordered combo.
        OrderItem orderItem = getOrderItem(order, orderItemId);

        // Verify that a selection exists for the specified group.
        getComboSelection(orderItem, groupId);

        // Remove the selection and any customisations associated
        // with the selected component.
        orderItem.removeComboSelection(groupId);

        // Save the updated order.
        orderRepository.update(order);
    }


    /*
        ==============================
            COMBO CUSTOMISATIONS
        ==============================
    */

    public void addComboSelectionCustomisation(
            int orderId, int orderItemId,
            int groupId, int optionId) {

        // Retrieve the order and ensure it can still be modified.
        Order order = getOrderById(orderId);
        order.ensureFoodEditable();

        // Find the combo ordered by the customer.
        OrderItem orderItem = getOrderItem(order, orderItemId);

        // Find the selected component that the customer wants to customise.
        OrderComboSelection selection = getComboSelection(orderItem, groupId);

        // Validate and create the requested customisation.
        OrderItemCustomisation customisation = createCustomisation(
                selection.getMenuItem().getMenuItemId(), optionId);

        // Add the customisation to the selected combo component.
        selection.addCustomisation(customisation);

        // Save the updated order.
        orderRepository.update(order);
    }

    // -------- Remove Combo Selection Customisation --------

    public void removeComboSelectionCustomisation(
            int orderId, int orderItemId,
            int groupId, int optionId) {

        // Retrieve the order and ensure it can still be modified.
        Order order = getOrderById(orderId);
        order.ensureFoodEditable();

        // Find the ordered combo.
        OrderItem orderItem = getOrderItem(order, orderItemId);

        // Find the selected component from which the customisation will be removed.
        OrderComboSelection selection = getComboSelection(orderItem, groupId);

        // Remove the customisation from the selected component.
        selection.removeCustomisation(optionId);

        // Save the updated order.
        orderRepository.update(order);

    }

    /*
        ==============================
               ORDER VALIDATION
        ==============================
    */

    // -------- Validate Order Item --------

    private void validateOrderItem(OrderItem orderItem) {

        // Obtain the ID of the menu item ordered by the customer.
        int menuItemId = orderItem.getMenuItem().getMenuItemId();

        // Ensure that the ordered menu item can currently be ordered.
        if (!menuService.isMenuItemOrderable(menuItemId)) {
            throw new IllegalStateException("Menu item is currently unavailable: "
                            + orderItem.getMenuItem().getName());
        }

        // Retrieve the latest information about the menu item.
        MenuItem menuItem = menuService.getMenuItemById(menuItemId);

        // Validate the selected options according to whether the ordered
        // item is a combo or a regular item.
        if (menuItem.isCombo()) {

            validateComboSelections(orderItem, menuItem);

        } else {

            // Check every customisation selected for the regular item.
            for (OrderItemCustomisation customisation :
                    orderItem.getSelectedCustomisations()) {

                // Ensure that the customisation is still active and assigned
                // to the ordered menu item.
                validateCustomisation(menuItem, customisation.getOption().getOptionId());
            }
        }
    }

    // -------- Validate Combo Selections --------

    private void validateComboSelections(OrderItem orderItem, MenuItem combo) {

        // Go through every selection made by the customer.
        for (OrderComboSelection selection : orderItem.getComboSelections()) {

            // Obtain the IDs of the selected group and menu item.
            int groupId = selection.getGroup().getGroupId();

            int menuItemId = selection.getMenuItem().getMenuItemId();

            // Verify that the selected group still belongs to the current
            // configuration of the combo.
            ComboGroup group = getComboGroup(combo, groupId);

            // Verify that the selected menu item is still offered as a choice
            // within this group.
            getComboChoice(group, menuItemId);

            // Ensure that the selected component can still be ordered.
            if (!menuService.isMenuItemOrderable(menuItemId)) {
                throw new IllegalStateException("Selected combo component is " +
                        "currently unavailable: " + selection.getMenuItem().getName());
            }

            // Retrieve the latest information about the component.
            MenuItem component = menuService.getMenuItemById(menuItemId);

            // Go through all customisations selected for this individual combo component.
            for (OrderItemCustomisation customisation : selection.getSelectedCustomisations()) {

                // Ensure that each customisation is still active and assigned
                // to the selected component.
                validateCustomisation(component, customisation.getOption().getOptionId());

            }
        }
    }

    // -------- Validate Customisation --------

    private CustomisationOption validateCustomisation(MenuItem menuItem, int optionId) {

        // Retrieve the current information about the requested customisation from the database.
        CustomisationOption option = menuService.getCustomisationOptionById(optionId);

        // Customers cannot select an inactive customisation.
        if (!option.isActive()) {
            throw new IllegalStateException("Customisation option is currently unavailable");
        }

        // Go through the customisations assigned to this menu item.
        for (CustomisationOption assignedOption : menuItem.getCustomisations()) {

            // Return the requested option if it is assigned to this particular menu item.
            if (assignedOption.getOptionId() == optionId) {
                return option;
            }
        }

        // The customisation exists but is not allowed for the selected menu item.
        // For example: Extra cheese is not an available customisation for a brownie.
        throw new IllegalArgumentException("Customisation is not allowed for " +
                "this menu item");
    }

    // -------- Validate Order Before Submission --------

    private void validateOrderForSubmission(Order order) {

        // An empty order cannot be submitted to the kitchen.
        if (order.getItems().isEmpty()) {
            throw new IllegalStateException("Order must contain at least one item");
        }

        // Go through every item belonging to the order.
        for (OrderItem orderItem : order.getItems()) {

            // Ensure that the ordered item and all selected options can still be ordered.
            validateOrderItem(orderItem);

            // Regular items do not require combo selections.
            if (!orderItem.getMenuItem().isCombo()) {
                continue;
            }

            // Retrieve the latest configuration of the combo.
            MenuItem combo = menuService.getMenuItemById(
                    orderItem.getMenuItem().getMenuItemId());

            // Ensure that the customer has made a selection from every group
            // currently belonging to the combo.
            for (ComboGroup group : combo.getComboGroups()) {
                getComboSelection(orderItem, group.getGroupId());
            }
        }
    }

    /*
        ==============================
          ORDER LIFECYCLE MANAGEMENT
        ==============================
    */

    // -------- Submit Order --------

    public void submitOrder(int orderId) {

        // Retrieve the order that will be submitted.
        Order order = getOrderById(orderId);

        // Only draft orders can be submitted to the kitchen.
        if (order.getStatus() != OrderStatus.DRAFT) {
            throw new IllegalStateException("Only draft orders can be submitted");
        }

        // Ensure that the order is complete and all ordered items and selected
        // options are currently available.
        validateOrderForSubmission(order);

        // Record the current submission date and time.
        LocalDateTime submittedAt = LocalDateTime.now();

        // Obtain the order date from the submission time.
        LocalDate orderDate = submittedAt.toLocalDate();

        // Obtain the next order number for this date.
        int dailyOrderNumber = orderRepository.getNextDailyOrderNumber(orderDate);

        // Submit the order using the existing model method.
        // This changes its status from DRAFT to PENDING.
        order.submit(dailyOrderNumber, orderDate, submittedAt);

        // Save the submitted order so that
        // it becomes accessible to the kitchen.
        orderRepository.update(order);
    }

    // -------- Update Order Status --------

    public void updateOrderStatus(int orderId, OrderStatus newStatus) {

        // Retrieve the order whose status will be changed.
        Order order = getOrderById(orderId);

        // Before preparation begins, check that the order is still complete and
        // its selections remain available.
        // The waiter may have modified the order after submission.
        if (order.getStatus() == OrderStatus.PENDING
                && newStatus == OrderStatus.PREPARING) {
            validateOrderForSubmission(order);
        }

        // Change the order status.
        // The Order class prevents invalid status transitions.
        order.updateStatus(newStatus);

        // Save the updated order status.
        orderRepository.update(order);
    }

    // -------- Cancel Order --------

    public void cancelOrder(int orderId) {

        // Retrieve the order that will be cancelled.
        Order order = getOrderById(orderId);

        // Cancel the order and record the cancellation time. The Order class
        // ensures that only eligible draft and pending orders can be cancelled.
        order.cancel(LocalDateTime.now());

        // Save the cancelled order. Keep its record for historical purposes.
        orderRepository.update(order);
    }

}