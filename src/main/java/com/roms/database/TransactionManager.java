package com.roms.database;

import com.roms.repository.RepositoryException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/*
 * The purpose of this class is to manage database transactions
 * throughout our application.
 *
 * Certain operations within our system require changes to be made
 * to multiple records in the database.
 *
 * For example, when opening a new customer visit, we need to insert
 * a new visit into the database and change the status of the restaurant
 * table associated with that visit to OCCUPIED.
 *
 * If either of these operations fails, we need to undo the changes
 * made by the other operation in order to prevent inconsistencies
 * within the database.
 *
 * This is achieved by allowing all repository operations belonging
 * to the same transaction to use the same database connection.
 * The changes are only committed once all the operations belonging
 * to that transaction have been successfully performed.
 *
 */

public final class TransactionManager {

    // Prevent the creation of objects of this class since all
    // of its methods are static.
    private TransactionManager() {
    }

    /*
     * ThreadLocal allows each thread within our application to
     * maintain its own transaction context.
     *
     * We chose to use ThreadLocal instead of a regular static
     * Context attribute in order to prevent multiple threads from
     * accessing and making changes to the same transaction.
     */
    private static final ThreadLocal<Context> CURRENT = new ThreadLocal<>();


    // -------- Transaction Context --------

    /*
     * Represents an ongoing database transaction.
     *
     * Contains the database connection being used by the transaction,
     * the operations to be performed after a successful commit and
     * whether the transaction needs to be rolled back.
     */

    private static final class Context {

        // Connection used by all repository operations belonging
        // to this transaction.
        final Connection connection;

        // Stores operations that are to be performed only after
        // the transaction has been successfully committed.
        final List<Runnable> afterCommit = new ArrayList<>();

        // Determines whether the transaction needs to be rolled
        // back due to the failure of one of its operations.
        boolean rollbackOnly;

        Context(Connection connection) {
            this.connection = connection;
        }
    }


    // -------- SQL Work Interface --------

    /*
     * Represents an operation that needs access to the database
     * in order to be performed.
     *
     * The operation receives a database connection and returns
     * a value of type T depending on the operation being performed.
     *
     * We created our own functional interface in order to allow
     * these operations to throw SQLException.
     */

    @FunctionalInterface
    public interface SqlWork<T> {

        T execute(Connection connection) throws SQLException;
    }


    // -------- Perform Transaction --------

    /*
     * Perform the supplied operation as part of a database transaction.
     *
     * Supplier<T> allows us to pass an operation that does not
     * receive any arguments but returns a value of type T.
     *
     * If a transaction already exists on the current thread,
     * the operation will be performed as part of that transaction
     * instead of establishing another database connection.
     */

    public static <T> T inTransaction(Supplier<T> work) {

        // Determine whether a transaction already exists
        // on the current thread.
        Context existing = CURRENT.get();

        if (existing != null) {

            try {

                // Perform the operation as part of the existing transaction.
                return work.get();

            } catch (RuntimeException | Error e) {

                // Ensure that the existing transaction is rolled
                // back even if the exception is handled elsewhere.
                existing.rollbackOnly = true;

                throw e;
            }
        }

        // Establish a new database connection if no transaction
        // exists on the current thread.
        try (Connection connection = DatabaseConnection.getConnection()) {

            // Prevent changes from being automatically committed
            // after the execution of each SQL statement.
            connection.setAutoCommit(false);

            // Create a context for the new transaction and associate it
            // with the current thread.
            Context context = new Context(connection);
            CURRENT.set(context);

            // Stores the value returned by the operation.
            T result;

            try {

                // Perform the operation supplied to the method.
                result = work.get();

                // Prevent the transaction from being committed if any of its
                // operations have failed and marked the transaction for rollback.
                if (context.rollbackOnly) {
                    throw new RepositoryException("Transaction marked for rollback");
                }

                // Commit all the changes made to the database during the transaction.
                connection.commit();

            } catch (SQLException | RuntimeException | Error e) {

                // Undo the uncommitted changes made to the database
                // if an exception occurs during the transaction.
                try {
                    connection.rollback();

                } catch (SQLException rollbackError) {

                    // Preserve the exception that occurred during
                    // rollback without losing the original exception
                    // responsible for the failure of the transaction.
                    e.addSuppressed(rollbackError);
                }

                // Wrap SQLExceptions inside RepositoryException
                // to prevent JDBC-specific exceptions from being
                // directly exposed to our service layer.
                if (e instanceof SQLException) {
                    throw new RepositoryException("Transaction failed", e);
                }

                throw e;

            } finally {

                // Remove the transaction context from the current thread regardless
                // of whether the transaction was successfully committed or rolled back.
                CURRENT.remove();
            }

            /*
             * Perform all the operations that were registered to
             * be performed after a successful commit.
             *
             * For example, the temporary ID of a newly created
             * MenuItem should only be replaced with the permanent
             * ID generated by MySQL once we have made sure that
             * the transaction has been successfully committed.
             */
            for (Runnable action : context.afterCommit) {
                action.run();
            }

            return result;

        } catch (SQLException e) {

            // Handle SQLExceptions that may occur while establishing,
            // configuring or closing the database connection.
            throw new RepositoryException("Database connection or transaction failed", e);
        }
    }


    // -------- Perform Transaction Without Return Value --------

    /*
     * Overloaded version of inTransaction() used when performing
     * operations that do not need to return a value.
     *
     * Runnable represents an operation that does not receive
     * any arguments or return a value.
     *
     * Instead of implementing the transaction management logic
     * again, we perform the supplied operation using our original
     * inTransaction() method and return null.
     */

    public static void inTransaction(Runnable work) {

        inTransaction(() -> {

            work.run();

            return null;
        });
    }


    // -------- Obtain Database Connection --------

    /*
     * Provides a database connection to the supplied operation.
     *
     * If the operation is being performed as part of an existing
     * transaction, we need to use the connection associated with
     * that transaction.
     *
     * Otherwise, a new connection is established for the operation
     * and is closed once the operation has been performed.
     */

    public static <T> T withConnection(SqlWork<T> work) {

        // Retrieve the transaction context associated with
        // the current thread.
        Context context = CURRENT.get();

        if (context != null) {

            try {

                // Perform the operation using the database
                // connection associated with the existing transaction.
                return work.execute(context.connection);

            } catch (SQLException e) {

                // Ensure that the entire transaction is rolled
                // back if the database operation fails.
                context.rollbackOnly = true;

                throw new RepositoryException(
                        "Database operation failed", e);

            } catch (RuntimeException | Error e) {

                // The transaction must also be rolled back if
                // the operation fails due to a non-SQL exception.
                context.rollbackOnly = true;

                throw e;
            }
        }

        // Establish a separate database connection if the operation
        // does not belong to an existing transaction.
        try (Connection connection =
                     DatabaseConnection.getConnection()) {

            return work.execute(connection);

        } catch (SQLException e) {

            throw new RepositoryException(
                    "Database operation failed", e);
        }
    }


    // -------- Register Operations To Perform After Commit --------

    /*
     * Allows us to register operations that should only be
     * performed after the successful completion of a transaction.
     *
     * An example of this would be replacing the temporary ID
     * of a model object with the permanent ID generated by MySQL.
     *
     * If the transaction fails and the insertion is rolled back,
     * the object should retain its temporary ID since its
     * corresponding record does not exist in the database.
     */

    public static void afterCommit(Runnable action) {

        Context context = CURRENT.get();

        // Prevent the registration of operations when there
        // is no active transaction.
        if (context == null) {
            throw new IllegalStateException("No active transaction");
        }

        // Add the operation to the list without performing it.
        // The operation will be performed after a successful commit.
        context.afterCommit.add(action);
    }
}