package com.roms.repository.jdbc;

import com.roms.database.TransactionManager;
import com.roms.model.CustomisationOption;
import com.roms.repository.CustomisationOptionRepository;
import com.roms.repository.RepositoryException;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;


/*
 * The purpose of this class is to store and retrieve the customisation
 * options that can be associated with menu items. The additional price is
 * stored as a BigDecimal to preserve monetary precision.
 */

public class JdbcCustomisationOptionRepository implements CustomisationOptionRepository {
    // Store the common SELECT statement so that retrieval methods can reuse it
    // with different conditions.
    private static final String SELECT =
            "SELECT option_id, name, additional_price, active FROM customisation_option";


    // Reconstruct the model object using the values and permanent ID stored in
    // the database.
    private static CustomisationOption map(ResultSet row) throws SQLException {
        return new CustomisationOption(
                row.getInt("option_id"),
                row.getString("name"),
                row.getBigDecimal("additional_price"),
                row.getBoolean("active")
        );
    }


    // Retrieve the object associated with the supplied permanent ID. Return an
    // empty Optional if it does not exist.
    @Override
    public Optional<CustomisationOption> findById(int id) {
        return JdbcSupport.one(SELECT + " WHERE option_id = ?",
                JdbcCustomisationOptionRepository::map, id);
    }


    // Retrieve all records, including inactive or unavailable records where
    // applicable.
    @Override
    public List<CustomisationOption> findAll() {
        return JdbcSupport.query(SELECT + " ORDER BY option_id",
                JdbcCustomisationOptionRepository::map);
    }


    // Determine whether a record with the supplied ID exists.
    @Override
    public boolean existsById(int id) {
        return JdbcSupport.exists(
                "SELECT 1 FROM customisation_option WHERE option_id = ?", id
        );
    }


    // Determine whether a record with the supplied name exists, ignoring
    // leading and trailing spaces through TRIM and trim().
    @Override
    public boolean existsByName(String name) {
        return JdbcSupport.exists(
                "SELECT 1 FROM customisation_option WHERE TRIM(name) = ? LIMIT 1",
                name.trim()
        );
    }

    // Let MySQL generate the ID instead of inserting the temporary ID.

    // Ensure that the object has a temporary ID and save its records within a
    // transaction. Assign the generated permanent ID only after a successful
    // commit.
    @Override
    public void insert(CustomisationOption option) {
        JdbcSupport.requireNew(option.getOptionId());
        TransactionManager.inTransaction(() -> {
            int id = JdbcSupport.insert(
                    "INSERT INTO customisation_option " +
                            "(name, additional_price, active) VALUES (?, ?, ?)",
                    option.getName().trim(),
                    option.getAdditionalPrice(),
                    option.isActive()
            );

            // Register the permanent ID assignment without performing it until
            // the transaction commits.
            TransactionManager.afterCommit(() -> option.assignGeneratedId(id));
        });
    }


    // Save changes to the existing record without replacing its permanent ID.
    // Perform related changes within the same transaction.
    @Override
    public void update(CustomisationOption option) {
        JdbcSupport.requireSaved(option.getOptionId());
        TransactionManager.inTransaction(() -> {
            int count = JdbcSupport.update(
                    "UPDATE customisation_option SET name = ?, " +
                            "additional_price = ?, active = ? WHERE option_id = ?",
                    option.getName().trim(),
                    option.getAdditionalPrice(),
                    option.isActive(),
                    option.getOptionId()
            );

            // An update affecting no rows may mean that the values were
            // unchanged. Check whether the record exists before reporting a
            // failure.
            if (count == 0 && !existsById(option.getOptionId())) {
                throw new RepositoryException("Record not found");
            }
        });
    }
}
