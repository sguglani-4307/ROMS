package com.roms.security;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/*
 * The purpose of this class is to generate and verify password
 * hashes so that the original passwords supplied by users do
 * not need to be stored in our database.
 *
 * We use PBKDF2 to make the process of guessing passwords
 * computationally expensive.
 *
 * A randomly generated salt is used for each password so that
 * users with identical passwords do not have identical hashes
 * stored in the database.
 *
 * The iteration count, salt and resulting hash are stored
 * together since these values are required when verifying
 * subsequent login attempts.
 */

public final class PasswordHasher {

    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";

    private static final int ITERATIONS = 600_000;

    private static final int SALT_LENGTH = 16;

    private static final int KEY_LENGTH = 256;

    private static final SecureRandom RANDOM = new SecureRandom();

    // Prevent the creation of objects of this utility class.
    private PasswordHasher() {}

    /*
     * Generate a password hash using a randomly generated salt.
     *
     * The salt and hash are converted into strings using Base64
     * so that they can be stored within the password_hash column
     * of our user table.
     */

    public static String hashPassword(char[] password) {

        if (password == null || password.length == 0) {

            throw new IllegalArgumentException("Password cannot be empty");
        }

        // Generate a random salt for the supplied password.
        byte[] salt = new byte[SALT_LENGTH];
        RANDOM.nextBytes(salt);

        // Generate the hash using the password, salt
        // and specified number of iterations.
        byte[] hash = deriveHash(password, salt, ITERATIONS);

        // Convert the salt and hash into strings that can
        // be stored in the database.
        String encodedSalt = Base64.getEncoder().encodeToString(salt);
        String encodedHash = Base64.getEncoder().encodeToString(hash);

        /*
         * Store the iteration count, salt and hash together.
         *
         * The colon is used to separate these values so that
         * they can be retrieved individually when verifying
         * a password.
         *
         */

        return ITERATIONS + ":" + encodedSalt + ":" + encodedHash;
    }

    /*
     * Determine whether the password supplied by a user
     * corresponds to the password hash stored in the database.
     *
     * We retrieve the original salt and iteration count and
     * use them to generate a hash of the supplied password.
     *
     * The generated hash is then compared with the stored hash.
     */
    public static boolean verifyPassword(char[] password, String storedHash) {

        if (password == null || password.length == 0 || storedHash == null || storedHash.isBlank()) {

            return false;
        }

        try {

            // Separate the iteration count, salt and hash.
            String[] parts = storedHash.split(":", -1);

            // Ensure that the stored hash contains all three required components.
            if (parts.length != 3) {
                return false;
            }

            int iterations = Integer.parseInt(parts[0]);

            // Prevent invalid or excessively large iteration
            // counts from being used during verification.
            if (iterations <= 0 || iterations > 2_000_000) {

                return false;
            }

            // Convert the stored salt and hash back into
            // their original byte array representations.
            byte[] salt = Base64.getDecoder().decode(parts[1]);
            byte[] expectedHash = Base64.getDecoder().decode(parts[2]);

            // Ensure that the salt and hash have the
            // expected lengths.
            if (salt.length != SALT_LENGTH || expectedHash.length != KEY_LENGTH / 8) {

                return false;
            }

            // Generate a hash using the supplied password
            // and the original hashing parameters.
            byte[] actualHash = deriveHash(password, salt, iterations);

            // Compare the generated hash with the stored hash
            // without using a normal string comparison.
            return MessageDigest.isEqual(expectedHash, actualHash);

        } catch (IllegalArgumentException e) {

            // Reject malformed password hashes.

            return false;
        }
    }

    /*
     * Generate the hash of a password using PBKDF2 and the
     * supplied hashing parameters.
     *
     * This method is used both when creating a password hash
     * and when verifying an existing password.
     */
    private static byte[] deriveHash(char[] password, byte[] salt, int iterations) {

        PBEKeySpec specification = new PBEKeySpec(password, salt, iterations, KEY_LENGTH);

        try {

            // Obtain the implementation of the specified
            // password hashing algorithm.
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);

            // Generate and return the resulting hash.
            return factory.generateSecret(specification).getEncoded();

        } catch (GeneralSecurityException e) {

            throw new IllegalStateException("Unable to generate password hash", e);

        } finally {

            // Remove the copy of the original password
            // maintained by the PBEKeySpec object.
            specification.clearPassword();
        }
    }
}
