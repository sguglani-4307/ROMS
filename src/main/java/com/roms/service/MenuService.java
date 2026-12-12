package com.roms.service;

import com.roms.model.*;
import com.roms.repository.*;

import java.util.ArrayList;
import java.util.List;

public class MenuService {

    private final AuthenticationService authenticationService;

    private final MenuItemRepository menuItemRepository;
    private final MenuCategoryRepository menuCategoryRepository;
    private final CustomisationOptionRepository customisationOptionRepository;

    public MenuService(
            MenuItemRepository menuItemRepository,
            MenuCategoryRepository menuCategoryRepository,
            CustomisationOptionRepository customisationOptionRepository,
            AuthenticationService authenticationService) {

        this.menuItemRepository = menuItemRepository;
        this.menuCategoryRepository = menuCategoryRepository;
        this.customisationOptionRepository = customisationOptionRepository;
        this.authenticationService = java.util.Objects.requireNonNull(authenticationService);
    }

    // MENU ITEM RETRIEVAL

    // The menu item can be retrieved by its ID, even if it is not currently available.
    public MenuItem getMenuItemById(int menuItemId) {

        authenticationService.requireAuthenticatedUser();

        return menuItemRepository
                .findById(menuItemId)
                .orElseThrow(() -> new IllegalArgumentException("Menu item does not exist"));
    }

    // Returns all menu items including those currently unavailable.
    public List<MenuItem> getAllMenuItems() {

        authenticationService.requireAuthenticatedUser();

        return menuItemRepository.findAll();
    }

    // Returns menu items and combinations which can be ordered based on category and combo
    // selections.
    public List<MenuItem> getAvailableMenuItems() {

        authenticationService.requireAuthenticatedUser();

        List<MenuItem> availableItems = menuItemRepository.findAllAvailable();

        List<MenuItem> orderableItems = new ArrayList<>();

        for (MenuItem item : availableItems) {

            if (isMenuItemOrderable(item)) {

                orderableItems.add(item);
            }
        }

        return orderableItems;
    }

    // Lists all menu items associated with a given category, regardless of availability.
    public List<MenuItem> getMenuItemsByCategory(int categoryId) {

        authenticationService.requireAuthenticatedUser();

        getCategoryById(categoryId);

        return menuItemRepository.findByCategoryId(categoryId);
    }

    // Lists available menu items belonging to the given category.
    public List<MenuItem> getAvailableMenuItemsByCategory(int categoryId) {

        authenticationService.requireAuthenticatedUser();

        List<MenuItem> categoryItems = getMenuItemsByCategory(categoryId);

        List<MenuItem> orderableItems = new ArrayList<>();

        for (MenuItem item : categoryItems) {

            if (isMenuItemOrderable(item)) {
                orderableItems.add(item);
            }
        }

        return orderableItems;
    }

    // CATEGORY RETRIEVAL

    // Looks up menu category, including inactive ones, by ID.
    public MenuCategory getCategoryById(int categoryId) {

        authenticationService.requireAuthenticatedUser();

        return menuCategoryRepository
                .findById(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("Menu category does not exist"));
    }

    // Lists all menu categories, including those that are inactive.
    public List<MenuCategory> getAllCategories() {

        authenticationService.requireAuthenticatedUser();

        return menuCategoryRepository.findAll();
    }

    // CUSTOMISATION RETRIEVAL

    // Looks up the customization option, even if it is currently inactive, using the given ID.
    public CustomisationOption getCustomisationOptionById(int optionId) {

        authenticationService.requireAuthenticatedUser();

        return customisationOptionRepository
                .findById(optionId)
                .orElseThrow(() -> new IllegalArgumentException("Customisation option does not exist"));
    }

    // Lists all the customization options including inactive ones.
    public List<CustomisationOption> getAllCustomisationOptions() {

        authenticationService.requireAuthenticatedUser();

        return customisationOptionRepository.findAll();
    }

    // MENU ITEM MANAGEMENT

    // Enables managers to create menu items and configuration.
    public void addMenuItem(MenuItem item) {

        authenticationService.requireManager();

        validateMenuItem(item);

        if (item.getMenuItemId() >= 0) {
            throw new IllegalArgumentException("New menu item must have a temporary ID");
        }

        if (menuItemRepository.existsByName(item.getName())) {
            throw new IllegalArgumentException("Menu item name already exists");
        }

        menuItemRepository.insert(item);
    }

    // Enables managers to modify properties of menu items, keeping the item type the same.
    public void updateMenuItem(MenuItem item) {

        authenticationService.requireManager();

        validateMenuItem(item);

        MenuItem existingItem = getMenuItemById(item.getMenuItemId());

        if (existingItem.isCombo() != item.isCombo()) {
            throw new IllegalArgumentException("Menu item type cannot be changed");
        }

        boolean hasNameChanged =
                !(existingItem.getName().trim().equalsIgnoreCase(item.getName().trim()));

        /*
        Capitalisation and surrounding whitespace are ignored in the comparison. For example,
        "Fries" and " fries " are evaluated as the same name. To prevent the item from matching
        itself, we only check for duplicates when the name changes.
        */
        if (hasNameChanged) {

            if (menuItemRepository.existsByName(item.getName())) {
                throw new IllegalArgumentException("Menu item name already exists.");
            }
        }

        menuItemRepository.update(item);
    }

    // Removes a menu item from sale, while still keeping the item in the database.
    public void removeMenuItem(int menuItemId) {

        authenticationService.requireManager();

        setItemAvailability(menuItemId, false);
    }

    // Enables a manager to alter the availability of a menu item. Its configuration is
    // validated before being made available again.
    public void setItemAvailability(int menuItemId, boolean available) {

        authenticationService.requireManager();

        MenuItem item = getMenuItemById(menuItemId);

        item.setAvailable(available);

        // A manager may disable an incomplete menu item configuration.
        if (available) {
            validateMenuItem(item);
        }

        menuItemRepository.updateAvailability(menuItemId, available);
    }

    // Checks the combo configuration or customisation assignments of the menu item and
    // validates the category assigned to it.
    private void validateMenuItem(MenuItem item) {

        if (item == null) {
            throw new IllegalArgumentException("Menu item cannot be null");
        }

        getCategoryById(item.getCategory().getCategoryId());

        if (item.isCombo()) {
            validateComboConfiguration(item);
        } else {
            validateCustomisationAssignments(item);
        }
    }

    // Checks that the customisation options assigned to the menu item exist.
    private void validateCustomisationAssignments(MenuItem item) {

        for (CustomisationOption option : item.getCustomisations()) {

            getCustomisationOptionById(option.getOptionId());
        }
    }

    // Verifies the choices in combo groups. A choice within a combo group cannot be a combo.
    private void validateComboConfiguration(MenuItem item) {

        // An unavailable combo can be configured. However, before you make it available, it
        // must contain at least one group, and each group must contain at least one choice.
        if (item.isAvailable() && item.getComboGroups().isEmpty()) {
            throw new IllegalStateException("An available combo must contain combo groups");
        }

        for (ComboGroup group : item.getComboGroups()) {

            if (item.isAvailable() && group.getChoices().isEmpty()) {
                throw new IllegalStateException("Combo group contains no choices: " + group.getName());
            }

            for (ComboChoice choice : group.getChoices()) {

                MenuItem component = getMenuItemById(choice.getMenuItem().getMenuItemId());

                if (component.isCombo()) {
                    throw new IllegalArgumentException("Combo choices cannot reference other combos");
                }
            }
        }
    }

    // Tests if customers are currently able to purchase the item associated with the id.
    public boolean isMenuItemOrderable(int menuItemId) {

        authenticationService.requireAuthenticatedUser();

        MenuItem item = getMenuItemById(menuItemId);

        return isMenuItemOrderable(item);
    }

    // Determines if the item is currently available to purchase, is in an active category, and
    // if the item is a combo, validates if it is complete.
    private boolean isMenuItemOrderable(MenuItem item) {

        if (!item.isAvailable()) {
            return false;
        }

        MenuCategory category = getCategoryById(item.getCategory().getCategoryId());

        if (!category.isActive()) {
            return false;
        }

        if (!item.isCombo()) {
            return true;
        }

        // If the combo does not contain any combo groups,
        // customers cannot place an order for it.
        if (item.getComboGroups().isEmpty()) {
            return false;
        }

        /*
        Groups represent distinct parts of a combo, such as drinks and sides. An item on the
        menu is referenced by each choice within a group. For example, if fries are unavailable
        but poutine is available and is part of an active category, the customer can still
        complete the side group. If none of the choices within the drink group are available,
        however, the combo cannot be completed.
        */
        for (ComboGroup group : item.getComboGroups()) {

            boolean hasOrderableChoice = false;

            for (ComboChoice choice : group.getChoices()) {

                MenuItem component = getMenuItemById(choice.getMenuItem().getMenuItemId());

                // A combo cannot contain another combo as a choice.
                // Skip this choice if the referenced item is a combo.
                if (component.isCombo()) {
                    continue;
                }

                MenuCategory componentCategory =
                        getCategoryById(component.getCategory().getCategoryId());

                // A choice can be ordered if its menu item is
                // available and belongs to an active category.
                if (component.isAvailable() && componentCategory.isActive()) {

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

        return true;
    }

    // CATEGORY MANAGEMENT

    // Registers a new menu category with a name that is unique.
    public void addCategory(MenuCategory category) {

        authenticationService.requireManager();

        if (category == null) {
            throw new IllegalArgumentException("Menu category cannot be null");
        }

        if (category.getCategoryId() >= 0) {
            throw new IllegalArgumentException("New category must have a temporary ID");
        }

        if (menuCategoryRepository.existsByName(category.getName())) {
            throw new IllegalArgumentException("Menu category name already exists");
        }

        menuCategoryRepository.insert(category);
    }

    // Allows a manager to edit a menu category.
    public void updateCategory(MenuCategory category) {

        authenticationService.requireManager();

        if (category == null) {
            throw new IllegalArgumentException("Menu category cannot be null");
        }

        MenuCategory existingCategory = getCategoryById(category.getCategoryId());

        boolean hasNameChanged = !(existingCategory
                .getName()
                .trim()
                .equalsIgnoreCase(category.getName().trim()));

        // To prevent the category from matching itself, duplicate names are checked only when
        // the category's name changes.
        if (hasNameChanged) {

            if (menuCategoryRepository.existsByName(category.getName())) {
                throw new IllegalArgumentException("Menu category name already exists");
            }
        }

        menuCategoryRepository.update(category);
    }

    // Category is deactivated making any items in the category unavailable for purchase, while
    // keeping the category in the system.
    public void removeCategory(int categoryId) {

        authenticationService.requireManager();

        MenuCategory category = getCategoryById(categoryId);

        category.setActive(false);

        menuCategoryRepository.update(category);
    }

    // CUSTOMISATION MANAGEMENT

    // Registers a customisation option with a unique name.
    public void addCustomisationOption(CustomisationOption option) {

        authenticationService.requireManager();

        if (option == null) {
            throw new IllegalArgumentException("Customisation option cannot be null");
        }

        if (option.getOptionId() >= 0) {
            throw new IllegalArgumentException("New customisation option must " + "have a temporary ID");
        }

        if (customisationOptionRepository.existsByName(option.getName())) {
            throw new IllegalArgumentException("Customisation option name already exists");
        }

        customisationOptionRepository.insert(option);
    }

    // Allows a manager to edit customisation options.
    public void updateCustomisationOption(CustomisationOption option) {

        authenticationService.requireManager();

        if (option == null) {
            throw new IllegalArgumentException("Customisation option cannot be null");
        }

        CustomisationOption existingOption = getCustomisationOptionById(option.getOptionId());

        boolean hasNameChanged = !(existingOption
                .getName()
                .trim()
                .equalsIgnoreCase(option.getName().trim()));

        // To prevent the customisation option from matching itself, duplicate names are checked
        // only when the option's name changes.
        if (hasNameChanged) {

            if (customisationOptionRepository.existsByName(option.getName())) {
                throw new IllegalArgumentException("Customisation option name already exists");
            }
        }

        customisationOptionRepository.update(option);
    }

    // Keeps the record of the customisation option in the database, but deactivates it so
    // customers can't select it.
    public void removeCustomisationOption(int optionId) {

        authenticationService.requireManager();

        CustomisationOption option = getCustomisationOptionById(optionId);

        option.setActive(false);

        customisationOptionRepository.update(option);
    }
}
