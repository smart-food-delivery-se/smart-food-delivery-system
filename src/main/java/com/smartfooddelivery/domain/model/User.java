package com.smartfooddelivery.domain.model;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import java.util.regex.Pattern;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Common identity and password verification for customer and manager users.
 * Stored credentials are never exposed through an accessor.
 */
public abstract class User {

    /** Team-approved PBKDF2 algorithm. */
    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";

    /** Team-approved number of derivation iterations. */
    private static final int ITERATIONS = 600_000;

    /** Number of random bytes in each password's salt. */
    private static final int SALT_BYTES = 16;

    /** Shared thread-safe generator; each password still receives a fresh salt. */
    private static final SecureRandom SALT_RANDOM = new SecureRandom();

    /** Length of the derived key in bits. */
    private static final int HASH_BITS = 256;

    /** Algorithm and iteration prefix in the stored representation. */
    private static final String HASH_PREFIX = "pbkdf2-sha256$" + ITERATIONS + "$";

    /** Exact unpadded URL-safe representation, before canonical decoding checks. */
    private static final Pattern STORED_HASH_PATTERN = Pattern.compile(
            Pattern.quote(HASH_PREFIX) + "[A-Za-z0-9_-]{22}\\$[A-Za-z0-9_-]{43}");

    /** Stable user identifier supplied by the caller. */
    private final UUID id;

    /** Required display name, preserved as supplied. */
    private final String fullName;

    /** Required email identifier, preserved as supplied. */
    private final String email;

    /** Canonically encoded salt and derived key; never a plaintext password. */
    private final String passwordHash;

    /**
     * Initializes the shared state of a user subtype from an existing hash.
     *
     * @param id non-null user identifier
     * @param fullName nonblank display name
     * @param email nonblank email identifier
     * @param passwordHash hash in the team-approved format
     * @throws IllegalArgumentException if any argument is missing or the hash is malformed
     */
    protected User(UUID id, String fullName, String email, String passwordHash) {
        if (id == null) {
            throw new IllegalArgumentException("User id must not be null.");
        }
        requireNonBlank(fullName, "Full name");
        requireNonBlank(email, "Email");
        validateStoredHash(passwordHash);
        this.id = id;
        this.fullName = fullName;
        this.email = email;
        this.passwordHash = passwordHash;
    }

    /**
     * Returns the stable user identifier.
     *
     * @return user identifier
     */
    public UUID getId() {
        return id;
    }

    /**
     * Returns the user's display name.
     *
     * @return full name
     */
    public String getFullName() {
        return fullName;
    }

    /**
     * Returns the user's email identifier.
     *
     * @return email
     */
    public String getEmail() {
        return email;
    }

    /**
     * Creates a stored password hash with a fresh cryptographically random salt.
     * Password characters are used exactly as supplied, without trimming.
     *
     * @param password nonblank plaintext password, used only during derivation
     * @return the team-approved encoded password hash
     * @throws IllegalArgumentException if the password is null or blank
     * @throws IllegalStateException if the configured algorithm is unavailable
     */
    public static String hashPassword(String password) {
        requireNonBlank(password, "Password");
        byte[] salt = new byte[SALT_BYTES];
        SALT_RANDOM.nextBytes(salt);
        byte[] derivedKey = deriveKey(password, salt);
        try {
            Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
            return HASH_PREFIX + encoder.encodeToString(salt) + "$"
                    + encoder.encodeToString(derivedKey);
        } finally {
            Arrays.fill(derivedKey, (byte) 0);
        }
    }

    /**
     * Verifies a candidate using the stored salt and constant-time key comparison.
     *
     * @param candidate plaintext candidate, used only during derivation
     * @return whether the password matches; false for null or blank candidates
     * @throws IllegalStateException if the configured algorithm is unavailable
     */
    public boolean matchesPassword(String candidate) {
        if (candidate == null || candidate.isBlank()) {
            return false;
        }
        String[] parts = passwordHash.split("\\$", -1);
        Base64.Decoder decoder = Base64.getUrlDecoder();
        byte[] salt = decoder.decode(parts[2]);
        byte[] expectedKey = decoder.decode(parts[3]);
        byte[] candidateKey = null;
        try {
            candidateKey = deriveKey(candidate, salt);
            return MessageDigest.isEqual(expectedKey, candidateKey);
        } finally {
            Arrays.fill(expectedKey, (byte) 0);
            if (candidateKey != null) {
                Arrays.fill(candidateKey, (byte) 0);
            }
        }
    }

    /**
     * Enforces required text without introducing normalization rules.
     *
     * @param value text to validate
     * @param fieldName non-sensitive field label for an error message
     * @throws IllegalArgumentException if the value is null or blank
     */
    private static void requireNonBlank(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be null or blank.");
        }
    }

    /**
     * Rejects unsupported algorithms, iteration counts, lengths and encodings.
     * Re-encoding also rejects noncanonical Base64 trailing bits.
     *
     * @param storedHash encoded credential to validate
     * @throws IllegalArgumentException if the credential is malformed
     */
    private static void validateStoredHash(String storedHash) {
        if (storedHash == null || !STORED_HASH_PATTERN.matcher(storedHash).matches()) {
            throw new IllegalArgumentException("Stored password hash has an invalid format.");
        }
        String[] parts = storedHash.split("\\$", -1);
        Base64.Decoder decoder = Base64.getUrlDecoder();
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        byte[] salt = decoder.decode(parts[2]);
        byte[] key = decoder.decode(parts[3]);
        try {
            if (salt.length != SALT_BYTES || key.length != HASH_BITS / Byte.SIZE
                    || !encoder.encodeToString(salt).equals(parts[2])
                    || !encoder.encodeToString(key).equals(parts[3])) {
                throw new IllegalArgumentException("Stored password hash has an invalid format.");
            }
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    /**
     * Derives a key using the same approved configuration for creation and verification.
     * Temporary password copies are cleared even when derivation fails.
     *
     * @param password plaintext password used only for this operation
     * @param salt salt for the derivation
     * @return derived key bytes, to be cleared by the caller
     * @throws IllegalStateException if the configured algorithm is unavailable
     */
    private static byte[] deriveKey(String password, byte[] salt) {
        char[] characters = password.toCharArray();
        PBEKeySpec specification = new PBEKeySpec(characters, salt, ITERATIONS, HASH_BITS);
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(specification).getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Password hashing is unavailable.", exception);
        } finally {
            specification.clearPassword();
            Arrays.fill(characters, '\0');
        }
    }
}
