package com.roms.ui;

import com.roms.application.ApplicationContext;
import com.roms.enums.*;
import com.roms.model.*;
import com.roms.model.MenuItem;
import com.roms.service.AuthenticationService.UserProfile;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.stage.Window;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/*
 * Connects the JavaFX interface to the existing business services.
 *
 * A single worker serialises database operations and session changes.
 *
 * Only the JavaFX thread modifies visual controls.
 */
public class WorkspaceController {

    @FXML
    private Label identity, status;
    @FXML
    private VBox navigation, content;

    @FXML
    private HBox headerActions;

    private ApplicationContext context;
    private UserProfile user;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "roms-database");
        thread.setDaemon(true);
        return thread;
    });

    private boolean busy;
    private Dialog<ButtonType> configurationDialog;

    public void start(ApplicationContext context) {
        this.context = context;
        loginScreen();
    }

    public void shutdown() {
        worker.shutdownNow();
    }

    // Shared Database Execution
    private <T> void run(Supplier<T> operation, Consumer<T> success) {
        if (busy) {
            return;
        }
        busy = true;
        setBusy(true);
        status.setText("Working...");
        worker.execute(() -> {
            try {
                T value = operation.get();
                Platform.runLater(() -> {
                    busy = false;
                    setBusy(false);
                    status.setText("Ready");
                    try {
                        success.accept(value);
                    } catch (RuntimeException e) {
                        error(e);
                    }
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> {
                    busy = false;
                    setBusy(false);
                    error(e);
                });
            }
        });
    }

    private void setBusy(boolean value) {
        content.setDisable(value);
        navigation.setDisable(value);
        headerActions.setDisable(value);
    }

    private void act(Runnable operation, Runnable refresh) {
        run(
                () -> {
                    operation.run();
                    return null;
                },
                ignored -> refresh.run());
    }

    private void error(RuntimeException e) {
        status.setText("Operation failed");
        String message = e.getMessage() == null ? "Unexpected error" : e.getMessage();
        Alert alert = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
        alert.setHeaderText("Unable to complete operation");
        Window owner = configurationDialog == null
                ? content.getScene().getWindow()
                : configurationDialog.getDialogPane().getScene().getWindow();
        alert.initOwner(owner);
        alert.showAndWait();
    }

    private Button button(String name, Runnable action) {
        Button button = new Button(name);
        button.setOnAction(event -> {
            try {
                action.run();
            } catch (RuntimeException e) {
                error(e);
            }
        });
        return button;
    }

    private Button primary(String name, Runnable action) {
        Button button = button(name, action);
        button.getStyleClass().add("primary");
        return button;
    }

    private void page(String heading, String detail) {
        content.getChildren().clear();
        content.setAlignment(Pos.TOP_LEFT);
        Label title = new Label(heading);
        title.getStyleClass().add("title");
        Label subtitle = new Label(detail);
        subtitle.getStyleClass().add("subtitle");
        subtitle.setWrapText(true);
        content.getChildren().addAll(title, subtitle);
    }

    private void grow(Node node) {
        content.getChildren().add(node);
        VBox.setVgrow(node, Priority.ALWAYS);
    }

    private void actions(Node... nodes) {
        FlowPane row = new FlowPane(8, 8, nodes);
        content.getChildren().add(row);
    }

    private void nav(String label, Runnable action) {
        Button button = button(label, action);
        button.setMaxWidth(Double.MAX_VALUE);
        navigation.getChildren().add(button);
    }

    private <T> TableView<T> table(List<T> rows) {
        TableView<T> table = new TableView<>(FXCollections.observableArrayList(rows));
        table.setPlaceholder(new Label("No records to display"));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        return table;
    }

    private <T> void column(TableView<T> table, String title, Function<T, ?> value) {
        TableColumn<T, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(String.valueOf(value.apply(cell.getValue()))));
        table.getColumns().add(column);
    }

    private <T> T selected(TableView<T> table) {
        T value = table.getSelectionModel().getSelectedItem();
        if (value == null) {
            throw new IllegalArgumentException("Select a record first");
        }
        return value;
    }

    private <T> ComboBox<T> choice(List<T> values, Function<T, String> label) {
        ComboBox<T> box = new ComboBox<>(FXCollections.observableArrayList(values));
        box.setMaxWidth(Double.MAX_VALUE);
        box.setConverter(new StringConverter<>() {
            @Override
            public String toString(T value) {
                return value == null ? "" : label.apply(value);
            }

            @Override
            public T fromString(String value) {
                return null;
            }
        });
        return box;
    }

    private <T> T required(ComboBox<T> box) {
        if (box.getValue() == null) {
            throw new IllegalArgumentException("Select an option");
        }
        return box.getValue();
    }

    private TextField field(String value) {
        return new TextField(value);
    }

    private CheckBox check(boolean value) {
        CheckBox box = new CheckBox();
        box.setSelected(value);
        return box;
    }

    private BigDecimal money(TextField field) {
        return new BigDecimal(field.getText().trim());
    }

    private int number(TextField field) {
        return Integer.parseInt(field.getText().trim());
    }

    private String cash(BigDecimal amount) {
        return "$" + amount.toPlainString();
    }

    private boolean form(String title, String[] labels, Node... fields) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle(title);
        dialog.initOwner(content.getScene().getWindow());
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(12));
        for (int i = 0; i < fields.length; i++) {
            grid.add(new Label(labels[i]), 0, i);
            grid.add(fields[i], 1, i);
        }
        dialog.getDialogPane().setContent(grid);
        /*
         * Validate the supplied information before allowing
         * the dialog to close.
         *
         * Consuming the event prevents the dialog from closing
         * when invalid or incomplete information is supplied.
         */
        dialog.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, event -> {
            try {
                for (int i = 0; i < fields.length; i++) {
                    String label = labels[i];
                    Node input = fields[i];
                    // Ensure required selections have been made.
                    if (input instanceof ComboBox<?> box && box.getValue() == null && !label.contains("optional")) {
                        throw new IllegalArgumentException("Please select " + label.toLowerCase(Locale.ROOT));
                    }
                    // Validate text and numeric fields.
                    if (input instanceof TextField text && !label.equals("Description")) {
                        if (text.getText().isBlank()) {
                            throw new IllegalArgumentException("Please enter " + label.toLowerCase(Locale.ROOT));
                        }
                        if (List.of("Quantity", "Capacity", "Seats", "Table number")
                                        .contains(label)
                                && number(text) <= 0) {
                            throw new IllegalArgumentException(label + " must be greater than zero");
                        }
                        if (List.of("Additional price", "Base price", "Value").contains(label)
                                && money(text).signum() < 0) {
                            throw new IllegalArgumentException(label + " cannot be negative");
                        }
                        if (label.contains("12+ characters")
                                && (text.getText().length() < 12
                                        || text.getText().length() > 128)) {
                            throw new IllegalArgumentException(
                                    "Password must contain between " + "12 and 128 characters");
                        }
                    }
                }
            } catch (RuntimeException ex) {
                event.consume();
                configurationWarning(
                        dialog,
                        ex instanceof NumberFormatException
                                ? "Enter a valid number in the numeric fields."
                                : ex.getMessage());
            }
        });
        return dialog.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    private boolean confirm(String message) {
        return new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.OK, ButtonType.CANCEL)
                        .showAndWait()
                        .orElse(ButtonType.CANCEL)
                == ButtonType.OK;
    }

    // AUTHENTICATION AND NAVIGATION
    private void loginScreen() {
        user = null;
        identity.setText("Restaurant Order Management System");
        navigation.getChildren().clear();
        navigation.setVisible(false);
        navigation.setManaged(false);
        headerActions.getChildren().clear();
        page("Welcome to ROMS", "Sign in with your employee account.");
        content.setAlignment(Pos.CENTER);
        TextField username = new TextField();
        username.setPromptText("Username");
        PasswordField password = new PasswordField();
        password.setPromptText("Password");
        Button login = primary("Sign in", () -> {
            String name = username.getText();
            char[] secret = password.getText().toCharArray();
            password.clear();
            run(
                    () -> {
                        try {
                            return context.getAuthenticationService().login(name, secret);
                        } finally {
                            Arrays.fill(secret, '\0');
                        }
                    },
                    profile -> {
                        user = profile;
                        dashboard();
                    });
        });
        login.setDefaultButton(true);
        login.setMaxWidth(Double.MAX_VALUE);
        VBox card = new VBox(12, new Label("Employee login"), username, password, login);
        card.getStyleClass().add("card");
        card.setMaxWidth(390);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        content.getChildren().add(card);
    }

    private void dashboard() {
        identity.setText(user.fullName() + " | " + user.role().name().replace('_', ' '));
        navigation.setManaged(true);
        navigation.setVisible(true);
        navigation.getChildren().clear();
        headerActions
                .getChildren()
                .setAll(
                        button("Change password", this::changePassword),
                        button(
                                "Sign out",
                                () -> act(
                                        () -> context.getAuthenticationService().logout(), this::loginScreen)));
        // Display waiter and manager operations.
        if (user.role() != UserRole.KITCHEN_STAFF) {
            nav("Restaurant tables", this::tables);
            nav("Orders", this::orders);
        }
        // Display kitchen and manager operations.
        if (user.role() != UserRole.WAITER) {
            nav("Kitchen queue", this::kitchen);
        }
        // Display administrative operations.
        if (user.role() == UserRole.MANAGER) {
            nav("Menu items", this::menuItems);
            nav("Categories", this::categories);
            nav("Customisations", this::options);
            nav("Discounts", this::discounts);
            nav("Employees", this::employees);
        }
        if (user.role() == UserRole.KITCHEN_STAFF) {
            kitchen();
        } else {
            tables();
        }
    }

    private void changePassword() {
        PasswordField old = new PasswordField();
        PasswordField next = new PasswordField();
        if (form("Change password", new String[] {"Current password", "New password (12+ characters)"}, old, next)) {
            char[] a = old.getText().toCharArray();
            char[] b = next.getText().toCharArray();
            old.clear();
            next.clear();
            act(
                    () -> {
                        try {
                            context.getAuthenticationService().changePassword(a, b);
                        } finally {
                            Arrays.fill(a, '\0');
                            Arrays.fill(b, '\0');
                        }
                    },
                    () -> status.setText("Password changed"));
        }
    }

    // TABLES AND VISITS
    private void tables() {
        run(() -> context.getTableService().getAllTables(), rows -> {
            page("Restaurant tables", "Select a table to manage its reservation, visit or payment.");
            actions(button("Refresh", this::tables));
            if (user.role() == UserRole.MANAGER) {
                actions(primary("Add table", () -> {
                    TextField num = field("");
                    TextField cap = field("4");
                    if (form("Add table", new String[] {"Table number", "Capacity"}, num, cap)) {
                        RestaurantTable table = new RestaurantTable(number(num), number(cap), TableStatus.VACANT);
                        act(() -> context.getTableService().addTable(table), this::tables);
                    }
                }));
            }
            FlowPane cards = new FlowPane(12, 12);
            for (RestaurantTable table : rows) {
                Button card = button(
                        "Table " + table.getTableNumber() + "\n" + table.getStatus() + " · " + table.getCapacity()
                                + " seats",
                        () -> visit(table.getTableId()));
                card.getStyleClass()
                        .addAll("table-card", table.getStatus().name().toLowerCase(Locale.ROOT));
                cards.getChildren().add(card);
            }
            if (rows.isEmpty()) {
                cards.getChildren().add(new Label("No tables configured. Ask a manager to add tables."));
            }
            ScrollPane scroll = new ScrollPane(cards);
            scroll.setFitToWidth(true);
            grow(scroll);
        });
    }

    // Visit Data
    private record VisitData(RestaurantTable table, TableVisit visit, List<Order> orders, List<Discount> discounts) {}

    private void visit(int tableId) {
        run(
                () -> {
                    RestaurantTable table = context.getTableService().getTableById(tableId);
                    TableVisit open = context.getTableService().getVisitsByTable(tableId).stream()
                            .filter(TableVisit::isOpen)
                            .findFirst()
                            .orElse(null);
                    List<Order> orders =
                            open == null ? List.of() : context.getOrderService().getOrdersByVisit(open.getVisitId());
                    return new VisitData(
                            table, open, orders, context.getDiscountService().getActiveDiscounts());
                },
                data -> {
                    RestaurantTable table = data.table();
                    TableVisit visit = data.visit();
                    page(
                            "Table " + table.getTableNumber(),
                            table.getStatus() + " · " + table.getCapacity() + " seats"
                                    + (visit == null ? " · No open visit" : " · Visit #" + visit.getVisitId()));
                    actions(button("Back to tables", this::tables), button("Refresh", () -> visit(tableId)));
                    // Allow managers to modify table capacity.
                    if (user.role() == UserRole.MANAGER) {
                        actions(button("Change capacity", () -> {
                            TextField cap = field(String.valueOf(table.getCapacity()));
                            if (form("Capacity", new String[] {"Seats"}, cap)) {
                                int n = number(cap);
                                act(
                                        () -> context.getTableService().updateTableCapacity(tableId, n),
                                        () -> visit(tableId));
                            }
                        }));
                    }
                    // Display operations for tables without an open visit.
                    if (visit == null) {
                        if (table.getStatus() != TableStatus.OCCUPIED) {
                            actions(primary(
                                    "Seat customers",
                                    () -> act(
                                            () -> context.getTableService().openVisit(tableId), () -> visit(tableId))));
                        }
                        if (table.getStatus() == TableStatus.VACANT) {
                            actions(button(
                                    "Reserve",
                                    () -> act(
                                            () -> context.getTableService().reserveTable(tableId),
                                            () -> visit(tableId))));
                        }
                        if (table.getStatus() == TableStatus.RESERVED) {
                            actions(button(
                                    "Cancel reservation",
                                    () -> act(
                                            () -> context.getTableService().cancelReservation(tableId),
                                            () -> visit(tableId))));
                        }
                        if (table.getStatus() == TableStatus.OCCUPIED) {
                            actions(primary(
                                    "Release table",
                                    () -> act(() -> context.getTableService().releaseTable(tableId), this::tables)));
                        }
                        return;
                    }
                    // Display orders associated with the open visit.
                    int visitId = visit.getVisitId();
                    TableView<Order> list = orderTable(data.orders());
                    grow(list);
                    actions(
                            primary(
                                    "New order",
                                    () -> run(
                                            () -> context.getOrderService().createOrder(tableId),
                                            order -> order(order.getOrderId(), () -> visit(tableId)))),
                            button(
                                    "Open selected order",
                                    () -> order(selected(list).getOrderId(), () -> visit(tableId))),
                            button("Apply discount", () -> {
                                ComboBox<Discount> box = choice(
                                        data.discounts(), d -> d.getName() + " · " + d.getValue() + " " + d.getType());
                                if (form("Apply discount", new String[] {"Discount"}, box)) {
                                    int id = required(box).getDiscountId();
                                    act(
                                            () -> context.getDiscountService().applyDiscount(visitId, id),
                                            () -> visit(tableId));
                                }
                            }),
                            button(
                                    "Remove discount",
                                    () -> act(
                                            () -> context.getDiscountService().removeDiscountFromVisit(visitId),
                                            () -> visit(tableId))),
                            primary("Preview / pay bill", () -> bill(visitId, tableId)),
                            button("Close without bill", () -> {
                                if (confirm("Close this visit without a bill?")) {
                                    act(
                                            () -> context.getTableService().closeVisitWithoutBill(visitId),
                                            () -> visit(tableId));
                                }
                            }));
                });
    }

    private void bill(int visitId, int tableId) {
        run(() -> context.getBillingService().previewBill(visitId), bill -> {
            String summary = "Subtotal: " + cash(bill.subtotal()) + "\nDiscount: " + cash(bill.discountAmount())
                    + "\nTax: " + cash(bill.taxAmount()) + "\nTotal: " + cash(bill.total());
            if (confirm(summary + "\n\nConfirm only after payment has been received.")) {
                run(() -> context.getBillingService().finaliseBill(visitId), paid -> {
                    new Alert(Alert.AlertType.INFORMATION, "Payment recorded: " + cash(paid.total()), ButtonType.OK)
                            .showAndWait();
                    visit(tableId);
                });
            }
        });
    }

    // ORDERS AND KITCHEN
    private TableView<Order> orderTable(List<Order> orders) {
        TableView<Order> table = table(orders);
        column(table, "ID", Order::getOrderId);
        column(table, "Daily #", o -> o.getDailyOrderNumber() == null ? "—" : o.getDailyOrderNumber());
        column(table, "Table", o -> o.getTable().getTableNumber());
        column(table, "Status", Order::getStatus);
        column(table, "Items", o -> o.getItems().size());
        column(table, "Payment", Order::getPaymentStatus);
        return table;
    }

    private void orders() {
        run(() -> context.getOrderService().getOpenOrders(), rows -> {
            page("Open orders", "Manage orders across all restaurant tables.");
            TableView<Order> table = orderTable(rows);
            grow(table);
            actions(
                    button("Refresh", this::orders),
                    primary("Open order", () -> order(selected(table).getOrderId(), this::orders)));
        });
    }

    private void kitchen() {
        run(
                () -> context.getOrderService().getOpenOrders().stream()
                        .filter(o -> o.getStatus() == OrderStatus.PENDING
                                || o.getStatus() == OrderStatus.PREPARING
                                || o.getStatus() == OrderStatus.READY)
                        .toList(),
                rows -> {
                    page("Kitchen queue", "Pending, preparing and ready orders. Refresh to retrieve new orders.");
                    TableView<Order> table = orderTable(rows);
                    grow(table);
                    actions(
                            button("Refresh", this::kitchen),
                            primary("View ticket", () -> order(selected(table).getOrderId(), this::kitchen)),
                            button(
                                    "Begin preparation",
                                    () -> changeStatus(
                                            selected(table).getOrderId(), OrderStatus.PREPARING, this::kitchen)),
                            button(
                                    "Mark ready",
                                    () -> changeStatus(
                                            selected(table).getOrderId(), OrderStatus.READY, this::kitchen)));
                });
    }

    private void changeStatus(int id, OrderStatus status, Runnable refresh) {
        act(() -> context.getOrderService().updateOrderStatus(id, status), refresh);
    }

    private String itemDetails(OrderItem item) {
        List<String> details = new ArrayList<>();
        for (OrderItemCustomisation c : item.getSelectedCustomisations()) {
            details.add(c.getOption().getName());
        }
        for (OrderComboSelection selection : item.getComboSelections()) {
            String text = selection.getGroup().getName() + ": "
                    + selection.getMenuItem().getName();
            for (OrderItemCustomisation c : selection.getSelectedCustomisations()) {
                text += " + " + c.getOption().getName();
            }
            details.add(text);
        }
        return String.join("; ", details);
    }

    // Order Data
    private record OrderData(Order order, List<MenuItem> menu) {}

    private void order(int orderId, Runnable back) {
        run(
                () -> new OrderData(
                        context.getOrderService().getOrderById(orderId),
                        user.role() == UserRole.KITCHEN_STAFF
                                ? List.of()
                                : context.getMenuService().getAvailableMenuItems()),
                data -> {
                    Order order = data.order();
                    Runnable refresh = () -> order(orderId, back);
                    page(
                            "Order #" + orderId + " · Table " + order.getTable().getTableNumber(),
                            order.getStatus() + " | Subtotal " + cash(order.calculateSubtotal()));
                    actions(button("Back", back), button("Refresh", refresh));
                    TableView<OrderItem> table = table(order.getItems());
                    column(table, "Item", i -> i.getMenuItem().getName());
                    column(table, "Quantity", OrderItem::getQuantity);
                    column(table, "Options / combo", this::itemDetails);
                    column(table, "Total", i -> cash(i.calculateLineTotal()));
                    grow(table);
                    // Kitchen staff and managers can prepare orders.
                    if (user.role() != UserRole.WAITER) {
                        if (order.getStatus() == OrderStatus.PENDING) {
                            actions(primary(
                                    "Begin preparation", () -> changeStatus(orderId, OrderStatus.PREPARING, refresh)));
                        }
                        if (order.getStatus() == OrderStatus.PREPARING) {
                            actions(primary("Mark ready", () -> changeStatus(orderId, OrderStatus.READY, refresh)));
                        }
                    }
                    // Do not display waiter operations to kitchen staff.
                    if (user.role() == UserRole.KITCHEN_STAFF) {
                        return;
                    }
                    if (order.getStatus() == OrderStatus.READY) {
                        actions(primary("Mark served", () -> changeStatus(orderId, OrderStatus.SERVED, refresh)));
                    }
                    // Allow food modifications only while the order
                    // is editable and has not been paid for.
                    if ((order.getStatus() == OrderStatus.DRAFT || order.getStatus() == OrderStatus.PENDING)
                            && order.getPaymentStatus() == PaymentStatus.UNPAID) {
                        actions(
                                primary("Add food", () -> {
                                    ComboBox<MenuItem> menu =
                                            choice(data.menu(), m -> m.getName() + " · " + cash(m.getPrice()));
                                    TextField quantity = field("1");
                                    if (form("Add food", new String[] {"Menu item", "Quantity"}, menu, quantity)) {
                                        int id = required(menu).getMenuItemId();
                                        int qty = number(quantity);
                                        act(() -> context.getOrderService().addOrderItem(orderId, id, qty), refresh);
                                    }
                                }),
                                button("Quantity", () -> {
                                    OrderItem item = selected(table);
                                    TextField quantity = field(String.valueOf(item.getQuantity()));
                                    if (form("Quantity", new String[] {"Quantity"}, quantity)) {
                                        int qty = number(quantity);
                                        act(
                                                () -> context.getOrderService()
                                                        .updateItemQuantity(orderId, item.getOrderItemID(), qty),
                                                refresh);
                                    }
                                }),
                                button("Remove item", () -> {
                                    OrderItem item = selected(table);
                                    if (confirm("Remove selected item?")) {
                                        act(
                                                () -> context.getOrderService()
                                                        .removeOrderItem(orderId, item.getOrderItemID()),
                                                refresh);
                                    }
                                }),
                                button("Customise / combo", () -> customise(orderId, selected(table), refresh)));
                    }
                    // Submit draft orders to the kitchen.
                    if (order.getStatus() == OrderStatus.DRAFT) {
                        actions(primary(
                                "Submit to kitchen",
                                () -> act(() -> context.getOrderService().submitOrder(orderId), refresh)));
                    }
                    // Allow cancellation before preparation begins.
                    if (order.getStatus() == OrderStatus.DRAFT || order.getStatus() == OrderStatus.PENDING) {
                        actions(button("Cancel order", () -> {
                            if (confirm("Cancel this order?")) {
                                act(() -> context.getOrderService().cancelOrder(orderId), refresh);
                            }
                        }));
                    }
                });
    }

    // PERSISTENT CONFIGURATION WINDOW
    private void configurationWarning(Dialog<?> dialog, String message) {
        Alert warning = new Alert(Alert.AlertType.WARNING, message, ButtonType.OK);
        warning.initOwner(dialog.getDialogPane().getScene().getWindow());
        warning.setHeaderText("Check your selection");
        warning.showAndWait();
    }

    /*
     * Keep the configuration window open while the user
     * selects combo components and customisation options.
     *
     * Changes are saved individually through the service layer.
     *
     * The window remains open if an invalid selection is made
     * or if any of the required combo groups are incomplete.
     */
    private void customise(int orderId, OrderItem item, Runnable refresh) {
        int itemId = item.getOrderItemID();
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(content.getScene().getWindow());
        dialog.setTitle("Configure " + item.getMenuItem().getName());
        dialog.setResizable(true);
        ButtonType done = new ButtonType("Done", ButtonBar.ButtonData.OK_DONE);
        ButtonType close = new ButtonType("Close", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(done, close);
        VBox panel = new VBox(12);
        panel.setPadding(new Insets(16));
        panel.setPrefWidth(540);
        ScrollPane scroll = new ScrollPane(panel);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(420);
        dialog.getDialogPane().setContent(scroll);
        OrderItem[] current = {item};
        boolean[] saving = {false};
        Runnable[] render = new Runnable[1];
        /*
         * Perform database modifications using the worker.
         *
         * If an operation fails, the configuration window
         * remains open and the last saved selections are displayed.
         */
        Consumer<Runnable> save = operation -> {
            if (saving[0]) {
                return;
            }
            saving[0] = true;
            dialog.getDialogPane().setDisable(true);
            worker.execute(() -> {
                try {
                    operation.run();
                    // Retrieve the updated order item from the database.
                    OrderItem updated = context.getOrderService().getOrderById(orderId).getItems().stream()
                            .filter(i -> i.getOrderItemID() == itemId)
                            .findFirst()
                            .orElseThrow();
                    Platform.runLater(() -> {
                        saving[0] = false;
                        dialog.getDialogPane().setDisable(false);
                        current[0] = updated;
                        render[0].run();
                    });
                } catch (RuntimeException ex) {
                    Platform.runLater(() -> {
                        saving[0] = false;
                        dialog.getDialogPane().setDisable(false);
                        render[0].run();
                        configurationWarning(
                                dialog, ex.getMessage() == null ? "Unable to save selection" : ex.getMessage());
                    });
                }
            });
        };
        // Render Configuration Controls
        render[0] = () -> {
            OrderItem row = current[0];
            panel.getChildren().clear();
            Label hint = new Label("Choices and checkboxes save immediately. " + "Done checks required combo groups. "
                    + "Close leaves saved changes in place.");
            hint.setWrapText(true);
            panel.getChildren().addAll(hint, new Label("Current line total: " + cash(row.calculateLineTotal())));
            // Display customisations for regular menu items.
            if (!row.getMenuItem().isCombo()) {
                addOptionControls(
                        panel,
                        row.getMenuItem(),
                        row.getSelectedCustomisations(),
                        id -> save.accept(() -> context.getOrderService().addCustomisation(orderId, itemId, id)),
                        id -> save.accept(() -> context.getOrderService().removeCustomisation(orderId, itemId, id)));
                return;
            }
            // Display every combo group in the same window.
            for (ComboGroup group : row.getMenuItem().getComboGroups()) {
                int groupId = group.getGroupId();
                OrderComboSelection selection = row.getComboSelections().stream()
                        .filter(c -> c.getGroup().getGroupId() == groupId)
                        .findFirst()
                        .orElse(null);
                Label heading = new Label(group.getName()
                        + (selection == null
                                ? " (required — not selected)"
                                : " — " + selection.getMenuItem().getName()));
                heading.setStyle("-fx-font-weight: bold;");
                ComboBox<ComboChoice> box = choice(
                        group.getChoices(), c -> c.getMenuItem().getName() + " +" + cash(c.getAdditionalPrice()));
                // Restore the previously selected combo component.
                if (selection != null) {
                    group.getChoices().stream()
                            .filter(c -> c.getMenuItem().getMenuItemId()
                                    == selection.getMenuItem().getMenuItemId())
                            .findFirst()
                            .ifPresent(box::setValue);
                }
                Button apply = primary("Apply choice", () -> {
                    if (box.getValue() == null) {
                        configurationWarning(dialog, "Choose an item for " + group.getName());
                        return;
                    }
                    int id = box.getValue().getMenuItem().getMenuItemId();
                    save.accept(() -> context.getOrderService().setComboSelection(orderId, itemId, groupId, id));
                });
                // Apply a choice immediately when it is selected.
                box.setOnAction(event -> {
                    if (box.getValue() != null) {
                        apply.fire();
                    }
                });
                panel.getChildren().addAll(new Separator(), heading, new HBox(8, box, apply));
                // Display customisations belonging to
                // the selected combo component.
                if (selection != null) {
                    addOptionControls(
                            panel,
                            selection.getMenuItem(),
                            selection.getSelectedCustomisations(),
                            id -> save.accept(() -> context.getOrderService()
                                    .addComboSelectionCustomisation(orderId, itemId, groupId, id)),
                            id -> save.accept(() -> context.getOrderService()
                                    .removeComboSelectionCustomisation(orderId, itemId, groupId, id)));
                    panel.getChildren()
                            .add(button(
                                    "Remove choice",
                                    () -> save.accept(() ->
                                            context.getOrderService().removeComboSelection(orderId, itemId, groupId))));
                }
            }
        };
        // Validate Configuration Before Closing
        dialog.getDialogPane().lookupButton(done).addEventFilter(ActionEvent.ACTION, event -> {
            if (saving[0]) {
                event.consume();
                return;
            }
            // Prevent Done from closing the window
            // while required combo groups are incomplete.
            for (ComboGroup group : current[0].getMenuItem().getComboGroups()) {
                boolean missing = current[0].getComboSelections().stream()
                        .noneMatch(c -> c.getGroup().getGroupId() == group.getGroupId());
                if (missing) {
                    event.consume();
                    configurationWarning(dialog, "Please choose and apply an item for " + group.getName());
                    return;
                }
            }
        });
        // Prevent closing the window during a database operation.
        dialog.setOnCloseRequest(event -> {
            if (saving[0]) {
                event.consume();
            }
        });
        configurationDialog = dialog;
        try {
            render[0].run();
            dialog.showAndWait();
        } finally {
            configurationDialog = null;
            refresh.run();
        }
    }

    private void addOptionControls(
            VBox panel,
            MenuItem menu,
            List<OrderItemCustomisation> selectedOptions,
            Consumer<Integer> add,
            Consumer<Integer> remove) {
        for (CustomisationOption option : menu.getCustomisations()) {
            boolean selected =
                    selectedOptions.stream().anyMatch(c -> c.getOption().getOptionId() == option.getOptionId());
            // Do not display inactive options unless they
            // were previously selected for this order item.
            if (!option.isActive() && !selected) {
                continue;
            }
            CheckBox box = new CheckBox(option.getName() + " +" + cash(option.getAdditionalPrice()));
            box.setSelected(selected);
            box.setOnAction(event -> {
                boolean wanted = box.isSelected();
                box.setSelected(selected);
                if (wanted) {
                    add.accept(option.getOptionId());
                } else {
                    remove.accept(option.getOptionId());
                }
            });
            panel.getChildren().add(box);
        }
        // Previously applied options may no longer be
        // offered as part of the current menu configuration.
        for (OrderItemCustomisation saved : selectedOptions) {
            int id = saved.getOption().getOptionId();
            if (menu.getCustomisations().stream().anyMatch(c -> c.getOptionId() == id)) {
                continue;
            }
            panel.getChildren().add(button("Remove " + saved.getOption().getName(), () -> remove.accept(id)));
        }
    }

    // MANAGER CONFIGURATION
    private void categories() {
        run(() -> context.getMenuService().getAllCategories(), rows -> {
            page("Menu categories", "Create, rename or deactivate categories.");
            TableView<MenuCategory> table = table(rows);
            column(table, "ID", MenuCategory::getCategoryId);
            column(table, "Name", MenuCategory::getName);
            column(table, "Active", MenuCategory::isActive);
            grow(table);
            actions(
                    primary("Add category", () -> categoryForm(null)),
                    button("Edit selected", () -> categoryForm(selected(table))),
                    button("Refresh", this::categories));
        });
    }

    private void categoryForm(MenuCategory existing) {
        TextField name = field(existing == null ? "" : existing.getName());
        CheckBox active = check(existing == null || existing.isActive());
        if (form("Category", new String[] {"Name", "Active"}, name, active)) {
            String value = name.getText();
            boolean enabled = active.isSelected();
            act(
                    () -> {
                        if (existing == null) {
                            context.getMenuService().addCategory(new MenuCategory(value, enabled));
                        } else {
                            existing.setName(value);
                            existing.setActive(enabled);
                            context.getMenuService().updateCategory(existing);
                        }
                    },
                    this::categories);
        }
    }

    private void options() {
        run(() -> context.getMenuService().getAllCustomisationOptions(), rows -> {
            page("Customisation options", "Manage add-ons and their additional prices.");
            TableView<CustomisationOption> table = table(rows);
            column(table, "Name", CustomisationOption::getName);
            column(table, "Additional price", c -> cash(c.getAdditionalPrice()));
            column(table, "Active", CustomisationOption::isActive);
            grow(table);
            actions(
                    primary("Add option", () -> optionForm(null)),
                    button("Edit selected", () -> optionForm(selected(table))),
                    button("Refresh", this::options));
        });
    }

    private void optionForm(CustomisationOption existing) {
        TextField name = field(existing == null ? "" : existing.getName());
        TextField price =
                field(existing == null ? "0.00" : existing.getAdditionalPrice().toPlainString());
        CheckBox active = check(existing == null || existing.isActive());
        if (form("Customisation", new String[] {"Name", "Additional price", "Active"}, name, price, active)) {
            String value = name.getText();
            BigDecimal amount = money(price);
            boolean enabled = active.isSelected();
            act(
                    () -> {
                        if (existing == null) {
                            context.getMenuService()
                                    .addCustomisationOption(new CustomisationOption(value, amount, enabled));
                        } else {
                            existing.setName(value);
                            existing.setAdditionalPrice(amount);
                            existing.setActive(enabled);
                            context.getMenuService().updateCustomisationOption(existing);
                        }
                    },
                    this::options);
        }
    }

    // Menu Data
    private record MenuData(List<MenuItem> items, List<MenuCategory> categories, List<CustomisationOption> options) {}

    private void menuItems() {
        run(
                () -> new MenuData(
                        context.getMenuService().getAllMenuItems(),
                        context.getMenuService().getAllCategories(),
                        context.getMenuService().getAllCustomisationOptions()),
                data -> {
                    page("Menu items", "Configure regular items, combo meals and available customisations.");
                    TableView<MenuItem> table = table(data.items());
                    column(table, "Name", MenuItem::getName);
                    column(table, "Category", m -> m.getCategory().getName());
                    column(table, "Price", m -> cash(m.getPrice()));
                    column(table, "Combo", MenuItem::isCombo);
                    column(table, "Available", MenuItem::isAvailable);
                    grow(table);
                    actions(
                            primary("Add item", () -> menuForm(null, data)),
                            button("Edit details", () -> menuForm(selected(table), data)),
                            button("Configure options / combo", () -> configureMenu(selected(table), data)),
                            button("Refresh", this::menuItems));
                });
    }

    private void menuForm(MenuItem existing, MenuData data) {
        TextField name = field(existing == null ? "" : existing.getName());
        TextField description = field(existing == null ? "" : existing.getDescription());
        TextField price = field(existing == null ? "0.00" : existing.getPrice().toPlainString());
        ComboBox<MenuCategory> category = choice(data.categories(), MenuCategory::getName);
        if (existing != null) {
            data.categories().stream()
                    .filter(c -> c.getCategoryId() == existing.getCategory().getCategoryId())
                    .findFirst()
                    .ifPresent(category::setValue);
        }
        CheckBox available = check(existing == null || existing.isAvailable());
        CheckBox combo = check(existing != null && existing.isCombo());
        combo.setDisable(existing != null);
        if (form(
                "Menu item",
                new String[] {"Name", "Description", "Base price", "Category", "Available", "Combo meal"},
                name,
                description,
                price,
                category,
                available,
                combo)) {
            String n = name.getText();
            String desc = description.getText();
            BigDecimal amount = money(price);
            MenuCategory cat = required(category);
            boolean enabled = available.isSelected();
            boolean isCombo = combo.isSelected();
            if (existing == null) {
                MenuItem item = new MenuItem(n, desc, amount, cat, enabled, isCombo);
                // A new combo must be configured as a
                // complete unit before being saved.
                if (isCombo) {
                    editComboBeforeSave(item, data);
                } else {
                    act(() -> context.getMenuService().addMenuItem(item), this::menuItems);
                }
            } else {
                act(
                        () -> {
                            existing.setName(n);
                            existing.setDescription(desc);
                            existing.setPrice(amount);
                            existing.setCategory(cat);
                            existing.setAvailable(enabled);
                            context.getMenuService().updateMenuItem(existing);
                        },
                        this::menuItems);
            }
        }
    }

    private void editComboBeforeSave(MenuItem item, MenuData data) {
        comboEditor(item, data, true);
    }

    private void configureMenu(MenuItem item, MenuData data) {
        if (item.isCombo()) {
            comboEditor(item, data, false);
            return;
        }
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(content.getScene().getWindow());
        dialog.setTitle("Configure options · " + item.getName());
        ButtonType save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);
        VBox panel = new VBox(10, new Label("Check each option that customers may select."));
        panel.setPadding(new Insets(14));
        Map<CustomisationOption, CheckBox> boxes = new LinkedHashMap<>();
        for (CustomisationOption option : data.options()) {
            CheckBox box = new CheckBox(option.getName() + " +" + cash(option.getAdditionalPrice())
                    + (option.isActive() ? "" : " (inactive)"));
            box.setSelected(item.getCustomisations().stream().anyMatch(c -> c.getOptionId() == option.getOptionId()));
            boxes.put(option, box);
            panel.getChildren().add(box);
        }
        ScrollPane scroll = new ScrollPane(panel);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(320);
        scroll.setPrefViewportWidth(440);
        dialog.getDialogPane().setContent(scroll);
        boolean[] saving = {false};
        /*
         * Keep the manager configuration dialog open
         * until the changes are successfully saved.
         */
        dialog.getDialogPane().lookupButton(save).addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            if (saving[0]) {
                return;
            }
            List<CustomisationOption> chosen = boxes.entrySet().stream()
                    .filter(entry -> entry.getValue().isSelected())
                    .map(Map.Entry::getKey)
                    .toList();
            saving[0] = true;
            dialog.getDialogPane().setDisable(true);
            worker.execute(() -> {
                try {
                    for (CustomisationOption c : new ArrayList<>(item.getCustomisations())) {
                        item.removeCustomisation(c);
                    }
                    for (CustomisationOption c : chosen) {
                        item.addCustomisation(c);
                    }
                    context.getMenuService().updateMenuItem(item);
                    Platform.runLater(() -> {
                        saving[0] = false;
                        dialog.getDialogPane().setDisable(false);
                        dialog.setResult(save);
                        dialog.close();
                    });
                } catch (RuntimeException ex) {
                    Platform.runLater(() -> {
                        saving[0] = false;
                        dialog.getDialogPane().setDisable(false);
                        configurationWarning(
                                dialog, ex.getMessage() == null ? "Unable to save options" : ex.getMessage());
                    });
                }
            });
        });
        dialog.setOnCloseRequest(event -> {
            if (saving[0]) {
                event.consume();
            }
        });
        dialog.showAndWait();
        menuItems();
    }

    private void comboEditor(MenuItem item, MenuData data, boolean isNew) {
        page(
                "Combo configuration · " + item.getName(),
                "Changes are saved together. " + "Cancel discards unsaved configuration changes.");
        // Display Combo Groups
        ListView<ComboGroup> groups = new ListView<>();
        groups.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(ComboGroup g, boolean empty) {
                super.updateItem(g, empty);
                setText(
                        empty || g == null
                                ? null
                                : g.getName() + " (" + g.getChoices().size() + " choices)");
            }
        });
        // Display Combo Choices
        ListView<ComboChoice> choices = new ListView<>();
        choices.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(ComboChoice c, boolean empty) {
                super.updateItem(c, empty);
                setText(empty || c == null ? null : c.getMenuItem().getName() + " +" + cash(c.getAdditionalPrice()));
            }
        });
        // Refresh the choices displayed for the selected group.
        Runnable refreshChoices = () -> {
            ComboGroup g = groups.getSelectionModel().getSelectedItem();
            choices.getItems().setAll(g == null ? List.of() : g.getChoices());
            groups.refresh();
        };
        groups.getItems().setAll(item.getComboGroups());
        groups.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> refreshChoices.run());
        HBox lists = new HBox(12, new VBox(6, new Label("Groups"), groups), new VBox(6, new Label("Choices"), choices));
        for (Node child : lists.getChildren()) {
            HBox.setHgrow(child, Priority.ALWAYS);
        }
        grow(lists);
        // Combo Configuration Operations
        actions(
                // Add a combo group.
                button("Add group", () -> {
                    TextField name = field("");
                    if (form("Group", new String[] {"Name"}, name)) {
                        ComboGroup g = new ComboGroup(name.getText());
                        item.addComboGroup(g);
                        groups.getItems().setAll(item.getComboGroups());
                        groups.getSelectionModel().select(g);
                    }
                }),
                // Rename an existing combo group.
                button("Rename group", () -> {
                    ComboGroup g = groups.getSelectionModel().getSelectedItem();
                    if (g == null) {
                        throw new IllegalArgumentException("Select a group");
                    }
                    TextField name = field(g.getName());
                    if (form("Rename group", new String[] {"Name"}, name)) {
                        g.setName(name.getText());
                        groups.refresh();
                    }
                }),
                // Remove an existing combo group.
                button("Remove group", () -> {
                    ComboGroup g = groups.getSelectionModel().getSelectedItem();
                    if (g == null) {
                        throw new IllegalArgumentException("Select a group");
                    }
                    if (confirm("Remove this group and its choices?")) {
                        item.removeComboGroup(g.getGroupId());
                        groups.getItems().setAll(item.getComboGroups());
                        refreshChoices.run();
                    }
                }),
                // Add a choice to the selected combo group.
                button("Add choice", () -> {
                    ComboGroup g = groups.getSelectionModel().getSelectedItem();
                    if (g == null) {
                        throw new IllegalArgumentException("Select a group");
                    }
                    /*
                     * Only display regular menu items that are
                     * not already included in the selected group.
                     */
                    ComboBox<MenuItem> box = choice(
                            data.items().stream()
                                    .filter(m -> !m.isCombo())
                                    .filter(m -> g.getChoices().stream()
                                            .noneMatch(c -> c.getMenuItem().getMenuItemId() == m.getMenuItemId()))
                                    .toList(),
                            MenuItem::getName);
                    TextField price = field("0.00");
                    if (form("Choice", new String[] {"Menu item", "Additional price"}, box, price)) {
                        g.addChoice(new ComboChoice(required(box), money(price)));
                        refreshChoices.run();
                    }
                }),
                // Modify the additional price of a combo choice.
                button("Edit surcharge", () -> {
                    ComboChoice c = choices.getSelectionModel().getSelectedItem();
                    if (c == null) {
                        throw new IllegalArgumentException("Select a choice");
                    }
                    TextField price = field(c.getAdditionalPrice().toPlainString());
                    if (form("Surcharge", new String[] {"Additional price"}, price)) {
                        c.setAdditionalPrice(money(price));
                        refreshChoices.run();
                    }
                }),
                // Remove an existing combo choice.
                button("Remove choice", () -> {
                    ComboGroup g = groups.getSelectionModel().getSelectedItem();
                    ComboChoice c = choices.getSelectionModel().getSelectedItem();
                    if (g == null || c == null) {
                        throw new IllegalArgumentException("Select a choice");
                    }
                    g.removeChoice(c.getChoiceId());
                    refreshChoices.run();
                }));
        // Save the complete combo configuration.
        actions(
                primary(
                        "Save configuration",
                        () -> act(
                                () -> {
                                    if (isNew) {
                                        context.getMenuService().addMenuItem(item);
                                    } else {
                                        context.getMenuService().updateMenuItem(item);
                                    }
                                },
                                this::menuItems)),
                button("Cancel", this::menuItems));
    }

    // DISCOUNT MANAGEMENT
    private void discounts() {
        run(() -> context.getDiscountService().getAllDiscounts(), rows -> {
            page("Discounts", "Manage fixed-amount and percentage discounts.");
            TableView<Discount> table = table(rows);
            column(table, "Name", Discount::getName);
            column(table, "Type", Discount::getType);
            column(table, "Value", Discount::getValue);
            column(table, "Active", Discount::isActive);
            grow(table);
            actions(
                    primary("Add discount", () -> discountForm(null)),
                    button("Edit selected", () -> discountForm(selected(table))),
                    button("Refresh", this::discounts));
        });
    }

    private void discountForm(Discount existing) {

        TextField name = field(existing == null ? "" : existing.getName());
        TextField amount = field(existing == null ? "0" : existing.getValue().toPlainString());
        ComboBox<DiscountType> type = choice(Arrays.asList(DiscountType.values()), Enum::name);
        type.setValue(existing == null ? DiscountType.FIXED_AMOUNT : existing.getType());
        CheckBox active = check(existing == null || existing.isActive());
        if (form("Discount", new String[] {"Name", "Type", "Value", "Active"}, name, type, amount, active)) {
            String n = name.getText();
            BigDecimal v = money(amount);
            DiscountType t = required(type);
            boolean enabled = active.isSelected();
            act(
                    () -> {
                        if (existing == null) {
                            context.getDiscountService().addDiscount(new Discount(n, t, v, enabled));
                        } else {
                            context.getDiscountService()
                                    .updateDiscount(new Discount(existing.getDiscountId(), n, t, v, enabled));
                        }
                    },
                    this::discounts);
        }
    }

    // EMPLOYEE MANAGEMENT
    private void employees() {
        run(() -> context.getAuthenticationService().getAllUsers(), rows -> {
            page("Employees", "Create accounts, manage roles and reset passwords.");
            TableView<UserProfile> table = table(rows);
            column(table, "Username", UserProfile::username);
            column(table, "Full name", UserProfile::fullName);
            column(table, "Role", UserProfile::role);
            column(table, "Active", UserProfile::active);
            grow(table);
            actions(
                    primary("Add employee", () -> employeeForm(null)),
                    button("Edit selected", () -> employeeForm(selected(table))),
                    button("Activate / deactivate", () -> {
                        UserProfile employee = selected(table);
                        if (confirm((employee.active() ? "Deactivate " : "Activate ") + employee.username() + "?")) {
                            act(
                                    () -> context.getAuthenticationService()
                                            .setUserActive(employee.userId(), !employee.active()),
                                    this::employees);
                        }
                    }),
                    button("Reset password", () -> {
                        UserProfile employee = selected(table);
                        PasswordField password = new PasswordField();
                        if (form("Reset password", new String[] {"New password (12+ characters)"}, password)) {
                            char[] secret = password.getText().toCharArray();
                            password.clear();
                            act(
                                    () -> {
                                        try {
                                            context.getAuthenticationService().resetPassword(employee.userId(), secret);
                                        } finally {
                                            Arrays.fill(secret, '\0');
                                        }
                                    },
                                    () -> status.setText("Password reset"));
                        }
                    }),
                    button("Refresh", this::employees));
        });
    }

    private void employeeForm(UserProfile existing) {
        TextField username = field(existing == null ? "" : existing.username());
        TextField name = field(existing == null ? "" : existing.fullName());
        ComboBox<UserRole> role = choice(Arrays.asList(UserRole.values()), Enum::name);
        role.setValue(existing == null ? UserRole.WAITER : existing.role());
        PasswordField password = new PasswordField();
        boolean accepted = existing == null
                ? form(
                        "New employee",
                        new String[] {"Username", "Full name", "Role", "Password (12+ characters)"},
                        username,
                        name,
                        role,
                        password)
                : form("Edit employee", new String[] {"Username", "Full name", "Role"}, username, name, role);
        if (!accepted) {
            return;
        }
        String u = username.getText();
        String n = name.getText();
        UserRole r = required(role);
        if (existing == null) {
            char[] secret = password.getText().toCharArray();
            password.clear();
            act(
                    () -> {
                        try {
                            context.getAuthenticationService().createUser(u, secret, n, r);
                        } finally {
                            Arrays.fill(secret, '\0');
                        }
                    },
                    this::employees);
        } else {
            act(() -> context.getAuthenticationService().updateUser(existing.userId(), u, n, r), this::employees);
        }
    }
}
