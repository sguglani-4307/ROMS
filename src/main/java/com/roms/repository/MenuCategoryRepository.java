package com.roms.repository;

import com.roms.model.MenuCategory;

import java.util.List;
import java.util.Optional;

public interface MenuCategoryRepository {

    // Retrieve a specific category
    Optional<MenuCategory> findById(int categoryId);

    // Retrieve all categories
    List<MenuCategory> findAll();

    // Check whether a category exists
    boolean existsById(int categoryId);

    // Check whether an entity with the given name already exists.
    // Ignore capitalisation and whitespace (Before/after).
    boolean existsByName(String name);

    // Persist a new category
    void insert(MenuCategory category);

    // Update an existing category
    void update(MenuCategory category);

}