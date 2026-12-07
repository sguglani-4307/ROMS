package com.roms.model;

/*
 * Represents a customisation made my the customer, and stores the original charged price
 * What the customer DOES customises or did customise
 */

import java.math.BigDecimal;

public class OrderItemCustomisation {
    private final CustomisationOption option;
    private final BigDecimal chargedPrice;

    public OrderItemCustomisation(CustomisationOption option, BigDecimal chargedPrice) {

        if (option == null || chargedPrice == null || chargedPrice.signum() < 0) {
            throw new IllegalArgumentException("Invalid order item customisation");
        }

        this.option = option;
        this.chargedPrice = chargedPrice;
    }

    public CustomisationOption getOption() {
        return option;
    }

    public BigDecimal getChargedPrice() {
        return chargedPrice;
    }

}


