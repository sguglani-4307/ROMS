package com.roms.repository.jdbc;

import com.roms.database.TransactionManager;
import com.roms.model.MenuCategory;
import com.roms.repository.MenuCategoryRepository;
import com.roms.repository.RepositoryException;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;


/*
 * The purpose of this class is to store and retrieve menu categories.
 * Categories are saved independently of their menu items and can be made
 * inactive without removing their records.
 */

public class JdbcMenuCategoryRepository implements MenuCategoryRepository {
    // Store the common SELECT statement so that retrieval methods can reuse it
    // with different conditions.
    private static final String SELECT =
            "SELECT category_id, name, active FROM menu_category";

    // Reconstruct an existing object using its permanent database ID.

    // Reconstruct the model object using the values and permanent ID stored in
    // the database.
    private static MenuCategory map(ResultSet row) throws SQLException {
        return new MenuCategory(
                row.getInt("category_id"),
                row.getString("name"),
                row.getBoolean("active"));
    }


    // Retrieve the object associated with the supplied permanent ID. Return an
    // empty Optional if it does not exist.
    @Override
    public Optional<MenuCategory> findById(int id) {
        return JdbcSupport.one(
                SELECT + " WHERE category_id = ?", JdbcMenuCategoryRepository::map, id
        );
    }


    // Retrieve all records, including inactive or unavailable records where applicable.
    @Override
    public List<MenuCategory> findAll() {
        return JdbcSupport.query(
                SELECT + " ORDER BY category_id", JdbcMenuCategoryRepository::map
        );
    }


    // Determine whether a record with the supplied ID exists.
    @Override
    public boolean existsById(int id) {
        return JdbcSupport.exists("SELECT 1 FROM menu_category WHERE category_id = ?", id);
    }


    // Determine whether a record with the supplied name exists, ignoring
    // leading and trailing spaces through TRIM and trim().
    @Override
    public boolean existsByName(String name) {
        return JdbcSupport.exists(
                "SELECT 1 FROM menu_category WHERE TRIM(name) = ? LIMIT 1", name.trim()
        );
    }

    // Let MySQL generate the ID instead of inserting the temporary ID.

    // Ensure that the object has a temporary ID and save its records within a
    // transaction. Assign the generated permanent ID only after a successful
    // commit.
    @Override
    public void insert(MenuCategory category) {
        JdbcSupport.requireNew(category.getCategoryId());
        TransactionManager.inTransaction(() -> {
            int id = JdbcSupport.insert(
                    "INSERT INTO menu_category (name, active) VALUES (?, ?)",
                    category.getName().trim(),
                    category.isActive());

            // Register the permanent ID assignment without performing it until
            // the transaction commits.
            TransactionManager.afterCommit(() -> category.assignGeneratedId(id));
        });
    }

    // Save changes to an existing record without changing its ID.

    // Save changes to the existing record without replacing its permanent ID.
    // Perform related changes within the same transaction.
    @Override
    public void update(MenuCategory category) {
        JdbcSupport.requireSaved(category.getCategoryId());
        TransactionManager.inTransaction(() -> {
            int count = JdbcSupport.update(
                    "UPDATE menu_category SET name = ?, active = ? WHERE category_id = ?",
                    category.getName().trim(),
                    category.isActive(),
                    category.getCategoryId()
            );

            // An update affecting no rows may mean that the values were
            // unchanged. Check whether the record exists before reporting a
            // failure.
            if (count == 0 && !existsById(category.getCategoryId())) {
                throw new RepositoryException("Record not found");
            }
        });
    }
}
