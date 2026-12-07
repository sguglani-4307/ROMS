package com.roms.model;

/*
 * Represents the category of the menu item such as Burgers, drinks, desserts etc
 */

public class MenuCategory {
    private final int categoryId;
    private String name;
    private boolean active;

    public MenuCategory(int categoryId, String name, boolean active) {

        if (name == null || name.isBlank()){
            throw new IllegalArgumentException("Name cannot be blank");
        }

        this.categoryId = categoryId;
        this.name = name;
        this.active = active;
    }

    public int getCategoryId() {
        return categoryId;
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

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
