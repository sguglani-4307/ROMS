package com.roms.model;

/*
 * Defines a customisation option (extra cheese, extra lettuce available
 * for an item including its current additional price.
 * What the customer CAN customise
 */

import java.math.BigDecimal;

public class CustomisationOption {

    private final int optionId;
    private String name;
    private BigDecimal additionalPrice;
    private boolean active;

    public CustomisationOption(int optionId, String name, BigDecimal additionalPrice, boolean active) {

        if (name == null || name.isBlank()){
            throw new IllegalArgumentException("Name cannot be blank");
        }

        if(additionalPrice == null || additionalPrice.signum() < 0){
            throw new IllegalArgumentException("Invalid additional price");
        }

        this.optionId = optionId;
        this.name = name;
        this.additionalPrice = additionalPrice;
        this.active = active;
    }

    public int getOptionId() {
        return optionId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {

        if (name == null || name.isBlank()){
            throw new IllegalArgumentException("Name cannot be blank");
        }
        
        this.name = name;
    }

    public BigDecimal getAdditionalPrice() {
        return additionalPrice;
    }

    public void setAdditionalPrice(BigDecimal additionalPrice) {

        if(additionalPrice == null || additionalPrice.signum() < 0){
            throw new IllegalArgumentException("Invalid additional price");
        }

        this.additionalPrice = additionalPrice;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
