package com.smartfooddelivery.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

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

class CustomerTest {

    @Test
    void shouldInitializeCustomerAndInheritedAttributes() {
        Customer customer = new Customer(ID, "Sample Customer", "customer@example.test", VALID_HASH, "+970 500 000 000");

        assertAll(
                () -> assertInstanceOf(User.class, customer),
                () -> assertEquals(ID, customer.getId()),
                () -> assertEquals("Sample Customer", customer.getFullName()),
                () -> assertEquals("customer@example.test", customer.getEmail()),
                () -> assertEquals("+970 500 000 000", customer.getPhoneNumber()));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\r\n", "\u2003"})
    void shouldRejectNullOrBlankPhoneNumber(String phone) {
        assertThrows(IllegalArgumentException.class,
                () -> new Customer(ID, "Sample", "customer@example.test", VALID_HASH, phone));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "+970 500 000 000", " 059-000-0000 "})
    void shouldPreserveNonblankPhoneNumberWithoutInventingFormatRestrictions(String phone) {
        Customer customer = new Customer(ID, "Sample", "customer@example.test", VALID_HASH, phone);

        assertEquals(phone, customer.getPhoneNumber());
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.domain.model.UserTest#invalidUserArguments")
    void shouldApplyInheritedConstructorValidation(UUID id, String name, String email, String hash) {
        assertThrows(IllegalArgumentException.class, () -> new Customer(id, name, email, hash, "123"));
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.domain.model.UserTest#malformedHashes")
    void shouldRejectMalformedStoredHashThroughUserConstructor(String hash) {
        assertThrows(IllegalArgumentException.class,
                () -> new Customer(ID, "Sample", "customer@example.test", hash, "123"));
    }

    @Test
    void shouldInheritPasswordVerificationThroughUserReference() {
        User customer = new Customer(ID, "Sample", "customer@example.test", VALID_HASH, "123");

        assertAll(
                () -> assertTrue(customer.matchesPassword(PASSWORD)),
                () -> assertFalse(customer.matchesPassword("incorrect")),
                () -> assertFalse(customer.matchesPassword(null)),
                () -> assertFalse(customer.matchesPassword(" ")));
    }

    @Test
    void shouldAcceptHashCreatedByUserPasswordFactory() {
        String hash = User.hashPassword(PASSWORD);

        Customer customer = new Customer(ID, "Sample", "customer@example.test", hash, "123");

        assertTrue(customer.matchesPassword(PASSWORD));
    }
}
