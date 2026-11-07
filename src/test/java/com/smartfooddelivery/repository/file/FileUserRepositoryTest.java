package com.smartfooddelivery.repository.file;

import com.smartfooddelivery.domain.model.Customer;
import com.smartfooddelivery.domain.model.Manager;
import com.smartfooddelivery.domain.model.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;

import static com.smartfooddelivery.repository.file.PersistenceFixtures.CUSTOMER;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.HASH;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.MANAGER;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.PASSWORD;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.customer;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.json;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.manager;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileUserRepositoryTest {
    @TempDir Path directory;

    @Test
    void shouldRoundTripCustomerAndManagerWithOriginalHashMetadataAndExactIdentities() throws Exception {
        var repository = new FileUserRepository(directory);
        User customer = customer(CUSTOMER, "Customer");
        repository.save(customer);
        repository.save(manager(MANAGER));

        var reloaded = new FileUserRepository(directory);
        Customer restored = assertInstanceOf(Customer.class, reloaded.findById(CUSTOMER).orElseThrow());
        assertInstanceOf(Manager.class, reloaded.findById(MANAGER).orElseThrow());
        assertNotSame(customer, restored);
        assertSame(restored, reloaded.findByEmail(customer.getEmail()).orElseThrow());
        assertEquals(CUSTOMER, restored.getId());
        assertEquals("Customer", restored.getFullName());
        assertEquals("123", restored.getPhoneNumber());
        assertTrue(restored.matchesPassword(PASSWORD));
        assertFalse(restored.matchesPassword("incorrect"));
        String disk = Files.readString(directory.resolve("users.json"));
        assertFalse(disk.contains(PASSWORD));
        assertEquals(HASH, json(directory.resolve("users.json")).get("records").get(0).get("passwordHash").textValue());
        assertTrue(disk.contains("\n"), "JSON should be human-readable");
    }

    @Test
    void shouldReplaceExistingUserWithoutDuplicatesAndDropOldEmailLookupAfterRestart() throws Exception {
        var repository = new FileUserRepository(directory);
        repository.save(customer(CUSTOMER, "Before"));
        repository.save(manager(MANAGER));
        Manager replacement = new Manager(CUSTOMER, "Replacement", "new@example.test", HASH);
        repository.save(replacement);
        repository.save(replacement);

        var reloaded = new FileUserRepository(directory);
        assertTrue(reloaded.findByEmail(customer(CUSTOMER, "Before").getEmail()).isEmpty());
        assertEquals("Replacement", reloaded.findByEmail("new@example.test").orElseThrow().getFullName());
        assertInstanceOf(Manager.class, reloaded.findById(CUSTOMER).orElseThrow());
        assertEquals(2, json(directory.resolve("users.json")).get("records").size());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void shouldRejectNullAndBlankEmails(String email) {
        var repository = new FileUserRepository(directory);
        assertThrows(IllegalArgumentException.class, () -> repository.findByEmail(email));
        assertFalse(Files.exists(directory.resolve("users.json")));
    }

    @Test
    void shouldKeepExactCaseSensitiveEmailLookupAfterReload() {
        var repository = new FileUserRepository(directory);
        repository.save(new Customer(CUSTOMER, "Customer", "Case@example.test", HASH, "123"));
        var reloaded = new FileUserRepository(directory);
        assertTrue(reloaded.findByEmail("case@example.test").isEmpty());
        assertTrue(reloaded.findByEmail(" Case@example.test").isEmpty());
        assertTrue(reloaded.findByEmail("missing@example.test").isEmpty());
        assertEquals(CUSTOMER, reloaded.findByEmail("Case@example.test").orElseThrow().getId());
    }
}
