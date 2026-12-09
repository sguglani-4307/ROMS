package com.roms.model;

/*
 * Represents what the customer selected from the combo group,
 * selected customisation made to the combo items and its charged surcharge
 */

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class OrderComboSelection {
    private int selectionId;
    private final ComboGroup group;
    private final MenuItem menuItem;
    private final BigDecimal additionalPrice;
    private final List<OrderItemCustomisation> selectedCustomisations;

    // Create a new combo selection with a temporary ID.
    public OrderComboSelection(ComboGroup group, MenuItem menuItem,
                               BigDecimal additionalPrice) {

        this(TemporaryIds.next(), group, menuItem, additionalPrice);
    }

    // Initialize a combo selection using the supplied ID.
    public OrderComboSelection(int selectionId, ComboGroup group, MenuItem menuItem,
                               BigDecimal additionalPrice) {

        if (group == null || menuItem == null ||
                additionalPrice == null ||
                additionalPrice.signum() < 0) {

            throw new IllegalArgumentException("Invalid combo selection");
        }

        // Only regular menu items can be selected from a combo group.
        if (menuItem.isCombo()) {
            throw new IllegalArgumentException("Combo selections must reference " +
                    "regular menu items");
        }

        if (selectionId == 0) {
            throw new IllegalArgumentException("ID cannot be zero");
        }

        this.selectionId = selectionId;
        this.group = group;
        this.menuItem = menuItem;
        this.additionalPrice = additionalPrice;
        this.selectedCustomisations = new ArrayList<>();
    }

    // Replace the temporary ID with the permanent database ID.
    public void assignGeneratedId(int generatedId) {

        if (selectionId >= 0 || generatedId <= 0) {
            throw new IllegalStateException("Only a new object can receive a " +
                    "positive generated ID");
        }

        this.selectionId = generatedId;
    }


    public int getSelectionId() {
        return selectionId;
    }

    public ComboGroup getGroup() {
        return group;
    }

    public MenuItem getMenuItem() {
        return menuItem;
    }

    public BigDecimal getAdditionalPrice() {
        return additionalPrice;
    }

    public List<OrderItemCustomisation> getSelectedCustomisations() {
        return List.copyOf(selectedCustomisations);
    }

    public void addCustomisation(OrderItemCustomisation customisation) {

        if (customisation == null) {
            throw new IllegalArgumentException(
                    "Customisation cannot be null");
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
            throw new IllegalArgumentException(
                    "Customisation is not allowed for this combo component");
        }

        for (OrderItemCustomisation existingCustomisation : selectedCustomisations) {
            if (existingCustomisation.getOption().getOptionId() == customisation.getOption().getOptionId()) {
                return; // If the customisation already exists, do nothing
            }
        }
        selectedCustomisations.add(customisation);
    }

    /*
     * First compares optionId of the customisation of the choice being removed
     * with the optionId existing customisation and remove it if a match is found
     */

    public void removeCustomisation(int optionId) {
        selectedCustomisations.removeIf(customisation ->
                customisation.getOption().getOptionId() == optionId);
    }


    // Reconstruct an existing combo selection using its original additional price and
    // selected customisations.
    public static OrderComboSelection restore(
            int selectionId,
            ComboGroup group,
            MenuItem menuItem,
            BigDecimal additionalPrice,
            List<OrderItemCustomisation> customisations) {

        if (selectionId <= 0) {
            throw new IllegalArgumentException(
                    "Invalid saved selection ID");
        }

        OrderComboSelection selection = new OrderComboSelection(
                selectionId, group, menuItem, additionalPrice);

        // Restore the customer's original customisations.
        selection.selectedCustomisations.addAll(
                List.copyOf(customisations));

        return selection;
    }
}
