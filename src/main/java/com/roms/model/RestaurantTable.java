package com.roms.model;

/*
 * Represents a restaurant table.
 * Includes table number, Occupancy status, and seating capacity
 */

import com.roms.enums.TableStatus;

public class RestaurantTable {
    private final int tableId;
    private final int tableNumber;
    private int capacity;
    private TableStatus status;

    public RestaurantTable(int tableId, int tableNumber, int capacity, TableStatus status) {

        if(tableNumber <= 0 || capacity <= 0){
            throw new IllegalArgumentException("Table number and capacity must be positive");
        }
        if(status == null){
            throw new IllegalArgumentException("Table status cannot be null");
        }
        this.tableId = tableId;
        this.tableNumber = tableNumber;
        this.capacity = capacity;
        this.status = status;
    }

    public int getTableId() {
        return tableId;
    }

    public int getTableNumber() {
        return tableNumber;
    }

    public int getCapacity() {
        return capacity;
    }

    public void setCapacity(int capacity) {
        if(capacity <= 0){
            throw new IllegalArgumentException("Capacity must be greater than zero");
        }
        this.capacity = capacity;
    }

    public TableStatus getStatus() {
        return status;
    }

    public void setStatus(TableStatus status) {
        if(status == null){
            throw new IllegalArgumentException("Table status cannot be null");
        }
        this.status = status;
    }
}
