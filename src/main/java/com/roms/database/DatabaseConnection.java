package com.roms.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class DatabaseConnection {

    // Location of our local MySQL database
    private static final String URL = "jdbc:mysql://localhost:3306/roms";

    // Block creation of instances of this class.
    private DatabaseConnection() {}

    // Return a new connection to the database.
    public static Connection getConnection() throws SQLException {

        // Read password and username from environment variables.
        // Do not hardcode password in code.
        String username = System.getenv("ROMS_DB_USER");
        String password = System.getenv("ROMS_DB_PASSWORD");

        // Verify username and password have been set in the environment.
        if (username == null || username.isBlank() || password == null || password.isBlank()) {

            throw new IllegalStateException("Database credentials have not been configured.");
        }

        // Create connection using JDBC driver.
        return DriverManager.getConnection(URL, username, password);
    }
}
