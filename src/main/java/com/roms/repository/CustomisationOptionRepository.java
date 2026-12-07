package com.roms.repository;

import com.roms.model.CustomisationOption;

import java.util.List;
import java.util.Optional;

public interface CustomisationOptionRepository {

    // Retrieve a specific customisation option
    Optional<CustomisationOption> findById(int optionId);

    // Retrieve all customisation options
    List<CustomisationOption> findAll();

    // Check whether a customisation option exists
    boolean existsById(int optionId);

    // Check whether an entity with the given name already exists.
    // Ignore capitalisation and whitespace (Before/after).
    boolean existsByName(String name);

    // Persist a new customisation option
    void insert(CustomisationOption option);

    // Update an existing customisation option
    void update(CustomisationOption option);

}