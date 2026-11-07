package com.smartfooddelivery.repository.memory;

import com.smartfooddelivery.domain.model.Customer;
import com.smartfooddelivery.domain.model.Manager;
import com.smartfooddelivery.domain.model.User;
import com.smartfooddelivery.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryUserRepositoryTest {
    private static final UUID ID = new UUID(0, 101);
    private static final UUID OTHER = new UUID(0, 102);
    // Independent PBKDF2 fixture shared by the existing authentication tests.
    private static final String HASH = "pbkdf2-sha256$600000$AAECAwQFBgcICQoLDA0ODw$"
            + "MqveIaQM7TaSspiZyG3r3aNZhwr6IYV9GJ97Rwo68EM";
    private UserRepository repository;

    @BeforeEach
    void setUp() {
        repository = new InMemoryUserRepository();
    }

    @Test
    void shouldReturnEmptyOptionalsBeforeAnySave() {
        assertTrue(repository.findById(ID).isEmpty());
        assertTrue(repository.findByEmail("absent@example.test").isEmpty());
    }

    @Test
    void shouldStoreCustomerAndManagerByDistinctIdsAndExactEmails() {
        Customer customer = customer(ID, "customer@example.test");
        Manager manager = new Manager(OTHER, "Manager", "manager@example.test", HASH);
        repository.save(customer);
        repository.save(manager);

        assertSame(customer, repository.findById(ID).orElseThrow());
        assertSame(manager, repository.findById(OTHER).orElseThrow());
        assertSame(customer, repository.findByEmail(customer.getEmail()).orElseThrow());
        assertSame(manager, repository.findByEmail(manager.getEmail()).orElseThrow());
        assertEquals(ID, repository.findByEmail(customer.getEmail()).orElseThrow().getId());
        assertEquals("Customer", repository.findById(ID).orElseThrow().getFullName());
        assertEquals("123", customer.getPhoneNumber());
    }

    @Test
    void shouldReturnEmptyForUnknownIdAndEmailInPopulatedRepository() {
        User user = customer(ID, "customer@example.test");
        repository.save(user);
        assertTrue(repository.findById(OTHER).isEmpty());
        assertTrue(repository.findByEmail("absent@example.test").isEmpty());
        assertSame(user, repository.findById(ID).orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Customer@example.test", " customer@example.test", "customer@example.test "})
    void shouldNotNormalizeEmailsDuringLookup(String differentEmail) {
        User user = customer(ID, "customer@example.test");
        repository.save(user);
        assertTrue(repository.findByEmail(differentEmail).isEmpty());
        assertSame(user, repository.findByEmail("customer@example.test").orElseThrow());
    }

    @Test
    void shouldReplaceSameUuidAndRemoveLookupByOldEmailWithoutAffectingOtherUsers() {
        User original = customer(ID, "old@example.test");
        User other = customer(OTHER, "other@example.test");
        Manager replacement = new Manager(ID, "Replacement", "new@example.test", HASH);
        repository.save(original);
        repository.save(other);

        repository.save(replacement);

        assertSame(replacement, repository.findById(ID).orElseThrow());
        assertSame(replacement, repository.findByEmail("new@example.test").orElseThrow());
        assertTrue(repository.findByEmail("old@example.test").isEmpty());
        assertSame(other, repository.findById(OTHER).orElseThrow());
        assertSame(other, repository.findByEmail("other@example.test").orElseThrow());
    }

    @Test
    void shouldAllowSavingSameUserAgainWithoutChangingEitherLookup() {
        User user = customer(ID, "customer@example.test");
        repository.save(user);
        repository.save(user);
        assertSame(user, repository.findById(ID).orElseThrow());
        assertSame(user, repository.findByEmail(user.getEmail()).orElseThrow());
    }

    @Test
    void shouldPreserveHashedPasswordVerificationThroughStoredUser() {
        User user = customer(ID, "customer@example.test");
        repository.save(user);
        User stored = repository.findByEmail(user.getEmail()).orElseThrow();
        assertTrue(stored.matchesPassword("T01 sample password"));
        assertFalse(stored.matchesPassword("incorrect candidate"));
        assertSame(user, stored);
    }

    @Test
    void shouldRejectNullEntitiesAndIdsWithoutChangingStoredUser() {
        User user = customer(ID, "customer@example.test");
        repository.save(user);
        assertThrows(IllegalArgumentException.class, () -> repository.save(null));
        assertThrows(IllegalArgumentException.class, () -> repository.findById(null));
        assertSame(user, repository.findById(ID).orElseThrow());
        assertSame(user, repository.findByEmail(user.getEmail()).orElseThrow());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t", "\n"})
    void shouldRejectMissingOrBlankEmailWithoutChangingStoredUsers(String email) {
        User user = customer(ID, "customer@example.test");
        repository.save(user);
        assertThrows(IllegalArgumentException.class, () -> repository.findByEmail(email));
        assertSame(user, repository.findById(ID).orElseThrow());
    }

    @Test
    void shouldKeepRepositoryInstancesIndependentEvenForSameId() {
        UserRepository second = new InMemoryUserRepository();
        User firstUser = customer(ID, "first@example.test");
        User secondUser = customer(ID, "second@example.test");
        repository.save(firstUser);
        assertTrue(second.findById(ID).isEmpty());
        assertTrue(second.findByEmail(firstUser.getEmail()).isEmpty());

        second.save(secondUser);

        assertSame(firstUser, repository.findById(ID).orElseThrow());
        assertSame(secondUser, second.findById(ID).orElseThrow());
        assertTrue(repository.findByEmail(secondUser.getEmail()).isEmpty());
        assertTrue(second.findByEmail(firstUser.getEmail()).isEmpty());
    }

    private static Customer customer(UUID id, String email) {
        return new Customer(id, "Customer", email, HASH, "123");
    }
}
