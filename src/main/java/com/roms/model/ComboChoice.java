package com.roms.model;

/*
 * Menu item that can be selected with in a combo group
 * including its additional charge (if applicable)
 */

import java.math.BigDecimal;

public class ComboChoice {
    private final int choiceId;

    private final MenuItem menuItem;
    // Menu item associated with this choice cannot
    // be changed after the choice has been created

    private BigDecimal additionalPrice;

    public ComboChoice(int choiceId, MenuItem menuItem, BigDecimal additionalPrice) {

        if (menuItem == null || menuItem.isCombo()) {
            throw new IllegalArgumentException("Combo choices must reference regular menu items");
        }

        if( additionalPrice == null || additionalPrice.signum() < 0){
            throw new IllegalArgumentException("Invalid additional price");
        }

        this.choiceId = choiceId;
        this.menuItem = menuItem;
        this.additionalPrice = additionalPrice;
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
