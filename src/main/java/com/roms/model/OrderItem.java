package com.roms.model;

/*
 * Represents a customers ORDERED menu item, along with charged price (at the time of ordering),
 * selected customisations, and combo selections.
 */

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class OrderItem {
    private int orderItemID;
    private final MenuItem menuItem;
    private int quantity;
    private final BigDecimal unitPrice;
    private final List<OrderItemCustomisation> selectedCustomisations;
    private final List<OrderComboSelection> comboSelections;

    // Create a new order item with a temporary ID.
    public OrderItem(MenuItem menuItem, int quantity,
                     BigDecimal unitPrice) {

        this(TemporaryIds.next(), menuItem, quantity, unitPrice);
    }

    // Initialize an order item using the supplied ID.
    public OrderItem(int orderItemID, MenuItem menuItem,
                     int quantity, BigDecimal unitPrice) {

        if (menuItem == null || unitPrice == null ||
                unitPrice.signum() < 0) {

            throw new IllegalArgumentException("Invalid menu item or unit price");
        }

        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than zero");
        }

        if (orderItemID == 0) {
            throw new IllegalArgumentException("ID cannot be zero");
        }

        this.orderItemID = orderItemID;
        this.menuItem = menuItem;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.selectedCustomisations = new ArrayList<>();
        this.comboSelections = new ArrayList<>();
    }

    // Replace the temporary ID with the permanent database ID.
    public void assignGeneratedId(int generatedId) {

        if (orderItemID >= 0 || generatedId <= 0) {
            throw new IllegalStateException("Only a new object can receive a " +
                    "positive generated ID");
        }

        this.orderItemID = generatedId;
    }


    public int getOrderItemID() {
        return orderItemID;
    }

    public MenuItem getMenuItem() {
        return menuItem;
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {

        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than zero");
        }

        this.quantity = quantity;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public List<OrderItemCustomisation> getSelectedCustomisations() {
        return List.copyOf(selectedCustomisations);
    }

    public List<OrderComboSelection> getComboSelections() {
        return List.copyOf(comboSelections);
    }

    public void addCustomisation(OrderItemCustomisation customisation) {

        if (customisation == null) {
            throw new IllegalArgumentException("Customisation cannot be null");
        }

        if (menuItem.isCombo()) {
            throw new IllegalStateException("Combo Customisations belong to individual item selections");
        }

        /*
         * Verify that the customisation is allowed for the selected combo component.
         * For example, a customisation like extra cheese to drinks or desserts is not allowed
         */
        boolean validCustomisation = false;

        for (CustomisationOption option : menuItem.getCustomisations()) {
            if (option.getOptionId() == customisation.getOption().getOptionId()) {
                validCustomisation = true;
                break;
            }
        }

        if (!validCustomisation) {
            throw new IllegalArgumentException("Customisation is not allowed for this menu item");
        }


        for (OrderItemCustomisation existingCustomisation : selectedCustomisations) {
            if (existingCustomisation.getOption().getOptionId() == customisation.getOption().getOptionId()) {
                return; //If the customisation already exists, do nothing
            }
        }
        selectedCustomisations.add(customisation);
    }

    public void removeCustomisation(int optionId) {
        selectedCustomisations.removeIf(customisation ->
                customisation.getOption().getOptionId() == optionId);
    }
    /*
     First compares optionId of the customisation of the choice being removed with the optionId
     existing customisation and remove it if a match is found
    */


    public void addComboSelection(OrderComboSelection selection) {

        if (selection == null) {
            throw new IllegalArgumentException("Combo selection cannot be null");
        }

        // Item selections for a combo can only be made to a combo order items
        if (!menuItem.isCombo()) {
            throw new IllegalStateException("Cannot add combo selections to a regular item");
        }


        /*
         * Invalid combo group and choice check
         */
        boolean validGroup = false;
        boolean validChoice = false;

        for (ComboGroup group : menuItem.getComboGroups()) {

            /* Outer Loop:
             * Check if the selection for the combo item exists in the group belonging
             * to the combo.
             * For example, If the combo groups contain only Main, side, and drinks,
             * selecting a desert is not allowed for this particular combo.
             */

            if (group.getGroupId() == selection.getGroup().getGroupId()) {
                validGroup = true;

                /*
                 * Inner loop:
                 * Check if the choice for the combo item exists in the valid belonging
                 * to the group.
                 * For example, If the only allowed choices for the desert group for this
                 * particular combo are ice cream or brownie, cheesecake is not an
                 * available choice for this combo.
                 */

                for (ComboChoice choice : group.getChoices()) {
                    if (choice.getMenuItem().getMenuItemId() == selection.getMenuItem().getMenuItemId()) {
                        validChoice = true;
                        break;
                    }
                }

                break;
            }
        }

        if (!validGroup || !validChoice) {
            throw new IllegalArgumentException("Invalid combo group or selected item");
        }


        /*
         * Single choice from each group can be added to the combo.
         * For example, group name = sides (fries, onion rings, etc) and id = 2
         * If fries are already added to the combo ( groupId = 2 already exists),
         * Onion rings cannot be added.
         */
        for (OrderComboSelection existing : comboSelections) {
            if (existing.getGroup().getGroupId() == selection.getGroup().getGroupId()) {
                return;
            }
        }
        comboSelections.add(selection);
    }


    /*
     * First compares groupId of the Combo selection being removed with the groupId
     * of the existing Combo selection and removes it if a match is found
     */
    public void removeComboSelection(int groupId) {
        comboSelections.removeIf(selection ->
                selection.getGroup().getGroupId() == groupId);
    }


    public BigDecimal calculateUnitTotal() {
        BigDecimal total = unitPrice;

        //Customisations of ordinary menu items
        for (OrderItemCustomisation customisations : selectedCustomisations) {
            total = total.add(customisations.getChargedPrice());
        }

        //Selections and customisations for combo meals
        for (OrderComboSelection selection : comboSelections) {
            total = total.add(selection.getAdditionalPrice());

            for (OrderItemCustomisation customisations : selection.getSelectedCustomisations()) {
                total = total.add(customisations.getChargedPrice());
            }
        }

        return total;
    }

    public BigDecimal calculateLineTotal() {
        return calculateUnitTotal().multiply(BigDecimal.valueOf(quantity));
    }

    // Reconstruct an existing order item using its original charged price,
    // customisations and combo selections.
    public static OrderItem restore(int orderItemId, MenuItem menuItem, int quantity,
            BigDecimal unitPrice, List<OrderItemCustomisation> customisations,
            List<OrderComboSelection> selections) {

        if (orderItemId <= 0) {
            throw new IllegalArgumentException("Invalid saved order item ID");
        }

        OrderItem item = new OrderItem(orderItemId, menuItem, quantity, unitPrice);

        // Restore the customer's original customisations and combo selections.
        item.selectedCustomisations.addAll(List.copyOf(customisations));

        item.comboSelections.addAll(List.copyOf(selections));

        return item;
    }

}

