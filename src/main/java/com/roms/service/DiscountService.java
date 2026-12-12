package com.roms.service;

import com.roms.model.*;
import com.roms.enums.UserRole;
import com.roms.repository.*;
import com.roms.database.TransactionManager;

import java.util.List;

public class DiscountService {

    private final AuthenticationService authenticationService;

    private final DiscountRepository discountRepository;
    private final TableVisitRepository visitRepository;

    public DiscountService(
            DiscountRepository discountRepository,
            TableVisitRepository visitRepository,
            AuthenticationService authenticationService) {

        this.discountRepository = discountRepository;
        this.visitRepository = visitRepository;
        this.authenticationService = java.util.Objects.requireNonNull(authenticationService);
    }

    // DISCOUNT RETRIEVAL

    // Allows waiters and managers to look up discounts.
    public Discount getDiscountById(int discountId) {

        requireDiscountAccess();

        return discountRepository
                .findById(discountId)
                .orElseThrow(() -> new IllegalArgumentException("Discount does not exist"));
    }

    // Lists all discounts for managers, both active and inactive.
    public List<Discount> getAllDiscounts() {

        authenticationService.requireManager();

        return discountRepository.findAll();
    }

    // Returns discounts available to be applied to a customer’s visit.
    public List<Discount> getActiveDiscounts() {

        requireDiscountAccess();

        return discountRepository.findAllActive();
    }

    // DISCOUNT MANAGEMENT

    // Lets a manager add a discount to the system with a unique name.
    public void addDiscount(Discount discount) {

        authenticationService.requireManager();

        if (discount == null) {
            throw new IllegalArgumentException("Discount cannot be null");
        }

        if (discount.getDiscountId() >= 0) {
            throw new IllegalArgumentException("New discount must have a temporary ID");
        }

        if (discountRepository.existsByName(discount.getName())) {
            throw new IllegalArgumentException("Discount name already exists");
        }

        discountRepository.insert(discount);
    }

    // Lets a manager change a discount on the system.
    public void updateDiscount(Discount discount) {

        authenticationService.requireManager();

        if (discount == null) {
            throw new IllegalArgumentException("Discount cannot be null");
        }

        Discount existingDiscount = getDiscountById(discount.getDiscountId());

        boolean hasNameChanged = !(existingDiscount
                .getName()
                .trim()
                .equalsIgnoreCase(discount.getName().trim()));

        // Capitalization and surrounding whitespace are ignored in the name comparison. To
        // prevent the discount from matching itself, duplicate names are checked only when the
        // name changes.
        if (hasNameChanged) {
            if (discountRepository.existsByName(discount.getName())) {
                throw new IllegalArgumentException("Discount name already exists");
            }
        }

        discountRepository.update(discount);
    }

    // Disables discount, making it inactive, but is still present in database.
    public void removeDiscount(int discountId) {

        authenticationService.requireManager();

        Discount discount = getDiscountById(discountId);

        discount.setActive(false);

        discountRepository.update(discount);
    }

    // VISIT DISCOUNT MANAGEMENT

    // Applies active discount to the visit.
    public void applyDiscount(int visitId, int discountId) {

        requireDiscountAccess();

        TransactionManager.inTransaction(() -> {
            TableVisit visit = getVisitById(visitId);

            Discount discount = getDiscountById(discountId);

            /*
            The visit in memory copies the details of the active discount. ID of the discount is
            saved in database. This means details of the discount can be modified, and this
            modification will be reflected when the visit is reloaded from database prior to
            finalizing the visit bill.
            */

            Discount appliedDiscount = new Discount(
                    discount.getDiscountId(),
                    discount.getName(),
                    discount.getType(),
                    discount.getValue(),
                    discount.isActive());

            visit.setDiscount(appliedDiscount);

            visitRepository.update(visit);
        });
    }

    // Clears any discounts applied to the visit.
    public void removeDiscountFromVisit(int visitId) {

        requireDiscountAccess();

        TransactionManager.inTransaction(() -> {
            TableVisit visit = getVisitById(visitId);

            // The current discount assigned to the visit is removed if you pass null.
            visit.setDiscount(null);

            visitRepository.update(visit);
        });
    }

    // Loads the visit to edit the discount.
    private TableVisit getVisitById(int visitId) {

        return visitRepository
                .findById(visitId)
                .orElseThrow(() -> new IllegalArgumentException("Customer visit does not exist"));
    }

    // Only waiters and managers can perform these operations.
    private void requireDiscountAccess() {

        authenticationService.requireRole(UserRole.WAITER, UserRole.MANAGER);
    }
}
