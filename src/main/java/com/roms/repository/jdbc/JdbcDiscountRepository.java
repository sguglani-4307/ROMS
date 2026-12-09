package com.roms.repository.jdbc;

import com.roms.database.TransactionManager;
import com.roms.model.Discount;
import com.roms.repository.DiscountRepository;
import com.roms.repository.RepositoryException;
import com.roms.enums.DiscountType;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;


/*
 * The purpose of this class is to store and retrieve the discounts that
 * can be applied to customer visits. The type of discount is converted
 * between its database representation and the DiscountType enum.
 */

public class JdbcDiscountRepository implements DiscountRepository {
    // Store the common SELECT statement so that retrieval methods can reuse it
    // with different conditions.
    private static final String SELECT =
            "SELECT discount_id, name, type, value, active FROM discount";

    // Reconstruct an existing object using its permanent database ID.

    // Reconstruct the model object using the values and permanent ID stored in
    // the database.
    private static Discount map(ResultSet row) throws SQLException {
        return new Discount(
                row.getInt("discount_id"),
                row.getString("name"),
                DiscountType.valueOf(row.getString("type")),
                row.getBigDecimal("value"),
                row.getBoolean("active"));
    }


    // Retrieve the object associated with the supplied permanent ID. Return an
    // empty Optional if it does not exist.
    @Override
    public Optional<Discount> findById(int id) {
        return JdbcSupport.one(SELECT + " WHERE discount_id = ?",
                JdbcDiscountRepository::map, id);
    }


    // Retrieve all records, including inactive or unavailable records where
    // applicable.
    @Override
    public List<Discount> findAll() {
        return JdbcSupport.query(SELECT + " ORDER BY discount_id",
                JdbcDiscountRepository::map);
    }


    // Determine whether a record with the supplied ID exists.
    @Override
    public boolean existsById(int id) {
        return JdbcSupport.exists("SELECT 1 FROM discount WHERE discount_id = ?", id);
    }


    // Retrieve only discounts that are currently active.
    @Override
    public List<Discount> findAllActive() {
        return JdbcSupport.query(SELECT + " WHERE active = 1 ORDER BY discount_id",
                JdbcDiscountRepository::map);
    }


    // Determine whether a record with the supplied name exists, ignoring
    // leading and trailing spaces through TRIM and trim().
    @Override
    public boolean existsByName(String name) {
        return JdbcSupport.exists("SELECT 1 FROM discount WHERE TRIM(name) = ? LIMIT 1",
                name.trim());
    }

    // Let MySQL generate the ID instead of inserting the temporary ID.

    // Ensure that the object has a temporary ID and save its records within a
    // transaction. Assign the generated permanent ID only after a successful
    // commit.
    @Override
    public void insert(Discount discount) {
        JdbcSupport.requireNew(discount.getDiscountId());
        TransactionManager.inTransaction(() -> {
            int id = JdbcSupport.insert(
                    "INSERT INTO discount (name, type, value, active) VALUES (?, ?, ?, ?)",
                    discount.getName().trim(),
                    discount.getType().name(),
                    discount.getValue(),
                    discount.isActive()
            );

            // Register the permanent ID assignment without performing it until
            // the transaction commits.
            TransactionManager.afterCommit(() -> discount.assignGeneratedId(id));
        });
    }

    // Save changes to an existing record without changing its ID.

    // Save changes to the existing record without replacing its permanent ID.
    // Perform related changes within the same transaction.
    @Override
    public void update(Discount discount) {
        JdbcSupport.requireSaved(discount.getDiscountId());
        TransactionManager.inTransaction(() -> {
            int count = JdbcSupport.update(
                    "UPDATE discount SET name = ?, type = ?, value = ?, active = ? " +
                            "WHERE discount_id = ?",
                    discount.getName().trim(),
                    discount.getType().name(),
                    discount.getValue(),
                    discount.isActive(),
                    discount.getDiscountId()
            );

            // An update affecting no rows may mean that the values were
            // unchanged. Check whether the record exists before reporting a
            // failure.
            if (count == 0 && !existsById(discount.getDiscountId())) {
                throw new RepositoryException("Record not found");
            }
        });
    }
}
