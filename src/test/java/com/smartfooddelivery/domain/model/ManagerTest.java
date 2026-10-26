package com.smartfooddelivery.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.UUID;

import static com.smartfooddelivery.domain.model.UserTest.ID;
import static com.smartfooddelivery.domain.model.UserTest.PASSWORD;
import static com.smartfooddelivery.domain.model.UserTest.VALID_HASH;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManagerTest {

    @Test
    void shouldInitializeManagerAndInheritedAttributes() {
        Manager manager = new Manager(ID, "Sample Manager", "manager@example.test", VALID_HASH);

        assertAll(
                () -> assertInstanceOf(User.class, manager),
                () -> assertEquals(ID, manager.getId()),
                () -> assertEquals("Sample Manager", manager.getFullName()),
                () -> assertEquals("manager@example.test", manager.getEmail()));
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.domain.model.UserTest#invalidUserArguments")
    void shouldApplyInheritedConstructorValidation(UUID id, String name, String email, String hash) {
        assertThrows(IllegalArgumentException.class, () -> new Manager(id, name, email, hash));
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.domain.model.UserTest#malformedHashes")
    void shouldRejectMalformedStoredHashThroughUserConstructor(String hash) {
        assertThrows(IllegalArgumentException.class, () -> new Manager(ID, "Sample", "manager@example.test", hash));
    }

    @Test
    void shouldInheritPasswordVerificationThroughUserReference() {
        User manager = new Manager(ID, "Sample", "manager@example.test", VALID_HASH);

        assertAll(
                () -> assertTrue(manager.matchesPassword(PASSWORD)),
                () -> assertFalse(manager.matchesPassword("incorrect")),
                () -> assertFalse(manager.matchesPassword(null)),
                () -> assertFalse(manager.matchesPassword(" ")));
    }

    @Test
    void shouldAcceptHashCreatedByUserPasswordFactory() {
        String hash = User.hashPassword(PASSWORD);

        Manager manager = new Manager(ID, "Sample", "manager@example.test", hash);

        assertTrue(manager.matchesPassword(PASSWORD));
    }
}
