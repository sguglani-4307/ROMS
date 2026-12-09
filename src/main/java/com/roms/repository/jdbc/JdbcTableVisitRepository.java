package com.roms.repository.jdbc;

import com.roms.database.TransactionManager;
import com.roms.model.*;
import com.roms.repository.*;

import java.time.LocalDateTime;
import java.util.*;

/*
 * The purpose of this class is to store and reconstruct customer
 * visits along with the restaurant tables, discounts and final
 * bills associated with them.
 *
 * Each customer visit must be associated with a restaurant table,
 * whereas a discount and a final bill may not necessarily exist.
 *
 * Changes made to a customer visit and the insertion of its final
 * bill need to be performed within the same transaction in order
 * to prevent inconsistencies between the two records.
 *
 * Once a customer visit has been closed, we prevent further
 * modifications to its stored information.
 */

public class JdbcTableVisitRepository implements TableVisitRepository {

    private final RestaurantTableRepository tables = new JdbcRestaurantTableRepository();

    private final DiscountRepository discounts = new JdbcDiscountRepository();


    /*
     * Retrieve customer visits along with their associated bills.
     *
     * LEFT JOIN allows us to retrieve customer visits that do
     * not yet have a corresponding bill in the database.
     *
     * The visit ID retrieved from the bill table is given the
     * alias bill_id so that we can determine whether a bill exists
     * for the retrieved customer visit.
     */

    private static final String SELECT =
            "SELECT v.visit_id, v.table_id, v.opened_at, v.closed_at, " +
                    "v.discount_id, b.visit_id AS bill_id, b.subtotal, " +
                    "b.discount_amount, b.tax_amount, b.total " +
                    "FROM table_visit v LEFT JOIN bill b ON b.visit_id = v.visit_id";


    // -------- Find Customer Visits --------

    /*
     * Retrieve customer visits based on the conditions supplied
     * to the method.
     *
     * Reconstruct the restaurant tables and discounts first
     * so that each customer visit can be associated with its
     * corresponding model objects.
     *
     * The retrieval operations are performed within the same
     * transaction and therefore use the same database connection.
     */

    private List<TableVisit> find(String where, Object... args) {

        return TransactionManager.inTransaction(() -> {

            // Associate each restaurant table ID with its
            // corresponding RestaurantTable object.

            Map<Integer, RestaurantTable> tableMap = new HashMap<>();

            for (RestaurantTable table : tables.findAll()) {

                tableMap.put(table.getTableId(), table);
            }


            // Associate each discount ID with its corresponding
            // Discount object to avoid repeatedly retrieving
            // individual discounts from the database.

            Map<Integer, Discount> discountMap = new HashMap<>();

            for (Discount discount : discounts.findAll()) {

                discountMap.put(discount.getDiscountId(), discount);
            }


            // Retrieve the customer visits that satisfy the
            // supplied conditions and reconstruct their associated
            // bills where applicable.

            return JdbcSupport.query(

                    SELECT + where + " ORDER BY v.visit_id",

                    r -> {

                        /*
                         * If no bill exists for the customer visit,
                         * the bill_id column retrieved through the
                         * LEFT JOIN will contain NULL.
                         *
                         * Otherwise, reconstruct the bill using the
                         * originally stored monetary values instead
                         * of recalculating them.
                         */

                        Bill bill =
                                r.getObject("bill_id") == null ? null :
                                        new Bill(r.getBigDecimal("subtotal"),
                                                r.getBigDecimal("discount_amount"),
                                                r.getBigDecimal("tax_amount"),
                                                r.getBigDecimal("total")
                        );


                        /*
                         * Reconstruct the customer visit using the
                         * original attributes retrieved from the database.
                         *
                         * If no discount was applied, getInt() returns
                         * zero for the NULL discount_id and the map
                         * returns null since no discount has an ID of zero.
                         */

                        return TableVisit.restore(
                                r.getInt("visit_id"),
                                tableMap.get(r.getInt("table_id")),
                                r.getObject("opened_at", LocalDateTime.class),
                                r.getObject("closed_at", LocalDateTime.class),
                                discountMap.get(r.getInt("discount_id")),
                                bill
                        );
                    },

                    args
            );
        });
    }


    // -------- Find Customer Visit By ID --------

    // Retrieve the customer visit associated with the supplied ID.
    // Return an empty Optional if the visit does not exist.

    @Override
    public Optional<TableVisit> findById(int id) {

        return find(" WHERE v.visit_id = ?", id).stream().findFirst();
    }


    // -------- Find All Customer Visits --------

    // Retrieve all customer visits regardless of whether
    // they are ongoing or have been completed.

    @Override
    public List<TableVisit> findAll() {

        return find("");
    }


    // -------- Find All Open Customer Visits --------

    // A customer visit is considered open if a closing
    // date and time has not yet been assigned to it.

    @Override
    public List<TableVisit> findAllOpen() {

        return find(" WHERE v.closed_at IS NULL");
    }


    // -------- Find Open Customer Visit By Table ID --------

    /*
     * Retrieve the ongoing customer visit associated with
     * the supplied restaurant table.
     *
     * A restaurant table can only be associated with one
     * open customer visit at a time.
     */

    @Override
    public Optional<TableVisit> findOpenByTableId(int id) {

        return find(
                " WHERE v.table_id = ? AND v.closed_at IS NULL", id)
                .stream().findFirst();
    }


    // -------- Find Customer Visits By Table ID --------

    // Retrieve all ongoing and completed customer visits
    // associated with the supplied restaurant table.

    @Override
    public List<TableVisit> findByTableId(int id) {

        return find(" WHERE v.table_id = ?", id);
    }


    // -------- Exists By ID --------

    // Determine whether a customer visit with the supplied
    // ID exists within the database.

    @Override
    public boolean existsById(int id) {

        return JdbcSupport.exists(
                "SELECT 1 FROM table_visit WHERE visit_id = ?", id);
    }


    // -------- Exists Open Customer Visit By Table ID --------

    // Determine whether the supplied restaurant table
    // is already associated with an ongoing customer visit.

    @Override
    public boolean existsOpenVisitByTableId(int id) {

        return JdbcSupport.exists("SELECT 1 FROM table_visit " +
                        "WHERE table_id = ? AND closed_at IS NULL", id);
    }


    // -------- Get Discount ID --------

    /*
     * Determine the value to be stored in the discount_id
     * column of the corresponding customer visit record.
     *
     * Integer is used instead of int since a customer visit
     * may not have a discount associated with it, in which
     * case we need to store NULL in the database.
     */

    private Integer discountId(TableVisit visit) {

        // No discount has been applied to the customer visit.

        if (visit.getDiscount() == null) {

            return null;
        }


        // Ensure that the discount associated with the visit
        // has already been saved to the database.

        int id = visit.getDiscount().getDiscountId();

        JdbcSupport.requireSaved(id);

        return id;
    }


    // -------- Insert Customer Visit --------

    /*
     * Insert a newly created customer visit into the database.
     *
     * A new customer visit must be open and cannot already
     * have a final bill associated with it.
     */

    @Override
    public void insert(TableVisit visit) {

        JdbcSupport.requireNew(visit.getVisitId());


        if (!visit.isOpen() || visit.getBill() != null) {

            throw new RepositoryException("New visit must be open");
        }


        TransactionManager.inTransaction(() -> {

            // Ensure that the restaurant table associated with
            // the customer visit has already been saved.

            JdbcSupport.requireSaved(visit.getTable().getTableId());


            // Insert the customer visit and retrieve the
            // permanent ID generated by MySQL.

            int id = JdbcSupport.insert(

                    "INSERT INTO table_visit " +
                            "(table_id, opened_at, discount_id) VALUES (?, ?, ?)",

                    visit.getTable().getTableId(),
                    visit.getOpenedAt(),
                    discountId(visit)
            );


            // Replace the temporary ID only after the
            // successful completion of the transaction.

            TransactionManager.afterCommit(() -> visit.assignGeneratedId(id));
        });
    }


    // -------- Update Customer Visit --------

    /*
     * Save changes made to an existing customer visit.
     *
     * If the visit is being closed and contains a final bill,
     * the bill must also be inserted within the same transaction.
     *
     * Previously closed customer visits cannot be modified again.
     */

    @Override
    public void update(TableVisit visit) {

        JdbcSupport.requireSaved(visit.getVisitId());

        TransactionManager.inTransaction(() -> {

            int id = visit.getVisitId();

            /*
             * Retrieve the current state of the customer visit
             * from the database.
             *
             * We cannot rely solely on the state of the supplied
             * model object since changes may have been made to it
             * before being passed to the repository.
             *
             * FOR UPDATE prevents another transaction from
             * modifying the same visit while it is being updated.
             */

            boolean open = JdbcSupport.one(

                    "SELECT closed_at IS NULL FROM table_visit " +
                            "WHERE visit_id = ? AND table_id = ? FOR UPDATE",

                    r -> r.getBoolean(1), id,
                    visit.getTable().getTableId()

            ).orElseThrow(() -> new RepositoryException("Visit not found"));


            // Prevent further modifications to a customer visit
            // that has already been closed in the database.

            if (!open) {

                throw new RepositoryException("Visit already closed");
            }


            // Update the closing date and time and the discount
            // currently associated with the customer visit.

            JdbcSupport.update("UPDATE table_visit SET closed_at = ?, discount_id = ? " +
                    "WHERE visit_id = ?", visit.getClosedAt(), discountId(visit), id);


            // Determine whether a final bill needs to be
            // inserted for the customer visit.

            Bill bill = visit.getBill();


            if (bill != null) {

                // Prevent storing a final bill for a customer
                // visit that has not yet been closed.

                if (visit.isOpen()) {

                    throw new RepositoryException("Cannot store a final bill for an open visit");
                }


                // Store the final bill using its calculated
                // monetary values.
                //
                // The visit ID also serves as the primary key
                // of the bill record, ensuring that a visit
                // can only have one final bill.

                JdbcSupport.update("INSERT INTO bill " +
                                "(visit_id, subtotal, discount_amount, tax_amount, total) " +
                                "VALUES (?, ?, ?, ?, ?)",
                        id, bill.subtotal(), bill.discountAmount(), bill.taxAmount(), bill.total()
                );
            }
        });
    }
}