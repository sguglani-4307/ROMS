package com.roms.application;

import com.roms.repository.*;
import com.roms.repository.jdbc.*;
import com.roms.service.*;

/*
 * This class is used to instantiate and manage the various
 * repositories and services used in our application.
 *
 * Some of the services require more than one repository to
 * perform its function.
 *
 * Instead of each controller instantiating those services we
 * instantiate them here and create getters to allow access
 * to those services.
 *
 * Using this class also allows the controllers to use the
 * same instance of the AuthenticationService to keep the
 * same logged in user throughout the application.
 */

public final class ApplicationContext {

    // Repository Instances

    private final MenuCategoryRepository menuCategoryRepository;
    private final CustomisationOptionRepository customisationOptionRepository;
    private final MenuItemRepository menuItemRepository;
    private final RestaurantTableRepository restaurantTableRepository;
    private final TableVisitRepository tableVisitRepository;
    private final OrderRepository orderRepository;
    private final DiscountRepository discountRepository;
    private final UserRepository userRepository;

    // Service Instances

    private final MenuService menuService;
    private final TableService tableService;
    private final OrderService orderService;
    private final BillingService billingService;
    private final DiscountService discountService;
    private final AuthenticationService authenticationService;

    /*
     * Repositories must be instantiated first.
     *
     * To do this we assign to each repository the JDBC
     * implementation of that interface.
     */

    public ApplicationContext() {

        // Initialise Repositories

        menuCategoryRepository = new JdbcMenuCategoryRepository();
        customisationOptionRepository = new JdbcCustomisationOptionRepository();
        menuItemRepository = new JdbcMenuItemRepository();
        restaurantTableRepository = new JdbcRestaurantTableRepository();
        tableVisitRepository = new JdbcTableVisitRepository();
        orderRepository = new JdbcOrderRepository();
        discountRepository = new JdbcDiscountRepository();
        userRepository = new JdbcUserRepository();

        // Initialize authentication so everything uses the same session.
        authenticationService = new AuthenticationService(userRepository);

        // Initialise Services

        /*
         * MenuService must be instantiated before OrderService,
         * as OrderService must be able to access the menu service
         * to validate any item ordered.
         */

        menuService = new MenuService(
                menuItemRepository, menuCategoryRepository, customisationOptionRepository, authenticationService);

        // TableService requires access to restaurant tables.
        // customer visits and orders.

        tableService = new TableService(
                restaurantTableRepository, tableVisitRepository, orderRepository, authenticationService);

        // OrderService requires access to orders, tables,
        // visits and menu.

        orderService = new OrderService(
                orderRepository, restaurantTableRepository, tableVisitRepository, menuService, authenticationService);

        // BillingService needs access to customer visits
        // and orders.

        billingService = new BillingService(tableVisitRepository, orderRepository, authenticationService);

        // DiscountService needs access to discounts and
        // customer visits.

        discountService = new DiscountService(discountRepository, tableVisitRepository, authenticationService);
    }

    // Getters

    /*
     * Allow the service layer to be accessed from outside, but do not
     * reveal repository instances to controllers.
     *
     * Controllers must perform logic on the service layer, they
     * must not interact directly with repository classes to
     * interact with the database.
     */

    public MenuService getMenuService() {
        return menuService;
    }

    public TableService getTableService() {
        return tableService;
    }

    public OrderService getOrderService() {
        return orderService;
    }

    public BillingService getBillingService() {
        return billingService;
    }

    public DiscountService getDiscountService() {
        return discountService;
    }

    public AuthenticationService getAuthenticationService() {
        return authenticationService;
    }
}
