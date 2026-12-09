package com.roms.model;

/*
 * Defines a percentage-based or fixed-amount discount
 * that can be applied to a customer visit.
 */

import com.roms.enums.DiscountType;

import java.math.BigDecimal;

public class Discount {
    private int discountId;
    private String name;
    private DiscountType type;
    private BigDecimal value;
    private boolean active;

    // Create a new discount with a temporary ID.
    public Discount(String name, DiscountType type,
                    BigDecimal value, boolean active) {

        this(TemporaryIds.next(), name, type, value, active);
    }

    // Constructor also used to reconstruct existing discounts.
    public Discount(int discountId, String name,
                    DiscountType type, BigDecimal value,
                    boolean active) {

        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Name cannot be blank");
        }

        validateDiscount(type, value);

        if (discountId == 0) {
            throw new IllegalArgumentException("ID cannot be zero");
        }

        this.discountId = discountId;
        this.name = name;
        this.type = type;
        this.value = value;
        this.active = active;
    }

    // Replace the temporary ID with the permanent database ID.
    public void assignGeneratedId(int generatedId) {

        if (discountId >= 0 || generatedId <= 0) {
            throw new IllegalStateException("Only a new object can receive a " +
                    "positive generated ID");
        }

        this.discountId = generatedId;
    }

    private void validateDiscount(DiscountType type, BigDecimal value) {

        if (type == null || value == null || value.signum() < 0) {
            throw new IllegalArgumentException("Invalid Discount type or value");
        }

        if (type == DiscountType.PERCENTAGE &&
                value.compareTo(new BigDecimal("100")) > 0) {

            throw new IllegalArgumentException("Percentage cannot exceed 100");
        }
    }


    public int getDiscountId() {
        return discountId;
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

    public DiscountType getType() {
        return type;
    }

    public void setType(DiscountType type) {
        validateDiscount(type, this.value);
        this.type = type;
    }

    public BigDecimal getValue() {
        return value;
    }

    public void setValue(BigDecimal value) {
        validateDiscount(this.type, value);
        this.value = value;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
