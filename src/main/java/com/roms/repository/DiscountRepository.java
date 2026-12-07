package com.roms.repository;

import com.roms.model.Discount;

import java.util.List;
import java.util.Optional;

public interface DiscountRepository {

    // Retrieve a discount using its unique ID.
    Optional<Discount> findById(int discountId);

    // Retrieve all discounts, including inactive ones.
    List<Discount> findAll();

    // Retrieve discounts currently available for use.
    List<Discount> findAllActive();

    // Check whether a discount with the given ID exists.
    boolean existsById(int discountId);

    // Check whether the discount name is already in use.
    // Ignore capitalisation and whitespace (before/after).
    boolean existsByName(String name);

    // Save a newly created discount.
    void insert(Discount discount);

    // Save changes to an existing discount.
    void update(Discount discount);

}