package com.roms.repository;

/*
 * This class handles exceptions related to database operations.
 *
 * Instead of handling or declaring SQLException within the service since it is a checked exception
 * layer, we wrap these exceptions to avoid making the service layer dependent on JDBC-specific exceptions
 * inside our RepositoryException class.
 * By extending RuntimeException, we make RepositoryException an unchecked exception,
 * so that we are not required to catch or explicitly declare it whenever a method throws it.
 *
 * Using a distinct class for repository exceptions additionally enables distinguishing errors associated with
 * validation errors, database operations, and other exceptions that can occur in our application.
 *
 */

public class RepositoryException extends RuntimeException {

    // This constructor is used when we encounter a problem related to a
    // database operation that is not caused by another exception.
    public RepositoryException(String message) {

        // Passes the error message to the parent class.
        super(message);
    }

    // This constructor is used when the failure of a database operation
    // is caused by an existing exception, such as SQLException.
    public RepositoryException(String message, Throwable cause) {

        // Passes both the error message and the original exception to
        // the parent class, which allows us to keep information about
        // the original cause of the failure for debugging purposes.
        super(message, cause);
    }
}
