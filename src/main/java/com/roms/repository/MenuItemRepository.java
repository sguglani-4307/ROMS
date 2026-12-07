package com.roms.repository;

import com.roms.model.MenuItem;

import java.util.List;
import java.util.Optional;

public interface MenuItemRepository {

    // Retrieve a specific menu item
    Optional<MenuItem> findById(int menuItemId);

    // Retrieve all menu items
    List<MenuItem> findAll();

    // Retrieve available menu items
    List<MenuItem> findAllAvailable();

    // Retrieve menu items belonging to a category
    List<MenuItem> findByCategoryId(int categoryId);

    // Check whether a menu item with the given ID exists
    boolean existsById(int menuItemId);

    // Check whether a menu item with the given name exists
    // The comparison must be case-insensitive
    boolean existsByName(String name);

    // Save a new menu item and its configuration
    void insert(MenuItem menuItem);

    // Update an existing menu item and its configuration
    void update(MenuItem menuItem);

    // Update the availability of a menu item
    void updateAvailability(int menuItemId, boolean available);

}