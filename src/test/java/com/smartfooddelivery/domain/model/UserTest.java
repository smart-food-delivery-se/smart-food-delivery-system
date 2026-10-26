package com.smartfooddelivery.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserTest {

    static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    static final String PASSWORD = "T01 sample password";
    // Independent fixture computed with Python hashlib.pbkdf2_hmac; salt is bytes 0..15.
    static final String VALID_HASH = "pbkdf2-sha256$600000$AAECAwQFBgcICQoLDA0ODw$"
            + "MqveIaQM7TaSspiZyG3r3aNZhwr6IYV9GJ97Rwo68EM";

    @Test
    void shouldInitializeSharedAttributesThroughProtectedConstructor() {
        User user = createUser(ID, "Sample User", "sample@example.test", VALID_HASH);

        assertAll(
                () -> assertEquals(ID, user.getId()),
                () -> assertEquals("Sample User", user.getFullName()),
                () -> assertEquals("sample@example.test", user.getEmail()));
    }

    @Test
    void shouldPreserveDistinctCallerSuppliedIds() {
        UUID otherId = UUID.fromString("00000000-0000-4000-8000-000000000002");

        User first = createUser(ID, "First", "first@example.test", VALID_HASH);
        User second = createUser(otherId, "Second", "second@example.test", VALID_HASH);

        assertAll(
                () -> assertEquals(ID, first.getId()),
                () -> assertEquals(otherId, second.getId()),
                () -> assertNotEquals(first.getId(), second.getId()));
    }

    @Test
    void shouldPreserveNonblankNameAndEmailWithoutNormalization() {
        User user = createUser(ID, "  Sample User  ", "  Sample@Example.test  ", VALID_HASH);

        assertAll(
                () -> assertEquals("  Sample User  ", user.getFullName()),
                () -> assertEquals("  Sample@Example.test  ", user.getEmail()));
    }

    @ParameterizedTest
    @MethodSource("invalidUserArguments")
    void shouldRejectInvalidConstructorArguments(UUID id, String name, String email, String hash) {
        assertThrows(IllegalArgumentException.class, () -> createUser(id, name, email, hash));
    }

    @ParameterizedTest
    @MethodSource("malformedHashes")
    void shouldRejectMalformedStoredHashes(String hash) {
        assertThrows(IllegalArgumentException.class,
                () -> createUser(ID, "Sample User", "sample@example.test", hash));
    }

    @Test
    void shouldRejectMalformedHashWithoutDisclosingItInErrorMessage() {
        String malformedHash = VALID_HASH + "$unexpected-secret";

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> createUser(ID, "Sample User", "sample@example.test", malformedHash));

        assertFalse(exception.getMessage().contains(malformedHash));
    }

    @Test
    void shouldVerifyIndependentPbkdf2Fixture() {
        User user = createUser(ID, "Sample User", "sample@example.test", VALID_HASH);

        assertTrue(user.matchesPassword(PASSWORD));
    }

    @ParameterizedTest
    @ValueSource(strings = {"incorrect", "t01 sample password", "T01 sample password ", " T01 sample password"})
    void shouldRejectIncorrectPasswordsWithoutTrimmingOrIgnoringCase(String candidate) {
        User user = createUser(ID, "Sample User", "sample@example.test", VALID_HASH);

        assertFalse(user.matchesPassword(candidate));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\r\n", "\u2003"})
    void shouldRejectNullOrBlankPasswordCandidates(String candidate) {
        User user = createUser(ID, "Sample User", "sample@example.test", VALID_HASH);

        assertFalse(user.matchesPassword(candidate));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\r\n", "\u2003"})
    void shouldRejectNullOrBlankPasswordsDuringHashCreation(String password) {
        assertThrows(IllegalArgumentException.class, () -> User.hashPassword(password));
    }

    @Test
    void shouldCreateHashWithApprovedFormatAndDerivation() throws Exception {
        String hash = User.hashPassword(PASSWORD);

        assertTrue(hash.matches("pbkdf2-sha256\\$600000\\$[A-Za-z0-9_-]{22}\\$[A-Za-z0-9_-]{43}"));
        String[] parts = hash.split("\\$", -1);
        byte[] salt = Base64.getUrlDecoder().decode(parts[2]);
        byte[] actualKey = Base64.getUrlDecoder().decode(parts[3]);
        PBEKeySpec reference = new PBEKeySpec(PASSWORD.toCharArray(), salt, 600_000, 256);
        try {
            byte[] expectedKey = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(reference).getEncoded();
            assertAll(
                    () -> assertEquals(16, salt.length),
                    () -> assertEquals(32, actualKey.length),
                    () -> assertArrayEquals(expectedKey, actualKey),
                    () -> assertEquals(parts[2], Base64.getUrlEncoder().withoutPadding().encodeToString(salt)),
                    () -> assertEquals(parts[3], Base64.getUrlEncoder().withoutPadding().encodeToString(actualKey)),
                    () -> assertTrue(createUser(ID, "Sample", "sample@example.test", hash)
                            .matchesPassword(PASSWORD)));
            Arrays.fill(expectedKey, (byte) 0);
        } finally {
            reference.clearPassword();
            Arrays.fill(actualKey, (byte) 0);
        }
    }

    @Test
    void shouldUseFreshSaltForEachHashOfTheSamePassword() {
        String firstHash = User.hashPassword(PASSWORD);
        String secondHash = User.hashPassword(PASSWORD);

        assertAll(
                () -> assertNotEquals(firstHash.split("\\$")[2], secondHash.split("\\$")[2]),
                () -> assertTrue(createUser(ID, "First", "first@example.test", firstHash).matchesPassword(PASSWORD)),
                () -> assertTrue(createUser(ID, "Second", "second@example.test", secondHash).matchesPassword(PASSWORD)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"x", " leading and trailing ", "\u0643\u0644\u0645\u0629\ud83d\udd12", "line\nbreak"})
    void shouldRoundTripNonblankPasswordsExactly(String password) {
        String hash = User.hashPassword(password);
        User user = createUser(ID, "Sample", "sample@example.test", hash);

        assertAll(
                () -> assertTrue(user.matchesPassword(password)),
                () -> assertFalse(user.matchesPassword(password + "!")));
    }

    @Test
    void shouldVerifyRepeatedlyAfterRejectedCandidate() {
        User user = createUser(ID, "Sample", "sample@example.test", VALID_HASH);

        assertAll(
                () -> assertTrue(user.matchesPassword(PASSWORD)),
                () -> assertFalse(user.matchesPassword("wrong")),
                () -> assertTrue(user.matchesPassword(PASSWORD)));
    }

    static Stream<Arguments> invalidUserArguments() {
        Stream<Arguments> missingId = Stream.of(Arguments.of(null, "Sample", "sample@example.test", VALID_HASH));
        Stream<Arguments> invalidText = Stream.of("", " ", "\t\r\n", "\u2003")
                .flatMap(value -> Stream.of(
                        Arguments.of(ID, value, "sample@example.test", VALID_HASH),
                        Arguments.of(ID, "Sample", value, VALID_HASH)));
        Stream<Arguments> nullText = Stream.of(
                Arguments.of(ID, null, "sample@example.test", VALID_HASH),
                Arguments.of(ID, "Sample", null, VALID_HASH),
                Arguments.of(ID, "Sample", "sample@example.test", null));
        return Stream.concat(Stream.concat(missingId, invalidText), nullText);
    }

    static Stream<String> malformedHashes() {
        String[] parts = VALID_HASH.split("\\$");
        String salt = parts[2];
        String key = parts[3];
        String prefix = "pbkdf2-sha256$600000$";
        return Stream.of(
                "", " ", "plaintext-password", "pbkdf2-sha256", "pbkdf2-sha256$600000",
                VALID_HASH.replace("pbkdf2-sha256", "pbkdf2-sha1"),
                VALID_HASH.replace("600000", "1"), VALID_HASH.replace("600000", "600001"),
                VALID_HASH.replace("600000", "0600000"), VALID_HASH.replace("600000", "-600000"),
                prefix + "$" + key, prefix + salt + "$",
                prefix + salt.substring(1) + "$" + key, prefix + salt + "A$" + key,
                prefix + salt + "$" + key.substring(1), prefix + salt + "$" + key + "A",
                prefix + salt + "==$" + key, prefix + salt + "$" + key + "=",
                prefix + "+" + salt.substring(1) + "$" + key,
                prefix + salt + "$/" + key.substring(1),
                prefix + salt.substring(0, 21) + "x$" + key,
                prefix + salt + "$" + key.substring(0, 42) + "N",
                VALID_HASH + "$extra", " " + VALID_HASH, VALID_HASH + "\n");
    }

    private static User createUser(UUID id, String name, String email, String hash) {
        return new User(id, name, email, hash) { };
    }
}
