package com.roms.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class DatabaseConnection {

    // Address of our local MySQL database
    private static final String URL = "jdbc:mysql://localhost:3306/roms";

    // Prevent objects of this utility class from being created
    private DatabaseConnection() {
    }

    // Establish and return a new connection to the database
    public static Connection getConnection() throws SQLException {

        // Retrieve credentials from environment variables instead of storing
        // passwords in our source code
        String username = System.getenv("ROMS_DB_USER");
        String password = System.getenv("ROMS_DB_PASSWORD");

        // Make sure the required credentials have been configured
        if (username == null || username.isBlank()
                || password == null || password.isBlank()) {

            throw new IllegalStateException("Database credentials have not been configured."
            );
        }

        // Establish a connection using the JDBC driver
        return DriverManager.getConnection(URL, username, password);
    }
}