package com.roms.service;

import com.roms.model.*;
import com.roms.repository.*;

import java.util.List;

public class DiscountService {

    private final DiscountRepository discountRepository;
    private final TableVisitRepository visitRepository;

    public DiscountService(
            DiscountRepository discountRepository,
            TableVisitRepository visitRepository) {

        this.discountRepository = discountRepository;
        this.visitRepository = visitRepository;
    }

    /*
        ==============================
          DISCOUNT RETRIEVAL
        ==============================
    */

    // -------- Get Discount By ID --------

    public Discount getDiscountById(int discountId) {

        // Retrieve the discount and verify that it exists.
        return discountRepository.findById(discountId).orElseThrow(
                () -> new IllegalArgumentException("Discount does not exist"));
    }

    // -------- Get All Discounts --------

    public List<Discount> getAllDiscounts() {

        // Retrieve all registered discounts, including inactive discounts.
        return discountRepository.findAll();

    }

    // -------- Get Active Discounts --------

    public List<Discount> getActiveDiscounts() {

        // Retrieve discounts that can currently be applied to customer visits.
        return discountRepository.findAllActive();
    }


    /*
        ==============================
            DISCOUNT MANAGEMENT
        ==============================
    */

    // -------- Add Discount --------

    public void addDiscount(Discount discount) {

        // Ensure that a discount object has been provided.
        if (discount == null) {
            throw new IllegalArgumentException("Discount cannot be null");
        }

        // Prevent discounts from having duplicate IDs.
        if (discountRepository.existsById(discount.getDiscountId())) {
            throw new IllegalArgumentException("Discount ID already exists");
        }

        // Prevent discounts from having duplicate names.
        if (discountRepository.existsByName(discount.getName())) {
            throw new IllegalArgumentException("Discount name already exists");
        }

        // Persist the newly created discount.
        discountRepository.insert(discount);
    }

    // -------- Update Discount --------

    public void updateDiscount(Discount discount) {

        // Ensure that a discount object has been provided.
        if (discount == null) {
            throw new IllegalArgumentException("Discount cannot be null");
        }

        // Retrieve the original discount from the database.
        Discount existingDiscount = getDiscountById(discount.getDiscountId());

        // Determine whether the proposed name differs from the existing name.
        boolean hasNameChanged =
                !(existingDiscount.getName().trim()
                        .equalsIgnoreCase(discount.getName().trim()));

        // Only perform duplicate-name validation if the discount name has changed.
        if (hasNameChanged) {
            if (discountRepository.existsByName(discount.getName())) {
                throw new IllegalArgumentException("Discount name already exists");
            }
        }

        // Persist the updated discount.
        discountRepository.update(discount);
    }

    // -------- Remove Discount --------

    public void removeDiscount(int discountId) {

        // Retrieve the discount and verify that it exists.
        Discount discount = getDiscountById(discountId);

        // Deactivate the discount instead of deleting it
        // to preserve historical billing information.
        discount.setActive(false);

        // Persist the updated discount.
        discountRepository.update(discount);
    }


    /*
        ==============================
            VISIT DISCOUNT MANAGEMENT
        ==============================
    */

    // -------- Apply Discount --------

    public void applyDiscount(int visitId, int discountId) {

        // Retrieve the customer visit to which the discount will be applied.
        TableVisit visit = getVisitById(visitId);

        // Retrieve the requested discount.
        Discount discount = getDiscountById(discountId);

        // Create a copy of the discount to preserve its current name, type and value.
        Discount appliedDiscount = new Discount(
                discount.getDiscountId(),
                discount.getName(),
                discount.getType(),
                discount.getValue(),
                discount.isActive());

        // Apply the discount to the customer visit.
        // The model prevents applying inactive discounts or modifying
        // discounts for closed visits.
        visit.setDiscount(appliedDiscount);

        // Persist the updated customer visit.
        visitRepository.update(visit);
    }

    // -------- Remove Discount From Visit --------

    public void removeDiscountFromVisit(int visitId) {

        // Retrieve the customer visit.
        TableVisit visit = getVisitById(visitId);

        // Assigning null removes the existing discount.
        // The model prevents changes to closed visits.
        visit.setDiscount(null);

        // Persist the updated customer visit.
        visitRepository.update(visit);
    }

    // -------- Get Visit By ID --------

    private TableVisit getVisitById(int visitId) {

        // Retrieve the customer visit and verify that it exists.
        return visitRepository.findById(visitId).orElseThrow(
                () -> new IllegalArgumentException("Customer visit does not exist"));
    }

}