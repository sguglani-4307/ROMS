package com.roms.model;

/*
 * Defines a customisation option (extra cheese, extra lettuce available
 * for an item including its current additional price.
 * What the customer CAN customise
 */

import java.math.BigDecimal;

public class CustomisationOption {

    private int optionId;
    private String name;
    private BigDecimal additionalPrice;
    private boolean active;

    // Create a new customisation option with a temporary ID.
    public CustomisationOption(String name,
                               BigDecimal additionalPrice,
                               boolean active) {

        this(TemporaryIds.next(), name, additionalPrice, active);
    }

    // Constructor also used to reconstruct existing options.
    public CustomisationOption(int optionId, String name,
                               BigDecimal additionalPrice,
                               boolean active) {

        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Name cannot be blank");
        }

        if (additionalPrice == null || additionalPrice.signum() < 0) {
            throw new IllegalArgumentException("Invalid additional price");
        }

        if (optionId == 0) {
            throw new IllegalArgumentException("ID cannot be zero");
        }

        this.optionId = optionId;
        this.name = name;
        this.additionalPrice = additionalPrice;
        this.active = active;
    }

    // Replace the temporary ID with the permanent database ID.
    public void assignGeneratedId(int generatedId) {

        if (optionId >= 0 || generatedId <= 0) {
            throw new IllegalStateException("Only a new object can receive a " +
                    "positive generated ID");
        }

        this.optionId = generatedId;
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
