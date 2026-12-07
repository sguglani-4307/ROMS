package com.roms.service;

import com.roms.model.*;
import com.roms.repository.*;

import java.util.ArrayList;
import java.util.List;

public class MenuService {

    private final MenuItemRepository menuItemRepository;
    private final MenuCategoryRepository menuCategoryRepository;
    private final CustomisationOptionRepository customisationOptionRepository;

    public MenuService(
            MenuItemRepository menuItemRepository,
            MenuCategoryRepository menuCategoryRepository,
            CustomisationOptionRepository customisationOptionRepository) {

        this.menuItemRepository = menuItemRepository;
        this.menuCategoryRepository = menuCategoryRepository;
        this.customisationOptionRepository = customisationOptionRepository;
    }

    /*
        ==============================
            MENU ITEM RETRIEVAL
        ==============================
    */

    public MenuItem getMenuItemById(int menuItemId) {

        return menuItemRepository.findById(menuItemId).orElseThrow(() ->
                        new IllegalArgumentException("Menu item does not exist"));
    }

    public List<MenuItem> getAllMenuItems() {

        return menuItemRepository.findAll();
    }


    public List<MenuItem> getAvailableMenuItems() {

        // Retrieve all menu items that have been marked as available.
        List<MenuItem> availableItems = menuItemRepository.findAllAvailable();

        // Create a separate list to store menu items
        // that customers can currently order.
        List<MenuItem> orderableItems = new ArrayList<>();

        // Go through each menu item marked as available.
        for (MenuItem item : availableItems) {

            // Check whether the item satisfies all the requirements
            // for being ordered.
            if (isMenuItemOrderable(item)) {

                // Add the item to the list if it can be ordered.
                orderableItems.add(item);
            }
        }

        // Return only the menu items that customers can currently order.
        return orderableItems;
    }

    public List<MenuItem> getMenuItemsByCategory(int categoryId) {

        // Verify that the category exists
        getCategoryById(categoryId);

        return menuItemRepository.findByCategoryId(categoryId);
    }


    public List<MenuItem> getAvailableMenuItemsByCategory(int categoryId) {

        // Retrieve all menu items belonging to the selected category.
        // This also verifies that the category exists.
        List<MenuItem> categoryItems = getMenuItemsByCategory(categoryId);

        // Store only the items that customers can currently order.
        List<MenuItem> orderableItems = new ArrayList<>();

        // Go through each item belonging to the selected category.
        for (MenuItem item : categoryItems) {

            // Include the item only if it can currently be ordered.
            if (isMenuItemOrderable(item)) {
                orderableItems.add(item);
            }
        }

        // Return the orderable items from the selected category.
        return orderableItems;
    }


    /*
        ==============================
            CATEGORY RETRIEVAL
        ==============================
    */

    public MenuCategory getCategoryById(int categoryId) {

        return menuCategoryRepository.findById(categoryId).orElseThrow(() ->
                        new IllegalArgumentException("Menu category does not exist"));
    }

    public List<MenuCategory> getAllCategories() {

        return menuCategoryRepository.findAll();
    }

    /*
        ==============================
            CUSTOMISATION RETRIEVAL
        ==============================
    */

    public CustomisationOption getCustomisationOptionById(int optionId) {

        return customisationOptionRepository.findById(optionId).orElseThrow(() ->
                        new IllegalArgumentException("Customisation option does not exist"));
    }

    public List<CustomisationOption> getAllCustomisationOptions() {

        return customisationOptionRepository.findAll();
    }

    /*
        ==============================
            MENU ITEM MANAGEMENT
        ==============================
    */

    // -------- Add Menu Item --------

    public void addMenuItem(MenuItem item) {

        // Validate the menu item and its configuration
        validateMenuItem(item);

        // Prevent the creation of menu items with duplicate IDs
        if (menuItemRepository.existsById(item.getMenuItemId())) {
            throw new IllegalArgumentException("Menu item ID already exists");
        }

        // Prevent the creation of menu items with duplicate names
        if (menuItemRepository.existsByName(item.getName())) {
            throw new IllegalArgumentException("Menu item name already exists");
        }

        // Save the new menu item and its entire configuration
        menuItemRepository.insert(item);
    }

    // -------- Update Menu Item --------

    public void updateMenuItem(MenuItem item) {

        // Validate the updated menu item
        validateMenuItem(item);

        // Retrieve the original menu item from the database
        // Throws an exception if it does not exist
        MenuItem existingItem = getMenuItemById(item.getMenuItemId());

        // Prevent conversion between regular items and combos
        if (existingItem.isCombo() != item.isCombo()) {
            throw new IllegalArgumentException("Menu item type cannot be changed");
        }

        // Compare the original name with the proposed name
        // Ignore capitalisation differences and whitespace
        boolean hasNameChanged =

                // Equation inside !() checks if the proposed name and the
                // existing name is same. If it has, then it returns true
                // !(true) = false (Name has not changed)
                // !(false) = true (Proposed name is different)
                !(existingItem.getName().trim()
                        .equalsIgnoreCase(item.getName().trim()));

        // Only perform duplicate-name check if the name has changed,
        // preventing the item from being considered a duplicate of itself
        if (hasNameChanged) {

            // Check whether proposed name is already in use.
            if (menuItemRepository.existsByName(item.getName())){
                throw new IllegalArgumentException("Menu item name already exists.");
            }
        }

        // Persist the updated item and its configuration
        menuItemRepository.update(item);
    }

    // -------- Remove Menu Item --------

    public void removeMenuItem(int menuItemId) {

        // Deactivate the item instead of deleting it
        setItemAvailability(menuItemId, false);
    }

    // -------- Set Menu Item Availability --------

    public void setItemAvailability(int menuItemId, boolean available) {

        // Verify that the menu item exists and retrieve it
        MenuItem item = getMenuItemById(menuItemId);

        // Apply the proposed availability to the retrieved item
        item.setAvailable(available);

        // Only validate the configuration when the item is intended to
        // be made available again.
        if (available) {
            validateMenuItem(item);
        }

        // Update availability in the database
        menuItemRepository.updateAvailability(menuItemId, available);
    }

    // -------- Validate Menu Item --------

    private void validateMenuItem(MenuItem item) {

        // Ensure that a menu item object has been provided
        if (item == null) {
            throw new IllegalArgumentException("Menu item cannot be null");
        }

        // Verify that the assigned category exists
        getCategoryById(item.getCategory().getCategoryId());

        // Validate the configuration according to the item type
        if (item.isCombo()) {
            validateComboConfiguration(item);
        } else {
            validateCustomisationAssignments(item);
        }
    }

    // -------- Validate Customisation Assignments --------

    private void validateCustomisationAssignments(MenuItem item) {

        for (CustomisationOption option : item.getCustomisations()) {

            // Verify that the assigned option exists
            getCustomisationOptionById(option.getOptionId());
        }
    }

    // -------- Validate Combo Configuration --------

    private void validateComboConfiguration(MenuItem item) {

        // An enabled combo must contain at least one group
        if (item.isAvailable() && item.getComboGroups().isEmpty()) {
            throw new IllegalStateException("An available combo must contain combo groups");
        }

        // Iterate through all groups belonging to the combo
        for (ComboGroup group : item.getComboGroups()) {

            // If the combo is marked as available, ensure that each combo
            // group has at least one choice
            if (item.isAvailable() && group.getChoices().isEmpty()) {
                throw new IllegalStateException("Combo group contains no choices: "
                                + group.getName());
            }

            // Iterate through all choices belonging to the group
            for (ComboChoice choice : group.getChoices()) {

                // Verify that the referenced menu item exists
                MenuItem component = getMenuItemById(choice.getMenuItem().getMenuItemId());

                // Prevent nested combos
                if (component.isCombo()) {
                    throw new IllegalArgumentException("Combo choices cannot reference other combos");
                }
            }
        }
    }

    // -------- Check Menu Item Orderability --------

    public boolean isMenuItemOrderable(int menuItemId) {

        // Retrieve the menu item from the database using its ID.
        MenuItem item = getMenuItemById(menuItemId);

        // Check whether the retrieved menu item can currently
        // be ordered and return the result.
        return isMenuItemOrderable(item);
    }

    // -------- Evaluate Menu Item Orderability --------

    private boolean isMenuItemOrderable(MenuItem item) {

        // If item has been marked as unavailable, it cannot be ordered.
        if (!item.isAvailable()) {
            return false;
        }

        // Retrieve the category to check its current active status.
        MenuCategory category = getCategoryById(item.getCategory().getCategoryId());

        // If the category is inactive, none of the menu items
        // belonging to it can be ordered.
        if (!category.isActive()) {
            return false;
        }

        // If the item is not a combo, no further checks are needed.
        // It is available and belongs to an active category.
        if (!item.isCombo()) {
            return true;
        }

        // If the combo does not contain any combo groups,
        // customers cannot place an order for it.
        if (item.getComboGroups().isEmpty()) {
            return false;
        }

        // Check each combo group to ensure that customers
        // have at least one choice they can order.
        for (ComboGroup group : item.getComboGroups()) {

            // Initially assume that none of the choices
            // in the current group can be ordered.
            boolean hasOrderableChoice = false;

            // Go through each choice in the current combo group.
            for (ComboChoice choice : group.getChoices()) {

                // Retrieve the information of the choice (menu item)
                // from the database.
                MenuItem component = getMenuItemById(
                        choice.getMenuItem().getMenuItemId());

                // A combo cannot contain another combo as a choice.
                // Skip this choice if the referenced item is a combo.
                if (component.isCombo()) {
                    continue;
                }

                // Retrieve the category of the component
                // to check whether it is currently active.
                MenuCategory componentCategory = getCategoryById(
                        component.getCategory().getCategoryId());

                // A choice can be ordered if its menu item is
                // available and belongs to an active category.
                if (component.isAvailable() && componentCategory.isActive()) {

                    // At least one choice in the group can be ordered.
                    hasOrderableChoice = true;

                    // Stop checking the remaining choices because
                    // only one orderable choice is needed per group.
                    break;
                }
            }

            // If none of the choices in the current group can
            // be ordered, the entire combo cannot be ordered.
            if (!hasOrderableChoice) {
                return false;
            }
        }

        // All checks have passed. The combo is available, its category is active,
        // and every combo group contains at least one choice that can be ordered.
        return true;
    }


    /*
        ==============================
            CATEGORY MANAGEMENT
        ==============================
    */

    // -------- Add Category --------

    public void addCategory(MenuCategory category) {

        // Ensure that a category object has been provided
        if (category == null) {
            throw new IllegalArgumentException("Menu category cannot be null");
        }

        // Prevent the creation of categories with duplicate IDs
        if (menuCategoryRepository.existsById(category.getCategoryId())) {
            throw new IllegalArgumentException("Menu category ID already exists");
        }

        // Prevent the creation of categories with duplicate names
        if (menuCategoryRepository.existsByName(category.getName())) {
            throw new IllegalArgumentException("Menu category name already exists");
        }

        // Persist the new category
        menuCategoryRepository.insert(category);
    }

    // -------- Update Category --------

    public void updateCategory(MenuCategory category) {

        // Ensure that a category object has been provided
        if (category == null) {
            throw new IllegalArgumentException("Menu category cannot be null");
        }

        // Retrieve the original category from the database
        MenuCategory existingCategory = getCategoryById(category.getCategoryId());

        // Determine whether the proposed name differs from
        // the existing name, ignoring case and outer whitespace
        boolean hasNameChanged =
                !(existingCategory.getName().trim()
                        .equalsIgnoreCase(category.getName().trim()));

        // Only perform duplicate-name validation
        // if the category name has changed
        if (hasNameChanged) {

            // Check whether the proposed name is already in use
            if (menuCategoryRepository.existsByName(category.getName())) {
                throw new IllegalArgumentException("Menu category name already exists");
            }
        }

        // Persist the updated category
        menuCategoryRepository.update(category);
    }

    // -------- Remove Category --------

    public void removeCategory(int categoryId) {

        // Retrieve the category and verify that it exists
        MenuCategory category = getCategoryById(categoryId);

        // Deactivate the category instead of deleting it
        category.setActive(false);

        // Persist the updated category
        menuCategoryRepository.update(category);
    }


    /*
        ==============================
            CUSTOMISATION MANAGEMENT
        ==============================
    */

    // -------- Add Customisation Option --------

    public void addCustomisationOption(CustomisationOption option) {

        // Ensure that a customisation option has been provided
        if (option == null) {
            throw new IllegalArgumentException("Customisation option cannot be null");
        }

        // Prevent the creation of options with duplicate IDs
        if (customisationOptionRepository.existsById(option.getOptionId())) {
            throw new IllegalArgumentException("Customisation option ID already exists");
        }

        // Prevent the creation of options with duplicate names
        if (customisationOptionRepository.existsByName(option.getName())) {
            throw new IllegalArgumentException("Customisation option name already exists");
        }

        // Persist the new customisation option
        customisationOptionRepository.insert(option);
    }

    // -------- Update Customisation Option --------

    public void updateCustomisationOption(CustomisationOption option) {

        // Ensure that a customisation option has been provided
        if (option == null) {
            throw new IllegalArgumentException("Customisation option cannot be null");
        }

        // Retrieve the original option from the database
        CustomisationOption existingOption = getCustomisationOptionById(option.getOptionId());

        // Determine whether the proposed name differs from
        // the existing name, ignoring case and outer whitespace
        boolean hasNameChanged =
                !(existingOption.getName().trim()
                        .equalsIgnoreCase(option.getName().trim()));

        // Only perform duplicate-name validation
        // if the customisation option name has changed
        if (hasNameChanged) {

            // Check whether the proposed name is already in use
            if (customisationOptionRepository.existsByName(option.getName())) {
                throw new IllegalArgumentException("Customisation option name already exists");
            }
        }

        // Persist the updated customisation option
        customisationOptionRepository.update(option);
    }

    // -------- Remove Customisation Option --------

    public void removeCustomisationOption(int optionId) {

        // Retrieve the option and verify that it exists
        CustomisationOption option = getCustomisationOptionById(optionId);

        // Deactivate the option instead of deleting it
        option.setActive(false);

        // Persist the updated customisation option
        customisationOptionRepository.update(option);
    }


}