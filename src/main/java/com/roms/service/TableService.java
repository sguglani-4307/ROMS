package com.roms.service;

import com.roms.model.*;
import com.roms.repository.*;
import com.roms.enums.TableStatus;

import java.time.LocalDateTime;
import java.util.List;

public class TableService {

    private final RestaurantTableRepository tableRepository;
    private final TableVisitRepository visitRepository;
    private final OrderRepository orderRepository;

    public TableService(
            RestaurantTableRepository tableRepository,
            TableVisitRepository visitRepository,
            OrderRepository orderRepository) {

        this.tableRepository = tableRepository;
        this.visitRepository = visitRepository;
        this.orderRepository = orderRepository;
    }


    /*
        ==============================
                TABLE RETRIEVAL
        ==============================
    */

    // -------- Get Table By ID --------

    public RestaurantTable getTableById(int tableId) {

        // Retrieve the table using its unique ID.
        // Throw an exception if the table does not exist.
        return tableRepository.findById(tableId).orElseThrow(() ->
                new IllegalArgumentException("Table does not exist"));
    }

    // -------- Get All Tables --------

    public List<RestaurantTable> getAllTables() {

        // Retrieve every table registered in the restaurant.
        return tableRepository.findAll();
    }

    // -------- Get Tables By Status --------

    public List<RestaurantTable> getTablesByStatus(TableStatus status) {

        // Ensure that a table status has been provided.
        if (status == null) {
            throw new IllegalArgumentException("Table status cannot be null");
        }

        // Retrieve all tables with the requested status.
        return tableRepository.findByStatus(status);
    }


    /*
        ==============================
                VISIT RETRIEVAL
        ==============================
    */

    // -------- Get Visit By ID --------

    public TableVisit getVisitById(int visitId) {

        // Retrieve the customer visit using its unique ID.
        // Throw an exception if the visit does not exist.
        return visitRepository.findById(visitId).orElseThrow(
                () -> new IllegalArgumentException("Customer visit does not exist"));
    }

    // -------- Get Open Visit By Table --------

    public TableVisit getOpenVisitByTable(int tableId) {

        // Verify that the restaurant table exists.
        getTableById(tableId);

        // Retrieve the current open visit belonging to the table.
        return visitRepository.findOpenByTableId(tableId).orElseThrow(
                () -> new IllegalStateException("Table does not have an open visit"));
    }

    // -------- Get Visits By Table --------

    public List<TableVisit> getVisitsByTable(int tableId) {

        // Verify that the restaurant table exists.
        getTableById(tableId);

        // Retrieve all previous and current customer visits associated with this table.
        return visitRepository.findByTableId(tableId);

    }


    /*
        ==============================
                TABLE MANAGEMENT
        ==============================
    */

    // -------- Add Table --------

    public void addTable(RestaurantTable table) {

        if (table == null) {
            throw new IllegalArgumentException("Restaurant table cannot be null");
        }

        // Prevent tables from having duplicate IDs.
        if (tableRepository.existsById(table.getTableId())) {
            throw new IllegalArgumentException("Table ID already exists");
        }

        // Prevent two restaurant tables from having the same table number.
        if (tableRepository.existsByTableNumber(table.getTableNumber())) {
            throw new IllegalArgumentException("Table number already exists");
        }

        // A newly registered table must initially be vacant because no customers
        // have been seated at it yet.
        if (table.getStatus() != TableStatus.VACANT) {
            throw new IllegalArgumentException("New tables must initially be vacant");
        }

        // Save the newly registered table.
        tableRepository.insert(table);
    }

    // -------- Update Table Capacity --------

    public void updateTableCapacity(int tableId, int capacity) {

        // Retrieve the table whose capacity will be changed.
        RestaurantTable table = getTableById(tableId);

        // Only allow capacity changes while the table is vacant.
        // This avoids changing seating arrangements while
        // customers occupy or have reserved the table.
        if (table.getStatus() != TableStatus.VACANT) {
            throw new IllegalStateException("Only vacant tables can have " +
                    "their capacity changed");
        }

        // Ensure that the table has no unsettled customer visit.
        if (visitRepository.existsOpenVisitByTableId(tableId)) {
            throw new IllegalStateException("Table still has an open customer visit");
        }

        // Assign the new seating capacity.
        // The model ensures that the capacity is positive.
        table.setCapacity(capacity);

        // Save the updated table.
        tableRepository.update(table);

    }

    // -------- Reserve Table --------

    public void reserveTable(int tableId) {

        // Retrieve the table that will be reserved.
        RestaurantTable table = getTableById(tableId);

        // Only vacant tables can be reserved.
        if (table.getStatus() != TableStatus.VACANT) {
            throw new IllegalStateException("Only vacant tables can be reserved");
        }

        // Ensure that the table has no open customer visit.
        if (visitRepository.existsOpenVisitByTableId(tableId)) {
            throw new IllegalStateException("Table still has an open customer visit");
        }

        // Save the new reservation status.
        tableRepository.updateStatus(tableId, TableStatus.RESERVED);
    }

    // -------- Cancel Reservation --------

    public void cancelReservation(int tableId) {

        // Retrieve the reserved table.
        RestaurantTable table = getTableById(tableId);

        // A reservation can only be cancelled if the table is currently reserved.
        if (table.getStatus() != TableStatus.RESERVED) {
            throw new IllegalStateException("Table is not reserved");
        }

        // Prevent a table with an open visit from becoming vacant.
        if (visitRepository.existsOpenVisitByTableId(tableId)) {
            throw new IllegalStateException("Table still has an open customer visit");
        }

        // Make the table available for other customers.
        tableRepository.updateStatus(tableId, TableStatus.VACANT);

    }

    // -------- Release Table --------

    public void releaseTable(int tableId) {

        // Retrieve the table that the customers have left.
        RestaurantTable table = getTableById(tableId);

        // Only occupied tables can be released.
        if (table.getStatus() != TableStatus.OCCUPIED) {
            throw new IllegalStateException("Only occupied tables can be released");
        }

        // Prevent the table from becoming vacant if its
        // current customer visit has not been closed.
        if (visitRepository.existsOpenVisitByTableId(tableId)) {
            throw new IllegalStateException("Close the customer visit before " +
                    "releasing the table");
        }

        // Mark the table as vacant so that new customers can be seated at it.
        tableRepository.updateStatus(tableId, TableStatus.VACANT);

    }

    /*
        ==============================
                VISIT MANAGEMENT
        ==============================
    */

    // -------- Open Customer Visit --------

    public TableVisit openVisit(int visitId, int tableId) {

        // Prevent customer visits from having duplicate IDs.
        if (visitRepository.existsById(visitId)) {
            throw new IllegalArgumentException("Customer visit ID already exists");
        }

        // Retrieve the table at which customers will be seated.
        RestaurantTable table = getTableById(tableId);

        // Customers can only begin a new visit at a vacant or reserved table.
        if (table.getStatus() != TableStatus.VACANT &&
                table.getStatus() != TableStatus.RESERVED) {

            throw new IllegalStateException("Table is already occupied");
        }

        // Ensure that the table does not already have an open customer visit.
        if (visitRepository.existsOpenVisitByTableId(tableId)) {
            throw new IllegalStateException("Table already has an open customer visit");
        }

        // Mark the retrieved table as occupied.
        table.setStatus(TableStatus.OCCUPIED);

        // Create a new customer visit using the current time.
        TableVisit visit = new TableVisit(visitId, table, LocalDateTime.now());

        // Save the new customer visit.
        visitRepository.insert(visit);

        // Save the table's new occupancy status.
        tableRepository.updateStatus(tableId, TableStatus.OCCUPIED);

        // Return the newly created visit.
        return visit;
    }

    // -------- Close Visit Without Bill --------

    public void closeVisitWithoutBill(int visitId) {

        // Retrieve the customer visit that will be closed.
        TableVisit visit = getVisitById(visitId);

        // Retrieve every order placed during this visit.
        List<Order> orders = orderRepository.findByVisitId(visitId);

        // Close the visit without generating a bill.
        // The TableVisit class ensures that the visit contains no orders
        // or only cancelled orders.
        visit.closeWithoutBill(orders, LocalDateTime.now());

        // Save the visit's closing time.
        visitRepository.update(visit);

    }
}