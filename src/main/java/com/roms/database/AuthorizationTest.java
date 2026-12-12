package com.roms.database;

import com.roms.application.ApplicationContext;
import com.roms.enums.*;
import com.roms.model.*;
import com.roms.repository.jdbc.JdbcUserRepository;
import com.roms.security.PasswordHasher;
import com.roms.service.*;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.util.Arrays;
import java.util.UUID;

public class AuthorizationTest {

    public static void main(String[] args) {

        ApplicationContext context = new ApplicationContext();
        AuthenticationService auth = context.getAuthenticationService();
        MenuService menu = context.getMenuService();
        TableService tables = context.getTableService();
        OrderService orders = context.getOrderService();
        BillingService billing = context.getBillingService();
        DiscountService discounts = context.getDiscountService();

        String prefix = "ROLE_TEST_" + UUID.randomUUID().toString().substring(0, 8);
        String managerName = prefix + "_manager";
        String waiterName = prefix + "_waiter";
        String kitchenName = prefix + "_kitchen";
        char[] password = "TemporaryTestPassword123!".toCharArray();

        MenuCategory category = new MenuCategory(prefix + "_category", true);
        MenuItem item = new MenuItem(prefix + "_item", "Test item", new BigDecimal("10.00"), category, true, false);
        RestaurantTable table = new RestaurantTable(900000, 4, TableStatus.VACANT);

        try {
            // Unauthenticated Access
            denied(menu::getAllMenuItems, "Guest cannot view menu");
            denied(tables::getAllTables, "Guest cannot view tables");
            denied(orders::getAllOrders, "Guest cannot view orders");
            denied(() -> billing.previewBill(1), "Guest cannot preview bills");
            denied(discounts::getActiveDiscounts, "Guest cannot view discounts");

            // Manager
            User manager = new User(
                    managerName, PasswordHasher.hashPassword(password), "Test Manager", UserRole.MANAGER, true);
            new JdbcUserRepository().insert(manager);
            auth.login(managerName, password);

            var waiter = auth.createUser(waiterName, password, "Test Waiter", UserRole.WAITER);
            auth.createUser(kitchenName, password, "Test Kitchen", UserRole.KITCHEN_STAFF);
            menu.addCategory(category);
            menu.addMenuItem(item);
            int tableNumber = 900000;
            var existingTables = tables.getAllTables();
            while (containsTableNumber(existingTables, tableNumber)) {
                tableNumber++;
            }
            table = new RestaurantTable(tableNumber, 4, TableStatus.VACANT);
            tables.addTable(table);
            final int tableId = table.getTableId();
            final int itemId = item.getMenuItemId();
            check(tableId > 0 && itemId > 0, "Manager can configure menu and tables");
            auth.logout();

            // Waiter
            auth.login(waiterName, password);
            check(!menu.getAllMenuItems().isEmpty(), "Waiter can view menu");
            denied(() -> menu.setItemAvailability(itemId, false), "Waiter cannot modify menu");
            denied(() -> tables.updateTableCapacity(tableId, 5), "Waiter cannot configure tables");
            denied(auth::getAllUsers, "Waiter cannot manage employees");
            denied(discounts::getAllDiscounts, "Waiter cannot manage discounts");
            discounts.getActiveDiscounts();
            check(true, "Waiter can view active discounts");
            int visitId = tables.openVisit(tableId).getVisitId();
            int orderId = orders.createOrder(tableId).getOrderId();
            orders.addOrderItem(orderId, itemId, 1);
            check(
                    orders.getOrderById(orderId).getStatus() == OrderStatus.DRAFT,
                    "Waiter can open visit and create draft order");
            auth.logout();

            // Kitchen: Unsubmitted Orders
            auth.login(kitchenName, password);
            denied(() -> orders.getOrderById(orderId), "Kitchen cannot retrieve draft directly");
            check(
                    orders.getAllOrders().stream().noneMatch(o -> o.getOrderId() == orderId),
                    "Draft excluded from kitchen order list");
            check(
                    orders.getOpenOrders().stream().noneMatch(o -> o.getOrderId() == orderId),
                    "Draft excluded from kitchen open orders");
            check(orders.getOrdersByStatus(OrderStatus.DRAFT).isEmpty(), "Kitchen cannot list draft orders");
            denied(() -> menu.setItemAvailability(itemId, false), "Kitchen cannot modify menu");
            denied(tables::getAllTables, "Kitchen cannot access table management");
            denied(() -> orders.createOrder(tableId), "Kitchen cannot create orders");
            denied(() -> orders.submitOrder(orderId), "Kitchen cannot submit orders");
            denied(() -> billing.previewBill(visitId), "Kitchen cannot preview bills");
            denied(() -> billing.finaliseBill(visitId), "Kitchen cannot finalise bills");
            denied(auth::getAllUsers, "Kitchen cannot manage employees");
            auth.logout();

            // Waiter: Submission
            auth.login(waiterName, password);
            orders.submitOrder(orderId);
            denied(() -> orders.updateOrderStatus(orderId, OrderStatus.PREPARING), "Waiter cannot begin preparation");
            auth.logout();

            // Kitchen: Preparation
            auth.login(kitchenName, password);
            check(
                    orders.getOrdersByStatus(OrderStatus.PENDING).stream().anyMatch(o -> o.getOrderId() == orderId),
                    "Kitchen can view submitted order");
            denied(() -> orders.addOrderItem(orderId, itemId, 1), "Kitchen cannot modify food items");
            orders.updateOrderStatus(orderId, OrderStatus.PREPARING);
            orders.updateOrderStatus(orderId, OrderStatus.READY);
            check(
                    orders.getOrderById(orderId).getStatus() == OrderStatus.READY,
                    "Kitchen can prepare and complete orders");
            denied(() -> orders.updateOrderStatus(orderId, OrderStatus.SERVED), "Kitchen cannot mark order served");
            auth.logout();

            // Waiter: Serving and Payment
            auth.login(waiterName, password);
            orders.updateOrderStatus(orderId, OrderStatus.SERVED);
            billing.previewBill(visitId);
            billing.finaliseBill(visitId);
            tables.releaseTable(tableId);
            check(
                    orders.getOrderById(orderId).getPaymentStatus() == PaymentStatus.PAID,
                    "Waiter can serve orders and finalise payment");
            check(tables.getTableById(tableId).getStatus() == TableStatus.VACANT, "Waiter can release table");
            auth.logout();
            denied(orders::getAllOrders, "Logout revokes service access");

            // Account Deactivation
            auth.login(waiterName, password);
            ApplicationContext adminContext = new ApplicationContext();
            AuthenticationService admin = adminContext.getAuthenticationService();
            admin.login(managerName, password);
            admin.setUserActive(waiter.userId(), false);
            admin.logout();
            denied(tables::getAllTables, "Deactivation revokes existing session access");
            check(auth.getCurrentUser().isEmpty(), "Deactivated session removed");
            System.out.println("\nALL AUTHORIZATION TESTS PASSED");

        } finally {
            auth.logout();
            Arrays.fill(password, '\0');
            cleanup(
                    table.getTableId(),
                    item.getMenuItemId(),
                    category.getCategoryId(),
                    managerName,
                    waiterName,
                    kitchenName);
        }
    }

    private static boolean containsTableNumber(java.util.List<RestaurantTable> tables, int number) {
        return tables.stream().anyMatch(t -> t.getTableNumber() == number);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("FAIL: " + message);
        }
        System.out.println("PASS: " + message);
    }

    // Do not fail for arbitrary validation errors. Only for failed authorization.
    private static void denied(Runnable operation, String message) {
        try {
            operation.run();
        } catch (IllegalStateException e) {
            String reason = e.getMessage();
            if ("User must be logged in".equals(reason)
                    || "Manager permissions required".equals(reason)
                    || "Insufficient permissions to perform this operation".equals(reason)
                    || "Kitchen staff cannot access unsubmitted orders".equals(reason)) {
                System.out.println("PASS: " + message);
                return;
            }
            throw e;
        }
        throw new AssertionError("FAIL: " + message);
    }

    private static void execute(String sql, Object... values) {
        TransactionManager.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                for (int i = 0; i < values.length; i++) {
                    statement.setObject(i + 1, values[i]);
                }
                statement.executeUpdate();
                return null;
            }
        });
    }

    // Delete only records owned by this test and in foreign-key order.
    private static void cleanup(int tableId, int itemId, int categoryId, String... usernames) {
        TransactionManager.inTransaction(() -> {
            if (tableId > 0) {
                execute(
                        "DELETE o FROM customer_order o JOIN table_visit v "
                                + "ON o.visit_id = v.visit_id WHERE v.table_id = ?",
                        tableId);
                execute(
                        "DELETE b FROM bill b JOIN table_visit v " + "ON b.visit_id = v.visit_id WHERE v.table_id = ?",
                        tableId);
                execute("DELETE FROM table_visit WHERE table_id = ?", tableId);
                execute("DELETE FROM restaurant_table WHERE table_id = ?", tableId);
            }
            if (itemId > 0) {
                execute("DELETE FROM menu_item WHERE menu_item_id = ?", itemId);
            }
            if (categoryId > 0) {
                execute("DELETE FROM menu_category WHERE category_id = ?", categoryId);
            }
            for (String username : usernames) {
                execute("DELETE FROM `user` WHERE username = ?", username);
            }
        });
        System.out.println("Authorization test records cleaned up.");
    }
}
