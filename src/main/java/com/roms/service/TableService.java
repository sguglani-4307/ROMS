package com.roms.service;

import com.roms.model.*;
import com.roms.enums.UserRole;
import com.roms.repository.*;
import com.roms.enums.TableStatus;
import com.roms.database.TransactionManager;

import java.time.LocalDateTime;
import java.util.List;

public class TableService {

    private final AuthenticationService authenticationService;

    private final RestaurantTableRepository tableRepository;
    private final TableVisitRepository visitRepository;
    private final OrderRepository orderRepository;

    public TableService(
            RestaurantTableRepository tableRepository,
            TableVisitRepository visitRepository,
            OrderRepository orderRepository,
            AuthenticationService authenticationService) {

        this.tableRepository = tableRepository;
        this.visitRepository = visitRepository;
        this.orderRepository = orderRepository;
        this.authenticationService = java.util.Objects.requireNonNull(authenticationService);
    }

    // TABLE RETRIEVAL

    // Waiters and managers can retrieve a restaurant table by using its unique ID.
    public RestaurantTable getTableById(int tableId) {

        requireTableAccess();

        return tableRepository
                .findById(tableId)
                .orElseThrow(() -> new IllegalArgumentException("Table does not exist"));
    }

    // Retrieves all registered restaurant tables regardless of their current status.
    public List<RestaurantTable> getAllTables() {

        requireTableAccess();

        return tableRepository.findAll();
    }

    // Lists tables in the restaurant with the given status.
    public List<RestaurantTable> getTablesByStatus(TableStatus status) {

        requireTableAccess();

        if (status == null) {
            throw new IllegalArgumentException("Table status cannot be null");
        }

        return tableRepository.findByStatus(status);
    }

    // VISIT RETRIEVAL

    // Checks on previous or existing customer visits based on the given visit ID.
    public TableVisit getVisitById(int visitId) {

        requireTableAccess();

        return visitRepository
                .findById(visitId)
                .orElseThrow(() -> new IllegalArgumentException("Customer visit does not exist"));
    }

    // Returns the open TableVisit that is currently associated with the given restaurant table.
    public TableVisit getOpenVisitByTable(int tableId) {

        requireTableAccess();

        getTableById(tableId);

        return visitRepository
                .findOpenByTableId(tableId)
                .orElseThrow(() -> new IllegalStateException("Table does not have an open visit"));
    }

    // Lists current and previous customer visits on a table.
    public List<TableVisit> getVisitsByTable(int tableId) {

        requireTableAccess();

        getTableById(tableId);

        return visitRepository.findByTableId(tableId);
    }

    // TABLE MANAGEMENT

    // Enables a manager to register a vacant restaurant table with a unique table number.
    public void addTable(RestaurantTable table) {

        authenticationService.requireManager();

        if (table == null) {
            throw new IllegalArgumentException("Restaurant table cannot be null");
        }

        if (table.getTableId() >= 0) {
            throw new IllegalArgumentException("New table must have a temporary ID");
        }

        if (tableRepository.existsByTableNumber(table.getTableNumber())) {
            throw new IllegalArgumentException("Table number already exists");
        }

        if (table.getStatus() != TableStatus.VACANT) {
            throw new IllegalArgumentException("New tables must initially be vacant");
        }

        tableRepository.insert(table);
    }

    // Allows managers to update seating capacity on unused tables.
    public void updateTableCapacity(int tableId, int capacity) {

        authenticationService.requireManager();

        RestaurantTable table = getTableById(tableId);

        // Do not alter the seating capacity of the table if customers are already seated, or if
        // a table has been reserved.
        if (table.getStatus() != TableStatus.VACANT) {
            throw new IllegalStateException("Only vacant tables can have " + "their capacity changed");
        }

        if (visitRepository.existsOpenVisitByTableId(tableId)) {
            throw new IllegalStateException("Table still has an open customer visit");
        }

        table.setCapacity(capacity);

        tableRepository.update(table);
    }

    // Reserves an unused restaurant table with no customer visit in progress.
    public void reserveTable(int tableId) {

        requireTableAccess();

        RestaurantTable table = getTableById(tableId);

        if (table.getStatus() != TableStatus.VACANT) {
            throw new IllegalStateException("Only vacant tables can be reserved");
        }

        if (visitRepository.existsOpenVisitByTableId(tableId)) {
            throw new IllegalStateException("Table still has an open customer visit");
        }

        tableRepository.updateStatus(tableId, TableStatus.RESERVED);
    }

    // Sets an unused, reserved table back to vacant status.
    public void cancelReservation(int tableId) {

        requireTableAccess();

        RestaurantTable table = getTableById(tableId);

        if (table.getStatus() != TableStatus.RESERVED) {
            throw new IllegalStateException("Table is not reserved");
        }

        if (visitRepository.existsOpenVisitByTableId(tableId)) {
            throw new IllegalStateException("Table still has an open customer visit");
        }

        tableRepository.updateStatus(tableId, TableStatus.VACANT);
    }

    // Once a customer visit at a table has ended, resets the table back to vacant status.
    public void releaseTable(int tableId) {

        requireTableAccess();

        RestaurantTable table = getTableById(tableId);

        if (table.getStatus() != TableStatus.OCCUPIED) {
            throw new IllegalStateException("Only occupied tables can be released");
        }

        if (visitRepository.existsOpenVisitByTableId(tableId)) {
            throw new IllegalStateException("Close the customer visit before " + "releasing the table");
        }

        tableRepository.updateStatus(tableId, TableStatus.VACANT);
    }

    // VISIT MANAGEMENT

    // Places customers at a table, thus creating a visit.
    public TableVisit openVisit(int tableId) {

        requireTableAccess();

        return TransactionManager.inTransaction(() -> {
            RestaurantTable table = getTableById(tableId);

            if (table.getStatus() != TableStatus.VACANT && table.getStatus() != TableStatus.RESERVED) {

                throw new IllegalStateException("Table is already occupied");
            }

            if (visitRepository.existsOpenVisitByTableId(tableId)) {

                throw new IllegalStateException("Table already has an open customer visit");
            }

            table.setStatus(TableStatus.OCCUPIED);

            TableVisit visit = new TableVisit(table, LocalDateTime.now());

            /*
            The same database transaction stores both the new visit and the occupied table
            status. The visit insert is also rolled back if saving the occupied table status
            fails. Otherwise, the table could appear reserved or vacant, even if there is an
            open customer visit.
            */

            visitRepository.insert(visit);

            tableRepository.updateStatus(tableId, TableStatus.OCCUPIED);

            // The permanent visit ID will be assigned after
            // the transaction has been successfully committed.
            return visit;
        });
    }

    // If a customer visit contains no orders or if all its orders have been cancelled, it
    // closes the visit without issuing a bill. Until releaseTable() is called separately, the
    // table remains occupied.
    public void closeVisitWithoutBill(int visitId) {

        requireTableAccess();

        TransactionManager.inTransaction(() -> {
            TableVisit visit = getVisitById(visitId);

            List<Order> orders = orderRepository.findByVisitId(visitId);

            visit.closeWithoutBill(orders, LocalDateTime.now());

            visitRepository.update(visit);
        });
    }

    // Only waiters and managers can perform these operations.
    private void requireTableAccess() {

        authenticationService.requireRole(UserRole.WAITER, UserRole.MANAGER);
    }
}
