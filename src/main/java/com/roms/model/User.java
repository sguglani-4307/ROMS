package com.roms.model;

import com.roms.enums.UserRole;

public class User {
    private final int userId;
    private String username;
    private String passwordHash;
    private String fullName;
    private UserRole role;
    private boolean active;

    public User(int userId, String username, String passwordHash, String fullName,
                UserRole role, boolean active) {

        validateText(username, "Username");
        validateText(passwordHash, "Password hash");
        validateText(fullName, "Full name");
        validateRole(role);

        this.userId = userId;
        this.username = username;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.role = role;
        this.active = active;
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
