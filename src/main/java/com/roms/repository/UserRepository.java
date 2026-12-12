package com.roms.repository;

import com.roms.model.User;
import java.util.List;
import java.util.Optional;

/*
 * The purpose of this interface is to define the operations
 * required to store and retrieve user accounts.
 *
 * Users can be retrieved using their permanent IDs or usernames.
 * Retrieving users by username allows the authentication service
 * to obtain the user account associated with a login attempt.
 *
 * Instead of permanently removing user accounts from the
 * database, we can deactivate them by modifying their active status.
 */

public interface UserRepository {

    // Retrieve the user associated with the supplied ID.
    Optional<User> findById(int userId);

    // Retrieve the user associated with the supplied username.
    Optional<User> findByUsername(String username);

    // Retrieve all users regardless of their active status.
    List<User> findAll();

    // Determine whether a user with the supplied ID exists.
    boolean existsById(int userId);

    // Determine whether the supplied username is already in use.
    boolean existsByUsername(String username);

    // Store a newly created user account.
    void insert(User user);

    // Save changes made to an existing user account.
    void update(User user);

}