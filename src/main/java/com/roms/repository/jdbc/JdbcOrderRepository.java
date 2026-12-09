package com.roms.repository.jdbc;

import com.roms.database.TransactionManager;
import com.roms.enums.*;
import com.roms.model.*;
import com.roms.repository.*;

import java.time.*;
import java.util.*;

/*
 * The purpose of this class is to store and reconstruct customer
 * orders along with their order items, combo selections and
 * selected customisation options.
 *
 * Similar to the menu item repository, we treat an order and
 * its entire configuration as a single unit when storing changes.
 *
 * The prices associated with an order need to be retained
 * regardless of any subsequent changes made to the prices of
 * menu items, combo choices or customisation options.
 *
 * We also need to distinguish between draft orders, whose food
 * configuration can still be modified, and previously submitted
 * orders whose food configuration needs to be retained.
 *
 * Changes made to an order and its associated records are
 * performed within the same transaction to prevent an incomplete
 * order from being stored in the database.
 */

public class JdbcOrderRepository implements OrderRepository {

    private final MenuItemRepository menu = new JdbcMenuItemRepository();

    private final TableVisitRepository visits = new JdbcTableVisitRepository();

    private final CustomisationOptionRepository options = new JdbcCustomisationOptionRepository();


    /*
     * Retrieve the basic attributes of customer orders.
     *
     * Join the customer_order and table_visit tables so that
     * orders can also be retrieved based on the restaurant
     * tables associated with their customer visits.
     */

    private static final String SELECT =
            "SELECT o.order_id, o.visit_id, o.daily_order_number, " +
                    "o.order_date, o.status, o.payment_status, o.created_at, " +
                    "o.submitted_at, o.closed_at FROM customer_order o " +
                    "JOIN table_visit v ON v.visit_id = o.visit_id";


    // -------- Find Customer Orders --------

    /*
     * Retrieve and reconstruct customer orders based on the
     * conditions supplied to the method.
     *
     * The menu items, combo groups, customer visits and
     * customisation options referenced by the orders are
     * reconstructed first to avoid repeatedly retrieving
     * individual records from the database.
     */

    private List<Order> find(String where, Object... args) {

        return TransactionManager.inTransaction(() -> {

            // Associate each menu item ID with its corresponding
            // MenuItem object.
            //
            // Also associate each combo group ID with its
            // corresponding ComboGroup object since order combo
            // selections reference these groups.

            Map<Integer, MenuItem> menuMap = new HashMap<>();

            Map<Integer, ComboGroup> groups = new HashMap<>();


            for (MenuItem item : menu.findAll()) {

                menuMap.put(item.getMenuItemId(), item);


                for (ComboGroup group : item.getComboGroups()) {

                    groups.put(group.getGroupId(), group);
                }
            }


            // Associate each customer visit ID with its
            // corresponding TableVisit object.

            Map<Integer, TableVisit> visitMap = new HashMap<>();

            for (TableVisit visit : visits.findAll()) {

                visitMap.put(visit.getVisitId(), visit);
            }


            // Associate each customisation option ID with its
            // corresponding CustomisationOption object.

            Map<Integer, CustomisationOption> optionMap = new HashMap<>();

            for (CustomisationOption option : options.findAll()) {

                optionMap.put(option.getOptionId(), option);
            }


            /*
             * A record allows us to temporarily store the attributes
             * retrieved from the database without creating a separate
             * class containing constructors and accessor methods.
             *
             * We retrieve the basic attributes of the orders first
             * before retrieving their associated order items.
             *
             * This prevents us from having to execute additional
             * queries while processing the ResultSet containing
             * the basic order attributes.
             */

            record Header(
                    int id,
                    int visitId,
                    Integer number,
                    LocalDate date,
                    OrderStatus status,
                    PaymentStatus payment,
                    LocalDateTime created,
                    LocalDateTime submitted,
                    LocalDateTime closed
            ) {}


            // Retrieve the basic attributes of the customer orders
            // that satisfy the supplied conditions.

            List<Header> headers = JdbcSupport.query(

                    SELECT + where + " ORDER BY o.order_id",

                    r -> new Header(
                            r.getInt("order_id"),
                            r.getInt("visit_id"),
                            r.getObject("daily_order_number", Integer.class),
                            r.getObject("order_date", LocalDate.class),
                            OrderStatus.valueOf(r.getString("status")),
                            PaymentStatus.valueOf(r.getString("payment_status")),
                            r.getObject("created_at", LocalDateTime.class),
                            r.getObject("submitted_at", LocalDateTime.class),
                            r.getObject("closed_at", LocalDateTime.class)
                    ), args);


            // Stores the completely reconstructed customer orders.

            List<Order> result = new ArrayList<>();


            // Retrieve the items associated with each order and
            // reconstruct the order using its originally stored
            // attributes and configuration.

            for (Header h : headers) {

                result.add(Order.restore(
                        h.id(),
                        visitMap.get(h.visitId()),
                        h.created(),
                        h.number(),
                        h.date(),
                        h.status(),
                        h.payment(),
                        h.submitted(),
                        h.closed(),
                        loadItems(h.id(), menuMap, groups, optionMap))
                );
            }


            return result;
        });
    }


    // -------- Load Order Items --------

    /*
     * Reconstruct all the order items belonging to the
     * supplied customer order.
     *
     * Each order item also needs to be associated with its
     * selected customisation options and combo selections.
     *
     * We need to retrieve the prices originally stored for
     * these records instead of using the current prices
     * associated with their corresponding menu objects.
     */

    private List<OrderItem> loadItems(
            int orderId,
            Map<Integer, MenuItem> menuMap,
            Map<Integer, ComboGroup> groups,
            Map<Integer, CustomisationOption> optionMap) {


        // Temporarily stores the basic attributes of an order item.

        record ItemRow(
                int id,
                int menuId,
                int quantity,
                java.math.BigDecimal price
        ) {}


        // Retrieve all the order items associated with the
        // supplied order ID, including their original unit prices.

        List<ItemRow> rows = JdbcSupport.query(

                "SELECT order_item_id, menu_item_id, quantity, unit_price " +
                        "FROM order_item WHERE order_id = ? ORDER BY order_item_id",

                r -> new ItemRow(
                        r.getInt(1),
                        r.getInt(2),
                        r.getInt(3),
                        r.getBigDecimal(4)
                ), orderId
        );


        // Stores the completely reconstructed order items.

        List<OrderItem> items = new ArrayList<>();


        for (ItemRow row : rows) {

            // Retrieve the customisation options directly
            // associated with the order item.
            //
            // false indicates that we need to retrieve records
            // from the order_item_customisation table.

            List<OrderItemCustomisation> customisations =
                    loadCustomisations(false, row.id(), optionMap);


            // Temporarily stores the attributes of a combo selection.

            record SelectionRow(
                    int id,
                    int groupId,
                    int menuId,
                    java.math.BigDecimal price
            ) {}


            // Retrieve the combo selections belonging to the
            // current order item, including the additional prices
            // originally charged for those selections.

            List<SelectionRow> selections = JdbcSupport.query(

                    "SELECT selection_id, group_id, menu_item_id, additional_price " +
                            "FROM order_combo_selection WHERE order_item_id = ? " +
                            "ORDER BY selection_id",

                    r -> new SelectionRow(
                            r.getInt(1),
                            r.getInt(2),
                            r.getInt(3),
                            r.getBigDecimal(4)
                    ), row.id()
            );


            // Stores the completely reconstructed combo selections.

            List<OrderComboSelection> restored = new ArrayList<>();


            for (SelectionRow s : selections) {

                // Reconstruct the combo selection using its original
                // additional price and selected customisation options.
                //
                // true indicates that the customisations need to be
                // retrieved from the order_combo_customisation table.

                restored.add(
                        OrderComboSelection.restore(
                                s.id(),
                                groups.get(s.groupId()),
                                menuMap.get(s.menuId()),
                                s.price(),
                                loadCustomisations(true, s.id(), optionMap)
                        )
                );
            }


            // Reconstruct the order item using its original unit
            // price, quantity, customisations and combo selections.

            items.add(OrderItem.restore(
                    row.id(),
                    menuMap.get(row.menuId()),
                    row.quantity(),
                    row.price(),
                    customisations,
                    restored)
            );
        }


        return items;
    }


    // -------- Load Selected Customisations --------

    /*
     * Retrieve the customisation options associated with either
     * an order item or an order combo selection.
     *
     * Both types of selected customisations contain a reference
     * to a customisation option and the price originally charged.
     *
     * Instead of implementing two separate methods, we use the
     * combo parameter to determine which table needs to be queried.
     */

    private List<OrderItemCustomisation> loadCustomisations(
            boolean combo,
            int id,
            Map<Integer, CustomisationOption> optionMap) {


        // Determine the SQL statement to be executed based on
        // whether the customisations belong to an order item
        // or a combo selection.

        String sql = combo ? "SELECT option_id, charged_price FROM order_combo_customisation " +
                "WHERE selection_id = ?"

                : "SELECT option_id, charged_price FROM order_item_customisation " +
                "WHERE order_item_id = ?";


        // Reconstruct the selected customisations using their
        // originally charged prices instead of the current
        // additional prices of their customisation options.

        return JdbcSupport.query(sql,
                r -> new OrderItemCustomisation(
                        optionMap.get(r.getInt("option_id")),
                        r.getBigDecimal("charged_price")), id
        );
    }


    // -------- Find Customer Order By ID --------

    // Retrieve the customer order associated with the supplied ID.
    // Return an empty Optional if the order does not exist.

    @Override
    public Optional<Order> findById(int id) {

        return find(" WHERE o.order_id = ?", id).stream().findFirst();
    }


    // -------- Find All Customer Orders --------

    // Retrieve all customer orders regardless of their status.

    @Override
    public List<Order> findAll() {

        return find("");
    }


    // -------- Find All Open Customer Orders --------

    // Retrieve orders that have not been closed or cancelled.

    @Override
    public List<Order> findAllOpen() {

        return find(" WHERE o.closed_at IS NULL AND o.status <> 'CANCELLED'");
    }


    // -------- Find Customer Orders By Status --------

    // Retrieve all customer orders that have the supplied status.

    @Override
    public List<Order> findByStatus(OrderStatus status) {

        return find(" WHERE o.status = ?", status.name());
    }


    // -------- Find Customer Orders By Table ID --------

    /*
     * Retrieve all customer orders associated with the supplied
     * restaurant table through its customer visits.
     *
     * This includes orders belonging to previous customer visits
     * as well as the current visit.
     */

    @Override
    public List<Order> findByTableId(int id) {

        return find(" WHERE v.table_id = ?", id);
    }


    // -------- Find Customer Orders By Visit ID --------

    // Retrieve all customer orders belonging to a particular
    // customer visit regardless of their status.

    @Override
    public List<Order> findByVisitId(int id) {

        return find(" WHERE o.visit_id = ?", id);
    }


    // -------- Find Customer Orders By Order Date --------

    // Retrieve all customer orders that have the supplied order date.

    @Override
    public List<Order> findByOrderDate(LocalDate date) {

        return find(" WHERE o.order_date = ?", date);
    }


    // -------- Exists By ID --------

    // Determine whether a customer order with the supplied
    // ID exists within the database.

    @Override
    public boolean existsById(int id) {

        return JdbcSupport.exists("SELECT 1 FROM customer_order WHERE order_id = ?", id);
    }


    // -------- Exists Draft Order By Visit ID --------

    /*
     * Determine whether the supplied customer visit is already
     * associated with a draft order.
     *
     * A customer visit can only have one draft order at a time.
     */

    @Override
    public boolean existsDraftOrderByVisitId(int id) {

        return JdbcSupport.exists(
                "SELECT 1 FROM customer_order " +
                        "WHERE visit_id = ? AND status = 'DRAFT'", id);
    }


    // -------- Get Next Daily Order Number --------

    /*
     * Determine the next daily order number to be assigned
     * to an order being submitted on the supplied date.
     *
     * The daily order number is different from the permanent
     * ID generated by MySQL and is used by the restaurant staff
     * to identify orders placed on a particular date.
     *
     * MAX retrieves the highest daily order number assigned
     * on the supplied date.
     *
     * COALESCE returns zero if no daily order numbers have
     * been assigned, allowing the first order of the day
     * to receive a daily order number of one.
     */

    @Override
    public int getNextDailyOrderNumber(LocalDate date) {

        Objects.requireNonNull(date, "Order date");


        /*
         * Multiple transactions may attempt to retrieve the same
         * daily order number when submitting orders concurrently.
         *
         * The unique constraint on the order date and daily order
         * number prevents duplicate numbers from being stored.
         *
         * The service layer needs to retry the entire submission
         * if a conflict occurs.
         */

        return JdbcSupport.one("SELECT COALESCE(MAX(daily_order_number), 0) + 1 " +
                        "FROM customer_order WHERE order_date = ?",
                r -> r.getInt(1), date).orElseThrow();
    }


    // -------- Insert Customer Order --------

    /*
     * Insert a newly created customer order along with its
     * associated order items.
     *
     * A newly created order must be an unpaid draft associated
     * with an ongoing customer visit.
     */

    @Override
    public void insert(Order order) {

        JdbcSupport.requireNew(order.getOrderId());


        // Prevent inserting a newly created order that is
        // not an unpaid draft.

        if (order.getStatus() != OrderStatus.DRAFT ||
                order.getPaymentStatus() != PaymentStatus.UNPAID) {

            throw new RepositoryException("New order must be an unpaid draft");
        }


        TransactionManager.inTransaction(() -> {

            int visitId = order.getVisit().getVisitId();

            JdbcSupport.requireSaved(visitId);


            /*
             * Retrieve the current state of the customer visit
             * from the database.
             *
             * Lock the visit record to prevent another transaction
             * from closing the visit while an order is being
             * created for it.
             */

            boolean open = JdbcSupport.one(

                    "SELECT closed_at IS NULL FROM table_visit " +
                            "WHERE visit_id = ? FOR UPDATE",

                    r -> r.getBoolean(1),

                    visitId

            ).orElseThrow(
                    () -> new RepositoryException("Visit not found")
            );


            // Prevent creating an order for a closed customer visit.

            if (!open) {

                throw new RepositoryException("Visit is closed");
            }


            // Insert the basic attributes of the order and
            // retrieve the permanent ID generated by MySQL.

            int id = JdbcSupport.insert(

                    "INSERT INTO customer_order " +
                            "(visit_id, status, payment_status, created_at) " +
                            "VALUES (?, ?, ?, ?)",

                    visitId,
                    order.getStatus().name(),
                    order.getPaymentStatus().name(),
                    order.getCreatedAt()
            );


            // Save the order items and their configurations
            // using the generated order ID.

            saveItems(order, id);


            // Replace the temporary ID only after the
            // successful completion of the transaction.

            TransactionManager.afterCommit(() -> order.assignGeneratedId(id));
        });
    }


    // -------- Update Customer Order --------

    /*
     * Save changes made to an existing customer order.
     *
     * The food configuration of an order can only be modified
     * if the order is currently stored as a draft.
     *
     * Once an order has been submitted, changes to its status
     * or payment status should not result in its existing food
     * configuration being rewritten.
     */

    @Override
    public void update(Order order) {

        JdbcSupport.requireSaved(order.getOrderId());

        TransactionManager.inTransaction(() -> {

            int id = order.getOrderId();


            // Temporarily stores the current status of the order
            // and whether or not it has already been closed.

            record State(
                    OrderStatus status,
                    boolean closed
            ) {}


            /*
             * Retrieve the current state of the order from the
             * database instead of relying on the state of the
             * supplied model object.
             *
             * FOR UPDATE prevents another transaction from
             * modifying the same order while its changes
             * are being saved.
             */

            State state = JdbcSupport.one(

                    "SELECT status, closed_at IS NOT NULL FROM customer_order " +
                            "WHERE order_id = ? AND visit_id = ? FOR UPDATE",

                    r -> new State(
                            OrderStatus.valueOf(r.getString(1)),
                            r.getBoolean(2)
                    ),

                    id,
                    order.getVisit().getVisitId()

            ).orElseThrow(
                    () -> new RepositoryException("Order not found")
            );


            // Prevent modifying an order that has already
            // been closed in the database.

            if (state.closed()) {

                throw new RepositoryException("Order already closed");
            }


            /*
             * Save the food configuration only if the order was
             * stored as a draft before the current modification.
             *
             * This also allows us to save the final food
             * configuration when a draft order is submitted.
             */

            if (state.status() == OrderStatus.DRAFT) {

                saveItems(order, id);
            }


            // Update the attributes associated with the order's
            // submission, preparation, payment and closure.

            JdbcSupport.update(

                    "UPDATE customer_order SET daily_order_number = ?, " +
                            "order_date = ?, status = ?, payment_status = ?, " +
                            "submitted_at = ?, closed_at = ? WHERE order_id = ?",

                    order.getDailyOrderNumber(),
                    order.getOrderDate(),
                    order.getStatus().name(),
                    order.getPaymentStatus().name(),
                    order.getSubmittedAt(),
                    order.getClosedAt(),
                    id
            );
        });
    }


    // -------- Save Order Items --------

    /*
     * Compare the order items currently belonging to the
     * supplied order with those stored in the database.
     *
     * Remove items that are no longer part of the order,
     * insert newly created items and update the quantities
     * of existing items.
     *
     * Existing order items need to retain their permanent IDs
     * and originally charged unit prices.
     */

    private void saveItems(Order order, int orderId) {

        // Associate the IDs of existing order items with
        // the IDs of their corresponding menu items.

        Map<Integer, Integer> old = new HashMap<>();

        JdbcSupport.query(

                "SELECT order_item_id, menu_item_id FROM order_item " +
                        "WHERE order_id = ?",

                r -> {

                    old.put(r.getInt(1), r.getInt(2));

                    return true;
                },

                orderId
        );


        // Keep track of the existing order items that are
        // still present within the supplied order.

        Set<Integer> kept = new HashSet<>();


        for (OrderItem item : order.getItems()) {

            // Ensure that the menu item associated with the
            // order item has already been saved to the database.

            JdbcSupport.requireSaved(item.getMenuItem().getMenuItemId());

            int id = item.getOrderItemID();


            // Ensure that an existing order item belongs to
            // the supplied order, references its original menu
            // item and has not been included multiple times.

            if (id > 0 &&
                    (!Objects.equals(old.get(id), item.getMenuItem().getMenuItemId())
                            || !kept.add(id))) {

                throw new RepositoryException("Invalid existing order item");
            }
        }


        /*
         * Remove order items that are no longer part of the order.
         *
         * The foreign key constraints configured with ON DELETE
         * CASCADE automatically remove the customisations and
         * combo selections belonging to the deleted order items.
         */

        for (int id : old.keySet()) {

            if (!kept.contains(id)) {

                JdbcSupport.update(
                        "DELETE FROM order_item " +
                                "WHERE order_item_id = ? AND order_id = ?",
                        id,
                        orderId
                );
            }
        }


        // Insert newly created order items and update those
        // that already exist in the database.

        for (OrderItem item : order.getItems()) {

            int id = item.getOrderItemID();


            // A negative ID represents an order item that has
            // not yet been saved to the database.

            if (id < 0) {

                int generated = JdbcSupport.insert(

                        "INSERT INTO order_item " +
                                "(order_id, menu_item_id, quantity, unit_price) " +
                                "VALUES (?, ?, ?, ?)",

                        orderId,
                        item.getMenuItem().getMenuItemId(),
                        item.getQuantity(),
                        item.getUnitPrice()
                );


                // Replace the temporary ID only after the
                // successful completion of the transaction.

                TransactionManager.afterCommit(
                        () -> item.assignGeneratedId(generated)
                );


                // Use the generated ID when saving the records
                // belonging to the order item since the model
                // object still retains its temporary ID.

                id = generated;

            } else {

                // Update the quantity of an existing order item
                // without modifying its originally charged unit price
                // or its associated menu item.

                JdbcSupport.update(

                        "UPDATE order_item SET quantity = ? " +
                                "WHERE order_item_id = ? AND order_id = ?",

                        item.getQuantity(),
                        id,
                        orderId
                );
            }


            // Save the customisations directly associated with
            // the order item.

            saveCustomisations(false, id, item.getSelectedCustomisations());


            // Save the combo selections associated with the order item.

            saveSelections(item, id);
        }
    }


    // -------- Save Order Combo Selections --------

    /*
     * Compare the combo selections currently associated with
     * the supplied order item with those stored in the database.
     *
     * Remove selections that are no longer part of the order item
     * and insert newly created selections while preserving the
     * IDs and additional prices of existing selections.
     */

    private void saveSelections(OrderItem item, int itemId) {

        /*
         * Temporarily stores the combo group and menu item IDs
         * associated with an existing combo selection.
         *
         * Using a record allows us to compare both attributes
         * through Objects.equals() when validating an existing
         * combo selection.
         */

        record Choice(
                int groupId,
                int menuId
        ) {}


        // Associate each existing selection ID with its
        // corresponding combo group and menu item IDs.

        Map<Integer, Choice> old = new HashMap<>();


        JdbcSupport.query(

                "SELECT selection_id, group_id, menu_item_id " +
                        "FROM order_combo_selection WHERE order_item_id = ?",

                r -> {

                    old.put(
                            r.getInt(1),
                            new Choice(
                                    r.getInt(2),
                                    r.getInt(3)
                            )
                    );

                    return true;
                },

                itemId
        );


        // Keep track of the existing combo selections that
        // are still associated with the supplied order item.

        Set<Integer> kept = new HashSet<>();


        for (OrderComboSelection selection : item.getComboSelections()) {

            int groupId = selection.getGroup().getGroupId();

            int menuId = selection.getMenuItem().getMenuItemId();


            // Ensure that the combo group and menu item
            // associated with the selection have already
            // been saved to the database.

            JdbcSupport.requireSaved(groupId);

            JdbcSupport.requireSaved(menuId);


            int id = selection.getSelectionId();


            /*
             * Ensure that an existing selection belongs to the
             * supplied order item, references its original combo
             * group and menu item and has not been included
             * multiple times.
             */

            if (id > 0 &&
                    (!Objects.equals(old.get(id), new Choice(groupId, menuId))
                            || !kept.add(id))) {

                throw new RepositoryException("Invalid existing combo selection");
            }
        }


        /*
         * Remove selections that are no longer part of the order
         * item before inserting their replacements.
         *
         * This prevents conflicts with the unique constraint
         * that allows an order item to have only one selection
         * from a particular combo group.
         */

        for (int id : old.keySet()) {

            if (!kept.contains(id)) {

                JdbcSupport.update(
                        "DELETE FROM order_combo_selection " +
                                "WHERE selection_id = ? AND order_item_id = ?",
                        id,
                        itemId
                );
            }
        }


        // Insert newly created combo selections and retain
        // the selections that already exist in the database.

        for (OrderComboSelection selection : item.getComboSelections()) {

            int id = selection.getSelectionId();


            if (id < 0) {

                // Insert the newly created combo selection using
                // the additional price charged for the selection.

                int generated = JdbcSupport.insert(

                        "INSERT INTO order_combo_selection " +
                                "(order_item_id, group_id, menu_item_id, additional_price) " +
                                "VALUES (?, ?, ?, ?)",

                        itemId,
                        selection.getGroup().getGroupId(),
                        selection.getMenuItem().getMenuItemId(),
                        selection.getAdditionalPrice()
                );


                // Replace the temporary ID only after the
                // successful completion of the transaction.

                TransactionManager.afterCommit(
                        () -> selection.assignGeneratedId(generated)
                );


                // Use the generated ID to save the customisations
                // belonging to the newly created combo selection.

                id = generated;
            }


            /*
             * Existing combo selections do not need to have
             * their basic attributes updated since their combo
             * group, menu item and additional price are immutable.
             *
             * However, changes may have been made to the
             * customisation options associated with them.
             */

            saveCustomisations(true, id, selection.getSelectedCustomisations());
        }
    }


    // -------- Save Selected Customisations --------

    /*
     * Save the selected customisation options belonging to
     * an order item or an order combo selection.
     *
     * Both association tables contain a reference to a
     * customisation option and the originally charged price.
     *
     * The combo parameter determines which table is to be
     * modified and which foreign key identifies the parent record.
     *
     * Since these association records do not have independent
     * generated IDs, they can be deleted and recreated based
     * on the customisations currently belonging to the object.
     */

    private void saveCustomisations(
            boolean combo,
            int id,
            List<OrderItemCustomisation> customisations) {


        // Determine which table needs to be modified.
        //
        // The table and column names are predetermined within
        // the implementation and are not supplied by the user.

        String table = combo ? "order_combo_customisation" : "order_item_customisation";


        String column = combo ? "selection_id" : "order_item_id";


        // Remove the existing associations between the parent
        // record and its selected customisation options.

        JdbcSupport.update("DELETE FROM " + table + " WHERE " + column + " = ?", id);


        // Recreate the associations using the customisations
        // currently belonging to the order item or combo selection.

        for (OrderItemCustomisation c : customisations) {

            // Ensure that the corresponding customisation option
            // has already been saved to the database.

            JdbcSupport.requireSaved(c.getOption().getOptionId());


            // Store the originally charged price instead of the
            // current additional price of the customisation option.

            JdbcSupport.update(
                    "INSERT INTO " + table +
                            " (" + column + ", option_id, charged_price) " +
                            "VALUES (?, ?, ?)",
                    id, c.getOption().getOptionId(), c.getChargedPrice()
            );
        }
    }
}