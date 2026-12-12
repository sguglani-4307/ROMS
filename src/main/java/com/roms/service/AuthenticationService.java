package com.roms.service;

import com.roms.database.TransactionManager;
import com.roms.enums.UserRole;
import com.roms.model.User;
import com.roms.repository.UserRepository;
import com.roms.security.PasswordHasher;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
/*
 * The purpose of this class is to authenticate users and manage
 * the user accounts contained within our application.
 *
 * A user must supply valid credentials and have an active
 * account in order to gain access to the application.
 *
 * Once a user has been authenticated, we retain their permanent
 * ID so that their account can be retrieved when determining
 * whether they are permitted to perform certain operations.
 *
 * Operations involving the creation and management of employee
 * accounts are restricted to users with the MANAGER role.
 *
 * Passwords are hashed before being stored in the database
 * and the stored password hashes are not exposed to the frontend.
 */
public class AuthenticationService {
    private final UserRepository userRepository;
    // Stores the ID of the currently authenticated user.
    // A null value indicates that no user is currently logged in.
    private Integer currentUserId;
    private static final int MIN_PASSWORD_LENGTH = 12;
    private static final int MAX_PASSWORD_LENGTH = 128;

    public AuthenticationService(UserRepository userRepository) {
        this.userRepository = Objects.requireNonNull(userRepository);
        this.currentUserId = null;
    }
    // User Profile
    /*
     * Contains the information associated with a user account
     * that may be required by the presentation layer.
     *
     * We use a separate record to prevent the password hash
     * contained within the User model from being unnecessarily
     * exposed to the frontend.
     */
    public record UserProfile(int userId, String username, String fullName, UserRole role, boolean active) {}
    // Convert a User object into its corresponding UserProfile.
    private UserProfile toProfile(User user) {
        return new UserProfile(
                user.getUserId(), user.getUsername(), user.getFullName(), user.getRole(), user.isActive());
    }
    // Logs in employee and gives profile.
    public UserProfile login(String username, char[] password) {
        // Before attempting authentication, clear the previous session so that a failed login
        // doesn't leave another employee logged in.
        currentUserId = null;
        if (username == null
                || username.isBlank()
                || password == null
                || password.length == 0
                || password.length > MAX_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Invalid username or password");
        }
        User user = userRepository
                .findByUsername(username.trim())
                .orElseThrow(() -> new IllegalArgumentException("Invalid username or password"));
        boolean valid = PasswordHasher.verifyPassword(password, user.getPasswordHash());
        if (!valid || !user.isActive()) {
            throw new IllegalArgumentException("Invalid username or password");
        }
        currentUserId = user.getUserId();
        return toProfile(user);
    }
    // Logs out current employee.
    public void logout() {
        currentUserId = null;
    }
    // Reloads the current employee's account from the database in case their role has changed
    // or their account has been deactivated.
    public Optional<UserProfile> getCurrentUser() {
        if (currentUserId == null) {
            return Optional.empty();
        }
        Optional<User> user = userRepository.findById(currentUserId);
        if (user.isEmpty() || !user.get().isActive()) {
            logout();
            return Optional.empty();
        }
        return Optional.of(toProfile(user.get()));
    }
    // Returns current active employee’s profile, or throws exception.
    public UserProfile requireAuthenticatedUser() {
        return getCurrentUser().orElseThrow(() -> new IllegalStateException("User must be logged in"));
    }
    // Provides the signed-in manager's profile. An exception occurs if the employee does not
    // have the manager role.
    public UserProfile requireManager() {
        UserProfile user = requireAuthenticatedUser();
        if (user.role() != UserRole.MANAGER) {
            throw new IllegalStateException("Manager permissions required");
        }
        return user;
    }
    // Allows operation to proceed if signed in employee has any of the listed roles.
    public UserProfile requireRole(UserRole... allowedRoles) {
        UserProfile user = requireAuthenticatedUser();
        for (UserRole role : allowedRoles) {
            if (user.role() == role) {
                return user;
            }
        }
        throw new IllegalStateException("Insufficient permissions to perform this operation");
    }
    // Retrieve the user associated with the supplied ID
    // and ensure that the account exists.
    private User getUserById(int userId) {
        return userRepository.findById(userId).orElseThrow(() -> new IllegalArgumentException("User does not exist"));
    }
    // Checks if the username is present after trimmed, and check if it fits length of database
    // column.
    private void validateUsername(String username) {
        if (username == null || username.isBlank() || username.trim().length() > 100) {
            throw new IllegalArgumentException("Invalid username");
        }
    }
    // Checks if the employee name is present after trimmed, and check if it fits the length
    // restriction.
    private void validateFullName(String fullName) {
        if (fullName == null || fullName.isBlank() || fullName.trim().length() > 150) {
            throw new IllegalArgumentException("Invalid full name");
        }
    }
    // Checks length of password before being hashed.
    private void validatePassword(char[] password) {
        if (password == null || password.length < MIN_PASSWORD_LENGTH || password.length > MAX_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Password must contain between 12 and 128 characters");
        }
    }
    // Allows a manager to create an active employee account by hashing the supplied password
    // and storing its hash.
    public UserProfile createUser(String username, char[] password, String fullName, UserRole role) {
        requireManager();
        validateUsername(username);
        validateFullName(fullName);
        validatePassword(password);
        if (role == null) {
            throw new IllegalArgumentException("User role cannot be null");
        }
        if (userRepository.existsByUsername(username.trim())) {
            throw new IllegalArgumentException("Username already exists");
        }
        String passwordHash = PasswordHasher.hashPassword(password);
        User user = TransactionManager.inTransaction(() -> {
            // Verify the current user's permissions again
            // before storing the newly created account.
            requireManager();
            User newUser = new User(username.trim(), passwordHash, fullName.trim(), role, true);
            userRepository.insert(newUser);
            return newUser;
        });
        // Construct the profile after the transaction commits
        // so that it contains the generated permanent ID.
        return toProfile(user);
    }
    // For manager role, returns employee profiles without password hashes.
    public List<UserProfile> getAllUsers() {
        requireManager();
        return userRepository.findAll().stream().map(this::toProfile).toList();
    }
    // Lets manager modify employee’s username, full name or role.
    public void updateUser(int userId, String username, String fullName, UserRole role) {
        validateUsername(username);
        validateFullName(fullName);
        if (role == null) {
            throw new IllegalArgumentException("User role cannot be null");
        }
        TransactionManager.inTransaction(() -> {
            UserProfile manager = requireManager();
            User user = getUserById(userId);
            if (manager.userId() == userId && role != UserRole.MANAGER) {
                throw new IllegalStateException("Cannot change your own manager role");
            }
            // Reject the change if the lookup finds another employee using the same username.
            // It is acceptable to find the current employee.
            Optional<User> existing = userRepository.findByUsername(username.trim());
            if (existing.isPresent() && existing.get().getUserId() != userId) {
                throw new IllegalArgumentException("Username already exists");
            }
            user.setUsername(username.trim());
            user.setFullName(fullName.trim());
            user.setRole(role);
            userRepository.update(user);
        });
    }
    // Enables a manager to activate or deactivate an employee's account without removing the
    // record.
    public void setUserActive(int userId, boolean active) {
        TransactionManager.inTransaction(() -> {
            UserProfile manager = requireManager();
            if (manager.userId() == userId && !active) {
                throw new IllegalStateException("Cannot deactivate your own account");
            }
            User user = getUserById(userId);
            user.setActive(active);
            userRepository.update(user);
        });
    }

    // Allows the currently signed-in employee to change their password after verifying their
    // current password.
    public void changePassword(char[] currentPassword, char[] newPassword) {
        validatePassword(newPassword);
        TransactionManager.inTransaction(() -> {
            UserProfile current = requireAuthenticatedUser();
            User user = getUserById(current.userId());
            if (!PasswordHasher.verifyPassword(currentPassword, user.getPasswordHash())) {
                throw new IllegalArgumentException("Current password is incorrect");
            }
            user.setPasswordHash(PasswordHasher.hashPassword(newPassword));
            userRepository.update(user);
        });
    }

    // Lets manager reset password of other employee without providing old password.
    public void resetPassword(int userId, char[] newPassword) {
        requireManager();
        validatePassword(newPassword);
        String passwordHash = PasswordHasher.hashPassword(newPassword);
        TransactionManager.inTransaction(() -> {
            UserProfile manager = requireManager();
            if (manager.userId() == userId) {
                throw new IllegalStateException("Use changePassword to modify your own password");
            }
            User user = getUserById(userId);
            user.setPasswordHash(passwordHash);
            userRepository.update(user);
        });
    }
}
