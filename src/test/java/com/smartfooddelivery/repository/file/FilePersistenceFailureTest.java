package com.smartfooddelivery.repository.file;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.domain.model.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

import static com.smartfooddelivery.repository.file.PersistenceFixtures.customer;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.driver;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.id;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.json;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.open;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.order;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.restaurant;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.seed;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FilePersistenceFailureTest {
    @TempDir Path directory;

    enum Kind {
        USER("users.json"), RESTAURANT("restaurants.json"), ORDER("orders.json"), DRIVER("drivers.json");
        final String filename;
        Kind(String filename) { this.filename = filename; }
        Object entity(UUID id) {
            return switch (this) {
                case USER -> customer(id, "Customer");
                case RESTAURANT -> restaurant(id, "Restaurant", true);
                case ORDER -> order(id);
                case DRIVER -> driver(id);
            };
        }
    }

    record Handle(Consumer<Object> save, Function<UUID, Optional<?>> find) { }
    static Handle handle(Kind kind, Path directory) {
        var repositories = open(directory);
        return switch (kind) {
            case USER -> new Handle(value -> repositories.users().save((User) value), repositories.users()::findById);
            case RESTAURANT -> new Handle(value -> repositories.restaurants().save((Restaurant) value), repositories.restaurants()::findById);
            case ORDER -> new Handle(value -> repositories.orders().save((Order) value), repositories.orders()::findById);
            case DRIVER -> new Handle(value -> repositories.drivers().save((Driver) value), repositories.drivers()::findById);
        };
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void shouldTreatFirstRunMissingFilesAsEmptyWithoutWritingOnReads(Kind kind) {
        Handle repository = handle(kind, directory.resolve("nested/data"));
        assertTrue(repository.find.apply(id(40)).isEmpty());
        assertFalse(Files.exists(directory.resolve("nested/data").resolve(kind.filename)));
        var repositories = open(directory.resolve("nested/data"));
        assertTrue(repositories.drivers().findAll().isEmpty());
        assertTrue(repositories.orders().findAll().isEmpty());
        assertTrue(repositories.restaurants().findAll().isEmpty());
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void shouldSaveMultipleRecordsReplaceUuidAndReadFromNewInstance(Kind kind) throws Exception {
        seed(directory);
        Handle repository = handle(kind, directory);
        Path file = directory.resolve(kind.filename);
        int baseline = Files.exists(file) ? json(file).get("records").size() : 0;
        Object first = kind.entity(id(40));
        repository.save.accept(first);
        repository.save.accept(kind.entity(id(41)));
        Object replacement = kind.entity(id(40));
        repository.save.accept(replacement);
        assertSame(replacement, repository.find.apply(id(40)).orElseThrow());

        Handle reloaded = handle(kind, directory);
        Object restored = reloaded.find.apply(id(40)).orElseThrow();
        assertNotSame(replacement, restored);
        assertEquals(replacement.getClass(), restored.getClass());
        assertTrue(reloaded.find.apply(id(41)).isPresent());
        assertTrue(reloaded.find.apply(id(999)).isEmpty());
        assertEquals(baseline + 2, json(file).get("records").size());
        assertEquals(1, json(file).get("schemaVersion").intValue());
        assertFalse(Files.readString(file).contains(PersistenceFixtures.PASSWORD));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void shouldRejectNullEntitiesAndIdsWithoutChangingDisk(Kind kind) throws Exception {
        seed(directory);
        Handle repository = handle(kind, directory);
        repository.save.accept(kind.entity(id(40)));
        Path file = directory.resolve(kind.filename);
        byte[] before = Files.readAllBytes(file);
        assertThrows(IllegalArgumentException.class, () -> repository.save.accept(null));
        assertThrows(IllegalArgumentException.class, () -> repository.find.apply(null));
        assertArrayEquals(before, Files.readAllBytes(file));
    }

    static Stream<Arguments> corruptFiles() {
        return Stream.of(Kind.values()).flatMap(kind -> Stream.of("", "null", "[]", "{}", "{ broken-json", 
                "{\"schemaVersion\":2,\"records\":[]}", "{\"schemaVersion\":1,\"records\":{}}",
                "{\"schemaVersion\":1,\"schemaVersion\":1,\"records\":[]}",
                "{\"schemaVersion\":1,\"records\":[]} {}").map(contents -> Arguments.of(kind, contents)));
    }

    @ParameterizedTest
    @MethodSource("corruptFiles")
    void shouldRejectMalformedFilesWithoutChangingAnyExistingBytes(Kind kind, String contents) throws Exception {
        seed(directory);
        Path file = directory.resolve(kind.filename);
        Files.writeString(file, contents);
        byte[] before = Files.readAllBytes(file);
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> handle(kind, directory));
        assertTrue(error.getMessage().contains(kind.filename));
        assertArrayEquals(before, Files.readAllBytes(file));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void shouldRejectDuplicateUuidRecordsInsteadOfSilentlyDroppingOne(Kind kind) throws Exception {
        seed(directory);
        Handle repository = handle(kind, directory);
        repository.save.accept(kind.entity(id(40)));
        Path file = directory.resolve(kind.filename);
        ObjectNode root = (ObjectNode) json(file);
        root.withArray("records").add(root.get("records").get(0).deepCopy());
        Files.writeString(file, root.toString());
        byte[] before = Files.readAllBytes(file);
        assertThrows(IllegalStateException.class, () -> handle(kind, directory));
        assertArrayEquals(before, Files.readAllBytes(file));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void shouldRejectStaleWritersAndPreserveTheLastSuccessfulSave(Kind kind) throws Exception {
        seed(directory);
        Handle first = handle(kind, directory);
        Handle stale = handle(kind, directory);
        first.save.accept(kind.entity(id(40)));
        Path file = directory.resolve(kind.filename);
        byte[] committed = Files.readAllBytes(file);

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> stale.save.accept(kind.entity(id(41))));

        assertTrue(error.getMessage().contains("changed since loading"));
        assertArrayEquals(committed, Files.readAllBytes(file));
        Handle reloaded = handle(kind, directory);
        assertTrue(reloaded.find.apply(id(40)).isPresent());
        assertTrue(reloaded.find.apply(id(41)).isEmpty());
        assertTrue(stale.find.apply(id(41)).isEmpty());
        try (var entries = Files.list(directory)) { assertTrue(entries.noneMatch(path -> path.toString().endsWith(".tmp"))); }
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void shouldRejectExternalFileDeletionRatherThanOverwriteItWithCachedState(Kind kind) throws Exception {
        seed(directory);
        Handle repository = handle(kind, directory);
        repository.save.accept(kind.entity(id(40)));
        Files.delete(directory.resolve(kind.filename));
        assertThrows(IllegalStateException.class, () -> repository.save.accept(kind.entity(id(41))));
        assertFalse(Files.exists(directory.resolve(kind.filename)));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void shouldReportReadFailureWhenAJsonPathIsADirectory(Kind kind) throws Exception {
        seed(directory);
        Path file = directory.resolve(kind.filename);
        Files.deleteIfExists(file);
        Files.createDirectory(file);
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> handle(kind, directory));
        assertTrue(error.getMessage().contains("Cannot load persistence file"));
        assertTrue(Files.isDirectory(file));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void shouldReportWriteFailureWithoutReplacingExistingValidData(Kind kind) throws Exception {
        seed(directory);
        Handle repository = handle(kind, directory);
        repository.save.accept(kind.entity(id(40)));
        Path file = directory.resolve(kind.filename);
        byte[] before = Files.readAllBytes(file);
        Path lock = directory.resolve(kind.filename + ".lock");
        Files.delete(lock);
        Files.createDirectory(lock);

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> repository.save.accept(kind.entity(id(41))));

        assertTrue(error.getMessage().contains("Cannot save persistence file"));
        assertArrayEquals(before, Files.readAllBytes(file));
        assertTrue(handle(kind, directory).find.apply(id(41)).isEmpty());
    }

    @Test
    void shouldRejectMissingDependenciesAndFileInsteadOfDataDirectory() throws Exception {
        var repositories = open(directory);
        assertThrows(IllegalArgumentException.class, () -> new FileUserRepository(null));
        assertThrows(IllegalArgumentException.class, () -> new FileDriverRepository(null));
        assertThrows(IllegalArgumentException.class, () -> new FileRestaurantRepository(null, repositories.users()));
        assertThrows(IllegalArgumentException.class, () -> new FileRestaurantRepository(directory, null));
        assertThrows(IllegalArgumentException.class, () -> new FileOrderRepository(directory, null, repositories.restaurants(), repositories.drivers()));
        assertThrows(IllegalArgumentException.class, () -> new FileOrderRepository(directory, repositories.users(), null, repositories.drivers()));
        assertThrows(IllegalArgumentException.class, () -> new FileOrderRepository(directory, repositories.users(), repositories.restaurants(), null));
        assertThrows(IllegalArgumentException.class, () -> new FileOrderRepository(null, repositories.users(), repositories.restaurants(), repositories.drivers()));
        Path blocked = Files.createFile(directory.resolve("not-a-directory"));
        assertThrows(IllegalStateException.class, () -> new FileUserRepository(blocked));
        assertEquals(0, Files.size(blocked));
    }
}
