package com.roms.repository;

import com.roms.model.TableVisit;

import java.util.List;
import java.util.Optional;

public interface TableVisitRepository {

    // Retrieve a customer visit using its unique ID.
    Optional<TableVisit> findById(int visitId);

    // Retrieve all customer visits, including closed visits.
    List<TableVisit> findAll();

    // Retrieve all visits that have not been closed.
    List<TableVisit> findAllOpen();

    // Retrieve the current open visit belonging to a table.
    Optional<TableVisit> findOpenByTableId(int tableId);

    // Retrieve the history of customer visits for a table.
    List<TableVisit> findByTableId(int tableId);

    // Check whether a visit with the given ID exists.
    boolean existsById(int visitId);

    // Check whether a table already has an open visit.
    boolean existsOpenVisitByTableId(int tableId);

    // Save a newly created customer visit.
    void insert(TableVisit visit);

    // Save changes to an existing customer visit.
    void update(TableVisit visit);
}