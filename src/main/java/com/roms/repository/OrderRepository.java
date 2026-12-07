package com.roms.repository;

import com.roms.model.Order;
import com.roms.enums.OrderStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface OrderRepository {

    // Retrieve an order using its unique ID.
    Optional<Order> findById(int orderId);

    // Retrieve all orders, including completed and cancelled orders.
    List<Order> findAll();

    // Retrieve orders that have not been closed or cancelled.
    List<Order> findAllOpen();

    // Retrieve orders with the specified status.
    List<Order> findByStatus(OrderStatus status);

    // Retrieve all orders associated with a particular table.
    List<Order> findByTableId(int tableId);

    // Retrieve all orders placed during a customer visit.
    List<Order> findByVisitId(int visitId);

    // Retrieve orders submitted on the given date.
    List<Order> findByOrderDate(LocalDate orderDate);

    // Check whether an order with the given ID exists.
    boolean existsById(int orderId);

    // Prevent multiple unfinished draft orders
    // from being created for the same customer visit.
    boolean existsDraftOrderByVisitId(int visitId);

    // Save a newly created order.
    void insert(Order order);

    // Save changes to an existing order and its contents.
    void update(Order order);

    // Obtain the next available daily order number for the specified date.
    int getNextDailyOrderNumber(LocalDate orderDate);

}