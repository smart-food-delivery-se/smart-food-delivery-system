package com.smartfooddelivery.repository.file;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.DateTimeException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/** Sequential identity map with validated, versioned JSON snapshots and explicit saves. */
final class JsonStore<T> {
    private final ObjectMapper mapper = DomainJson.mapper();
    private final Path file;
    private final Function<T, UUID> identifier;
    private final Function<JsonNode, T> restore;
    private final Consumer<T> validateReferences;
    private final Map<UUID, T> records = new LinkedHashMap<>();
    private byte[] revision;

    JsonStore(Path directory, String filename, Function<T, UUID> identifier,
              Function<JsonNode, T> restore, Consumer<T> validateReferences) {
        if (directory == null) throw new IllegalArgumentException("Data directory is required.");
        this.file = directory.toAbsolutePath().normalize().resolve(filename);
        this.identifier = identifier;
        this.restore = restore;
        this.validateReferences = validateReferences;
        try {
            Files.createDirectories(file.getParent());
            revision = readCurrent();
            if (revision == null) return;
            JsonNode root = mapper.readTree(revision);
            if (root == null || !root.isObject() || root.size() != 2 || DomainJson.integer(root, "schemaVersion") != 1) {
                throw new IllegalArgumentException("Invalid persistence schema.");
            }
            for (JsonNode record : DomainJson.array(root, "records")) {
                T entity = checkedRestore(record);
                if (records.putIfAbsent(identifier.apply(entity), entity) != null) {
                    throw new IllegalArgumentException("Duplicate UUID in persistence file.");
                }
            }
        } catch (JsonProcessingException | IllegalArgumentException | IllegalStateException | DateTimeException exception) {
            // Parser/constructor messages can contain record data, including credential hashes.
            throw new IllegalStateException("Invalid or corrupted persistence data in " + file + "; file was not changed.");
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot load persistence file " + file, exception);
        }
    }

    Optional<T> find(UUID id) {
        if (id == null) throw new IllegalArgumentException("Entity id must not be null.");
        return Optional.ofNullable(records.get(id));
    }

    List<T> all() { return List.copyOf(records.values()); }

    void save(T entity) {
        if (entity == null) throw new IllegalArgumentException("Entity must not be null.");
        Map<UUID, T> updated = new LinkedHashMap<>(records);
        updated.put(identifier.apply(entity), entity);
        ObjectNode root = mapper.createObjectNode();
        root.put("schemaVersion", 1);
        ArrayNode array = root.putArray("records");
        for (T current : updated.values()) {
            ObjectNode snapshot = DomainJson.write(mapper, current);
            checkedRestore(snapshot);
            array.add(snapshot);
        }
        try {
            byte[] bytes = mapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(root);
            // The stable sibling lock survives replacement of the JSON file itself.
            try (FileChannel lockChannel = FileChannel.open(file.resolveSibling(file.getFileName() + ".lock"),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 FileLock lock = lockChannel.lock()) {
                if (!lock.isValid()) throw new IOException("Persistence lock is invalid.");
                if (!Arrays.equals(revision, readCurrent())) {
                    throw new IllegalStateException("Persistence file changed since loading: " + file + ". Reload before saving.");
                }
                replaceAtomically(bytes);
                revision = bytes;
            }
            records.clear();
            records.putAll(updated);
        } catch (AtomicMoveNotSupportedException exception) {
            throw new IllegalStateException("Atomic replacement is unsupported for " + file + "; existing data was preserved.");
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot save persistence file " + file, exception);
        }
    }

    private T checkedRestore(JsonNode snapshot) {
        T entity = restore.apply(snapshot);
        validateReferences.accept(entity);
        if (!DomainJson.equivalent(snapshot, DomainJson.write(mapper, entity))) {
            throw new IllegalArgumentException("Persistence record cannot be restored without loss.");
        }
        return entity;
    }

    private byte[] readCurrent() throws IOException {
        try {
            return Files.readAllBytes(file);
        } catch (NoSuchFileException exception) {
            return null;
        }
    }

    private void replaceAtomically(byte[] bytes) throws IOException {
        Path temporary = Files.createTempFile(file.getParent(), file.getFileName() + ".", ".tmp");
        try {
            try (FileChannel output = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = ByteBuffer.wrap(bytes);
                while (buffer.hasRemaining()) output.write(buffer);
                output.force(true);
            }
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
