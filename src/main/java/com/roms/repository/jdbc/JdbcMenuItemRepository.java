package com.roms.repository.jdbc;

import com.roms.database.TransactionManager;
import com.roms.model.*;
import com.roms.repository.*;

import java.util.*;
import java.util.function.Predicate;

/*
 * The purpose of this class is to store and reconstruct a menu item
 * along with its customisation options, combo groups and combo choices.
 *
 * Instead of storing changes to each of these components separately,
 * we treat the menu item and its entire configuration as a single unit.
 *
 * Changes to these records need to be performed within the same
 * transaction in order to prevent an incomplete menu configuration
 * from being stored in the database.
 */

public class JdbcMenuItemRepository implements MenuItemRepository {

    private final MenuCategoryRepository categories = new JdbcMenuCategoryRepository();

    private final CustomisationOptionRepository options = new JdbcCustomisationOptionRepository();


    // -------- Load All Menu Items --------

    /*
     * Reconstruct all menu items before associating them with their
     * customisation options, combo groups and combo choices.
     *
     * We need to reconstruct the menu items first since the choices
     * belonging to a combo group reference other menu items.
     */

    private List<MenuItem> loadAll() {

        // Associate each category ID with its corresponding category
        // object to avoid repeatedly retrieving individual categories
        // from the database.

        Map<Integer, MenuCategory> categoryMap = new HashMap<>();

        for (MenuCategory c : categories.findAll()) {

            categoryMap.put(c.getCategoryId(), c);
        }


        // Associate each customisation option ID with its
        // corresponding customisation option object.

        Map<Integer, CustomisationOption> optionMap = new HashMap<>();

        for (CustomisationOption o : options.findAll()) {

            optionMap.put(o.getOptionId(), o);
        }


        // Reconstruct the basic menu item objects and associate
        // each menu item with its respective category.
        //
        // LinkedHashMap allows us to retain the order in which
        // the menu items were retrieved from the database.

        Map<Integer, MenuItem> items = new LinkedHashMap<>();

        for (MenuItem item : JdbcSupport.query(

                "SELECT menu_item_id, name, description, price, " +
                        "category_id, available, combo " +
                        "FROM menu_item ORDER BY menu_item_id",

                r -> new MenuItem(
                        r.getInt("menu_item_id"),
                        r.getString("name"),
                        r.getString("description"),
                        r.getBigDecimal("price"),
                        categoryMap.get(r.getInt("category_id")),
                        r.getBoolean("available"),
                        r.getBoolean("combo")
                )
        )) {

            items.put(item.getMenuItemId(), item);
        }


        // Retrieve the associations between menu items and
        // customisation options and attach each option to its
        // corresponding menu item.

        JdbcSupport.query(

                "SELECT menu_item_id, option_id " +
                        "FROM menu_item_customisation",

                r -> {

                    items.get(r.getInt("menu_item_id"))
                            .addCustomisation(
                                    optionMap.get(r.getInt("option_id")));

                    return true;
                }
        );


        // Reconstruct the combo groups and associate them with
        // their respective menu items.
        //
        // Store each group in a map so that it can be retrieved
        // when reconstructing its combo choices.

        Map<Integer, ComboGroup> groups = new HashMap<>();

        JdbcSupport.query(

                "SELECT group_id, menu_item_id, name FROM combo_group ORDER BY group_id",

                r -> {

                    ComboGroup group = new ComboGroup(
                            r.getInt("group_id"),
                            r.getString("name")
                    );

                    items.get(r.getInt("menu_item_id")).addComboGroup(group);

                    groups.put(group.getGroupId(), group);

                    return true;
                }
        );


        // Reconstruct the choices belonging to each combo group.
        // Use the previously reconstructed menu items and combo
        // groups instead of retrieving them from the database again.

        JdbcSupport.query(

                "SELECT choice_id, group_id, menu_item_id, " +
                        "additional_price FROM combo_choice " +
                        "ORDER BY choice_id",

                r -> {

                    groups.get(r.getInt("group_id"))
                            .addChoice(
                                    new ComboChoice(
                                            r.getInt("choice_id"),
                                            items.get(r.getInt("menu_item_id")),
                                            r.getBigDecimal("additional_price")
                                    )
                            );

                    return true;
                }
        );


        // Return all the reconstructed menu items along with
        // their respective configurations.

        return new ArrayList<>(items.values());
    }


    // -------- Find Menu Items --------

    /*
     * Retrieve the complete menu and filter the reconstructed
     * menu items based on the condition supplied to the method.
     *
     * Predicate allows us to specify different conditions
     * without implementing the retrieval logic separately
     * for each method.
     *
     * The retrieval operations are performed within the same
     * transaction and therefore use the same database connection.
     */

    private List<MenuItem> find(Predicate<MenuItem> filter) {

        return TransactionManager.inTransaction(
                () -> loadAll()
                        .stream()
                        .filter(filter)
                        .toList()
        );
    }


    // -------- Find Menu Item By ID --------

    // Retrieve the menu item associated with the supplied ID.
    // Return an empty Optional if the menu item does not exist.

    @Override
    public Optional<MenuItem> findById(int id) {

        return find(item -> item.getMenuItemId() == id)
                .stream()
                .findFirst();
    }


    // -------- Find All Menu Items --------

    // Retrieve all menu items regardless of their availability.

    @Override
    public List<MenuItem> findAll() {

        return find(item -> true);
    }


    // -------- Find All Available Menu Items --------

    // Retrieve menu items that are available and belong
    // to an active menu category.

    @Override
    public List<MenuItem> findAllAvailable() {

        return find(item -> item.isAvailable()
                && item.getCategory().isActive());
    }


    // -------- Find Menu Items By Category ID --------

    // Retrieve all menu items belonging to the specified category.

    @Override
    public List<MenuItem> findByCategoryId(int id) {

        return find(item ->
                item.getCategory().getCategoryId() == id
        );
    }


    // -------- Exists By ID --------

    // Determine whether a menu item with the supplied ID
    // exists in the database.

    @Override
    public boolean existsById(int id) {

        return JdbcSupport.exists(
                "SELECT 1 FROM menu_item WHERE menu_item_id = ?",
                id
        );
    }


    // -------- Exists By Name --------

    // Determine whether a menu item with the supplied name exists.
    // Ignore leading and trailing spaces when comparing names.

    @Override
    public boolean existsByName(String name) {

        return JdbcSupport.exists(
                "SELECT 1 FROM menu_item WHERE TRIM(name) = ?",
                name.trim()
        );
    }


    // -------- Insert Menu Item --------

    /*
     * Insert a newly created menu item along with its
     * entire configuration.
     *
     * The menu item and its components need to be saved within
     * the same transaction to ensure that all the records
     * are either successfully inserted or rolled back together.
     */

    @Override
    public void insert(MenuItem item) {

        // Ensure that the menu item has a temporary ID.
        JdbcSupport.requireNew(item.getMenuItemId());

        TransactionManager.inTransaction(() -> {

            // Ensure that the category associated with the
            // menu item has already been saved to the database.

            JdbcSupport.requireSaved(item.getCategory().getCategoryId());


            // Insert the basic attributes of the menu item
            // and retrieve the permanent ID generated by MySQL.

            int id = JdbcSupport.insert(

                    "INSERT INTO menu_item " +
                            "(name, description, price, category_id, " +
                            "available, combo) VALUES (?, ?, ?, ?, ?, ?)",

                    item.getName().trim(),
                    item.getDescription(),
                    item.getPrice(),
                    item.getCategory().getCategoryId(),
                    item.isAvailable(),
                    item.isCombo()
            );


            // Save the configuration using the generated ID.
            // The model object still retains its temporary ID
            // until the transaction has been committed.

            saveConfiguration(item, id);


            // Replace the temporary ID only after the
            // successful completion of the transaction.

            TransactionManager.afterCommit(() -> item.assignGeneratedId(id));
        });
    }


    // -------- Update Menu Item --------

    /*
     * Save changes to an existing menu item along with
     * any changes made to its configuration.
     *
     * Retain the permanent IDs of existing records to
     * prevent invalidating references to those records.
     */

    @Override
    public void update(MenuItem item) {

        // Ensure that the menu item has a permanent ID.
        JdbcSupport.requireSaved(item.getMenuItemId());

        TransactionManager.inTransaction(() -> {

            int id = item.getMenuItemId();

            JdbcSupport.requireSaved(item.getCategory().getCategoryId());


            // Retrieve the currently stored type of the menu item.
            //
            // FOR UPDATE locks the retrieved record until the
            // transaction is completed to prevent another transaction
            // from modifying it while its configuration is being saved.

            boolean combo = JdbcSupport.one(

                    "SELECT combo FROM menu_item " +
                            "WHERE menu_item_id = ? FOR UPDATE",

                    r -> r.getBoolean(1),

                    id

            ).orElseThrow(
                    () -> new RepositoryException("Menu item not found")
            );


            // Prevent changing the type of an existing menu item
            // since doing so could invalidate its configuration.

            if (combo != item.isCombo()) {

                throw new RepositoryException(
                        "Menu item type cannot change"
                );
            }


            // Update the basic attributes of the menu item
            // without modifying its ID or type.

            JdbcSupport.update(

                    "UPDATE menu_item SET name = ?, description = ?, " +
                            "price = ?, category_id = ?, available = ? " +
                            "WHERE menu_item_id = ?",

                    item.getName().trim(),
                    item.getDescription(),
                    item.getPrice(),
                    item.getCategory().getCategoryId(),
                    item.isAvailable(),
                    id
            );


            // Save the updated configuration of the menu item.
            saveConfiguration(item, id);
        });
    }


    // -------- Update Availability --------

    /*
     * Change the availability of a menu item without
     * having to save its entire configuration again.
     */

    @Override
    public void updateAvailability(int id, boolean available) {

        TransactionManager.inTransaction(() -> {

            if (JdbcSupport.update(

                    "UPDATE menu_item SET available = ? " +
                            "WHERE menu_item_id = ?",

                    available,
                    id

            ) == 0 && !existsById(id)) {

                throw new RepositoryException("Menu item not found");
            }
        });
    }


    // -------- Save Menu Item Configuration --------

    /*
     * Save the customisation options and combo groups
     * associated with the supplied menu item.
     *
     * The customisation associations can be deleted and recreated
     * since they do not have independent IDs.
     *
     * However, existing combo groups need to retain their IDs
     * since they may be referenced by previously placed orders.
     */

    private void saveConfiguration(MenuItem item, int id) {

        // Remove the existing associations between the menu
        // item and its customisation options.

        JdbcSupport.update("DELETE FROM menu_item_customisation " +
                        "WHERE menu_item_id = ?", id);


        // Recreate the associations based on the customisation
        // options currently belonging to the menu item.

        for (CustomisationOption option : item.getCustomisations()) {

            JdbcSupport.requireSaved(option.getOptionId());

            JdbcSupport.update("INSERT INTO menu_item_customisation " +
                            "(menu_item_id, option_id) VALUES (?, ?)", id, option.getOptionId());
        }


        // Retrieve the IDs of all the combo groups currently
        // associated with the menu item in the database.

        Set<Integer> oldGroups = new HashSet<>(JdbcSupport.query(
                "SELECT group_id FROM combo_group " +
                                "WHERE menu_item_id = ?",

                        r -> r.getInt(1), id
                )
        );


        // Keep track of the existing combo groups that are
        // still present in the supplied configuration.

        Set<Integer> kept = new HashSet<>();


        for (ComboGroup group : item.getComboGroups()) {

            int groupId = group.getGroupId();


            // A positive ID represents an existing combo group.
            //
            // Ensure that the group belongs to the supplied menu
            // item and that the same group ID has not been
            // included multiple times in its configuration.

            if (groupId > 0 &&
                    (!oldGroups.contains(groupId) || !kept.add(groupId))) {

                throw new RepositoryException("Combo group does not belong to " +
                        "this item or is duplicated"
                );
            }
        }


        // Remove the groups that are no longer part of the
        // menu item's configuration.
        //
        // The foreign key constraints in our database prevent
        // the deletion of groups referenced by historical orders.

        for (int old : oldGroups) {

            if (!kept.contains(old)) {

                JdbcSupport.update("DELETE FROM combo_group " +
                                "WHERE group_id = ? AND menu_item_id = ?", old, id);
            }
        }


        // Insert newly created combo groups and update
        // the groups that already exist in the database.

        for (ComboGroup group : item.getComboGroups()) {

            int groupId = group.getGroupId();


            // A negative ID indicates that the group has
            // not yet been saved to the database.

            if (groupId < 0) {

                int generated = JdbcSupport.insert("INSERT INTO combo_group " +
                                "(menu_item_id, name) VALUES (?, ?)", id, group.getName()
                );


                // Replace the temporary ID of the group only
                // after the transaction has been committed.
                TransactionManager.afterCommit(() -> group.assignGeneratedId(generated));


                // Use the generated ID to save the choices belonging
                // to this group since the model object will retain
                // its temporary ID until the transaction commits.
                groupId = generated;

            } else {

                // Update the name of the existing combo group
                // without modifying its permanent ID.
                JdbcSupport.update("UPDATE combo_group SET name = ? " +
                                "WHERE group_id = ?", group.getName(), groupId);
            }


            // Save the choices belonging to the combo group.
            saveChoices(group, groupId);
        }
    }


    // -------- Save Combo Choices --------

    /*
     * Compare the choices currently associated with the supplied
     * combo group with the choices stored in the database.
     *
     * Remove choices that are no longer part of the configuration,
     * insert newly created choices and update the additional prices
     * of existing choices without modifying their permanent IDs.
     */

    private void saveChoices(ComboGroup group, int groupId) {

        // Associate the IDs of existing combo choices with
        // the IDs of their respective menu items.

        Map<Integer, Integer> old = new HashMap<>();

        JdbcSupport.query("SELECT choice_id, menu_item_id FROM combo_choice " +
                        "WHERE group_id = ?",
                r -> {
            old.put(r.getInt(1), r.getInt(2));

                    return true;
                },

                groupId
        );


        // Keep track of the existing choices that are still
        // present in the supplied configuration.

        Set<Integer> kept = new HashSet<>();


        for (ComboChoice choice : group.getChoices()) {

            int id = choice.getChoiceId();


            // Ensure that the menu item associated with the
            // choice has already been saved to the database.

            JdbcSupport.requireSaved(choice.getMenuItem().getMenuItemId());


            // Ensure that an existing choice belongs to the supplied
            // combo group, references its original menu item and has
            // not been included multiple times in the configuration.

            if (id > 0 && (!Objects.equals(old.get(id), choice.getMenuItem().getMenuItemId())
                    || !kept.add(id))) {

                throw new RepositoryException("Invalid existing combo choice");
            }
        }


        /*
         * Remove choices that are no longer part of the configuration
         * before inserting newly created choices.
         *
         * This prevents conflicts with the unique constraint that
         * prevents the same menu item from being associated with
         * a combo group more than once.
         */

        for (int id : old.keySet()) {

            if (!kept.contains(id)) {

                JdbcSupport.update("DELETE FROM combo_choice " +
                                "WHERE choice_id = ? AND group_id = ?", id, groupId);
            }
        }


        // Insert new combo choices and update existing ones.

        for (ComboChoice choice : group.getChoices()) {

            if (choice.getChoiceId() < 0) {

                // Insert the newly created choice and retrieve
                // the permanent ID generated by MySQL.

                int id = JdbcSupport.insert(
                        "INSERT INTO combo_choice " +
                                "(group_id, menu_item_id, additional_price) " +
                                "VALUES (?, ?, ?)", groupId,
                        choice.getMenuItem().getMenuItemId(),
                        choice.getAdditionalPrice()
                );


                // Assign the generated ID after the successful
                // completion of the transaction.

                TransactionManager.afterCommit(() -> choice.assignGeneratedId(id));

            } else {

                // Update the additional price of the existing
                // choice without modifying its permanent ID
                // or associated menu item.

                JdbcSupport.update("UPDATE combo_choice SET additional_price = ? " +
                                "WHERE choice_id = ? AND group_id = ?",
                        choice.getAdditionalPrice(),
                        choice.getChoiceId(),
                        groupId
                );
            }
        }
    }
}