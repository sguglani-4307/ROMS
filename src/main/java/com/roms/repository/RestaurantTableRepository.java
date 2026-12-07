package com.roms.repository;

import com.roms.model.RestaurantTable;
import com.roms.enums.TableStatus;

import java.util.List;
import java.util.Optional;

public interface RestaurantTableRepository {

    // Retrieve a specific restaurant table using its ID.
    Optional<RestaurantTable> findById(int tableId);

    // Retrieve all restaurant tables.
    List<RestaurantTable> findAll();

    // Retrieve tables with the specified status, such as VACANT,
    // OCCUPIED or RESERVED.
    List<RestaurantTable> findByStatus(TableStatus status);

    // Check whether a table with the given ID exists.
    boolean existsById(int tableId);

    // Check whether the restaurant already contains a table
    // with the given table number.
    boolean existsByTableNumber(int tableNumber);

    // Save a newly created restaurant table.
    void insert(RestaurantTable table);

    // Save changes made to an existing restaurant table.
    void update(RestaurantTable table);

    // Change the status of a particular table.
    void updateStatus(int tableId, TableStatus status);

}