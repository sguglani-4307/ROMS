package com.roms.model;

/*
 * Stores the combined financial summary of a customer visit.
 * Record class: immutable.
 */

import java.math.BigDecimal;

public record Bill(
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal taxAmount,
        BigDecimal total
) {
    public Bill {

        if (subtotal == null || discountAmount == null
                || taxAmount == null || total == null) {
            throw new IllegalArgumentException("Bill amounts cannot be null");
        }

        if (subtotal.signum() < 0 || discountAmount.signum() < 0
                || taxAmount.signum() < 0 || total.signum() < 0) {
            throw new IllegalArgumentException("Bill amounts cannot be negative");
        }

        if (discountAmount.compareTo(subtotal) > 0) {
            throw new IllegalArgumentException("Discount cannot exceed subtotal");
        }

        BigDecimal expectedTotal = subtotal.subtract(discountAmount).add(taxAmount);

        if (total.compareTo(expectedTotal) != 0) {
            throw new IllegalArgumentException("Bill total does not match the calculated amounts");
        }

    }
}
