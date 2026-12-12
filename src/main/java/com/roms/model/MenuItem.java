package com.roms.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/*
 * Defines an Item offered by the restaurant.
 * Includes its current price, customisations, availability, and combo configurations
 */

public class MenuItem {
    private int menuItemId;
    private String name;
    private String description;
    private BigDecimal price;
    private MenuCategory category;
    private boolean available;
    private final List<CustomisationOption> customisations;

    // Menu item type is determined at creation and
    // cannot be changed afterwards.
    private final boolean combo;

    private final List<ComboGroup> comboGroups;

    // Create a new menu item with a temporary ID.
    public MenuItem(
            String name,
            String description,
            BigDecimal price,
            MenuCategory category,
            boolean available,
            boolean combo) {

        this(TemporaryIds.next(), name, description, price, category, available, combo);
    }

    // Constructor also used to reconstruct existing menu items.
    public MenuItem(
            int menuItemId,
            String name,
            String description,
            BigDecimal price,
            MenuCategory category,
            boolean available,
            boolean combo) {

        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Menu item name cannot be blank");
        }

        if (price == null || price.signum() < 0) {
            throw new IllegalArgumentException("Invalid menu price");
        }

        if (category == null) {
            throw new IllegalArgumentException("Menu item category cannot be null");
        }

        if (menuItemId == 0) {
            throw new IllegalArgumentException("ID cannot be zero");
        }

        this.menuItemId = menuItemId;
        this.name = name;
        this.description = description;
        this.price = price;
        this.category = category;
        this.available = available;
        this.combo = combo;
        this.customisations = new ArrayList<>();
        this.comboGroups = new ArrayList<>();
    }

    // Replace the temporary ID with the permanent database ID.
    public void assignGeneratedId(int generatedId) {

        if (menuItemId >= 0 || generatedId <= 0) {
            throw new IllegalStateException("Only a new object can receive a " + "positive generated ID");
        }

        this.menuItemId = generatedId;
    }

    public int getMenuItemId() {
        return menuItemId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {

        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Menu item name cannot be blank");
        }
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        if (price == null || price.signum() < 0) {
            throw new IllegalArgumentException("Invalid menu price");
        }

        this.price = price;
    }

    public MenuCategory getCategory() {
        return category;
    }

    public void setCategory(MenuCategory category) {
        if (category == null) {
            throw new IllegalArgumentException("Menu item category cannot be null");
        }
        this.category = category;
    }

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }

    public List<CustomisationOption> getCustomisations() {
        return List.copyOf(customisations);
    }

    public boolean isCombo() {
        return combo;
    }

    public List<ComboGroup> getComboGroups() {
        return List.copyOf(comboGroups);
    }

    public void addCustomisation(CustomisationOption option) {

        // Customisations to combos can only be made
        if (combo) {
            throw new IllegalStateException("Combo customisations belong to selected components");
        }

        if (option == null) {
            throw new IllegalArgumentException("Customisation cannot be null");
        }

        for (CustomisationOption existing : customisations) {
            if (existing.getOptionId() == option.getOptionId()) {
                return;
            }
        }

        customisations.add(option);
    }

    public void removeCustomisation(CustomisationOption option) {

        if (option == null) {
            throw new IllegalArgumentException("Customisation cannot be null");
        }

        customisations.removeIf(existing -> existing.getOptionId() == option.getOptionId());
    }

    public void addComboGroup(ComboGroup group) {

        // Only Regular (singular) menu items that are not combos cannot have combo groups
        if (!combo) {
            throw new IllegalStateException("Regular menu items cannot have combo groups");
        }

        if (group == null) {
            throw new IllegalArgumentException("Combo Group cannot be null");
        }

        for (ComboGroup existing : comboGroups) {
            if (existing.getGroupId() == group.getGroupId()) {
                return;
                // If group already exists in the list, do nothing
            }
        }

        comboGroups.add(group);
    }

    public void removeComboGroup(int groupId) {
        comboGroups.removeIf(group -> group.getGroupId() == groupId);
        // Search for the combo group in the group list and remove if a match is found
    }
}
