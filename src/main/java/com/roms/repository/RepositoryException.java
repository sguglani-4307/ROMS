package com.roms.repository;

/*
 * The purpose of this class is to handle exceptions related
 * to database operations.
 *
 * Since SQLException is a checked exception, we would
 * otherwise have to handle or declare it within the service
 * layer. To avoid making the service layer dependent on
 * JDBC-specific exceptions, we wrap these exceptions
 * within our RepositoryException class.
 *
 * By extending RuntimeException, we make RepositoryException
 * an unchecked exception, which means that we are not
 * required to explicitly declare or catch it whenever
 * a method throws it.
 *
 * Having a separate class for repository exceptions also
 * allows us to differentiate between errors related to
 * database operations, validation errors and other
 * exceptions that may occur within our application.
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