package com.roms.model;

import com.roms.enums.UserRole;

public class User {
    private int userId;
    private String username;
    private String passwordHash;
    private String fullName;
    private UserRole role;
    private boolean active;

    // Create a new user with a temporary ID.
    public User(String username, String passwordHash, String fullName, UserRole role,
                boolean active) {

        this(TemporaryIds.next(), username, passwordHash,
                fullName, role, active);
    }

    // Constructor also used to reconstruct existing users.
    public User(int userId, String username, String passwordHash, String fullName,
                UserRole role, boolean active) {

        validateText(username, "Username");
        validateText(passwordHash, "Password hash");
        validateText(fullName, "Full name");
        validateRole(role);

        if (userId == 0) {
            throw new IllegalArgumentException("ID cannot be zero");
        }

        this.userId = userId;
        this.username = username;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.role = role;
        this.active = active;
    }

    // Replace the temporary ID with the permanent database ID.
    public void assignGeneratedId(int generatedId) {

        if (userId >= 0 || generatedId <= 0) {
            throw new IllegalStateException("Only a new object can receive a " +
                    "positive generated ID");
        }

        this.userId = generatedId;
    }

    private void validateText(String value, String fieldName) {

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " cannot be null or blank");
        }
    }

    private void validateRole(UserRole role) {

        if (role == null) {
            throw new IllegalArgumentException("User role cannot be null");
        }
    }

    public int getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        validateText(username, "Username");
        this.username = username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        validateText(passwordHash, "Password hash");
        this.passwordHash = passwordHash;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        validateText(fullName, "Full name");
        this.fullName = fullName;
    }

    public UserRole getRole() {
        return role;
    }

    public void setRole(UserRole role) {
        validateRole(role);
        this.role = role;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
