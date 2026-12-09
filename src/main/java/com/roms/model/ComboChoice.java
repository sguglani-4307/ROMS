package com.roms.model;

/*
 * Menu item that can be selected with in a combo group
 * including its additional charge (if applicable)
 */

import java.math.BigDecimal;

public class ComboChoice {
    private int choiceId;

    // Menu item associated with this choice cannot
    // be changed after the choice has been created.
    private final MenuItem menuItem;

    private BigDecimal additionalPrice;

    // Create a new combo choice with a temporary ID.
    public ComboChoice(MenuItem menuItem, BigDecimal additionalPrice) {

        this(TemporaryIds.next(), menuItem, additionalPrice);
    }

    // Constructor also used to reconstruct existing combo choices.
    public ComboChoice(int choiceId, MenuItem menuItem, BigDecimal additionalPrice) {

        if (menuItem == null || menuItem.isCombo()) {
            throw new IllegalArgumentException("Combo choices must reference regular menu items");
        }

        if (additionalPrice == null || additionalPrice.signum() < 0) {
            throw new IllegalArgumentException("Invalid additional price");
        }

        if (choiceId == 0) {
            throw new IllegalArgumentException("ID cannot be zero");
        }

        this.choiceId = choiceId;
        this.menuItem = menuItem;
        this.additionalPrice = additionalPrice;
    }

    // Replace the temporary ID with the permanent database ID.
    public void assignGeneratedId(int generatedId) {

        if (choiceId >= 0 || generatedId <= 0) {
            throw new IllegalStateException("Only a new object can receive a " +
                    "positive generated ID");
        }

        this.choiceId = generatedId;
    }


    public int getChoiceId() {
        return choiceId;
    }

    public MenuItem getMenuItem() {
        return menuItem;
    }

    public BigDecimal getAdditionalPrice() {
        return additionalPrice;
    }

    public void setAdditionalPrice(BigDecimal additionalPrice) {

        if( additionalPrice == null || additionalPrice.signum() < 0){
            throw new IllegalArgumentException("Invalid additional price");
        }

        this.additionalPrice = additionalPrice;
    }
}
