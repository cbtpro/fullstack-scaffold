package com.scaffold.storage;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class LocalFileStorageTest {
    @TempDir Path temp;

    @Test
    void validatesConfigurationAndAcceptsEmptyFilesWithoutClosingCallerInput() throws IOException {
        assertThrows(IllegalArgumentException.class, () -> new LocalFileStorage(Path.of("relative"), 10));
        assertThrows(IllegalArgumentException.class, () -> new LocalFileStorage(temp, 0));
        var input = new ByteArrayInputStream(new byte[0]) {
            @Override public void close() { fail("The caller owns the input stream"); }
        };
        var storage = new LocalFileStorage(temp, 10);
        var file = storage.put(input);
        assertEquals(0, file.size());
        try (var stored = storage.open(file.key())) {
            assertEquals(-1, stored.read());
        }
    }

    @Test
    void streamsAtLimitWithDistinctKeysAndIdempotentDeletion() throws IOException {
        var storage = new LocalFileStorage(temp, 3);
        byte[] bytes = {1, 2, 3};
        var first = storage.put(new ByteArrayInputStream(bytes));
        var second = storage.put(new ByteArrayInputStream(bytes));
        assertEquals(3, first.size());
        assertNotEquals(first.key(), second.key());
        try (var input = storage.open(first.key())) {
            assertArrayEquals(bytes, input.readAllBytes());
        }
        assertTrue(storage.delete(first.key()));
        assertFalse(storage.delete(first.key()));
        assertThrows(NoSuchFileException.class, () -> storage.open(first.key()));
    }

    @Test
    void rejectsLargeOrInterruptedStreamsWithoutLeavingPartialFiles() throws IOException {
        var storage = new LocalFileStorage(temp, 3);
        assertThrows(StorageLimitExceededException.class,
                () -> storage.put(new ByteArrayInputStream(new byte[4])));
        var interrupted = new InputStream() {
            @Override public int read() throws IOException { throw new IOException("source interrupted"); }
            @Override public int read(byte[] bytes) throws IOException { throw new IOException("source interrupted"); }
        };
        assertEquals("source interrupted", assertThrows(IOException.class, () -> storage.put(interrupted)).getMessage());
        try (var files = Files.list(temp)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void rejectsPathInputsAndDoesNotFollowLinks() throws IOException {
        Path root = temp.resolve("objects");
        var storage = new LocalFileStorage(root, 10);
        Path outside = Files.writeString(temp.resolve("private.txt"), "private");
        for (String key : new String[]{"../private.txt", outside.toString(), "a/b", "", null}) {
            assertThrows(IllegalArgumentException.class, () -> storage.open(key));
            assertThrows(IllegalArgumentException.class, () -> storage.delete(key));
        }
        String key = "0123456789abcdef0123456789abcdef";
        try {
            Files.createSymbolicLink(root.resolve(key), outside);
        } catch (UnsupportedOperationException | IOException failure) {
            Assumptions.abort("Symbolic links unavailable: " + failure);
        }
        assertThrows(IOException.class, () -> storage.open(key));
        assertTrue(storage.delete(key));
        assertEquals("private", Files.readString(outside));
    }
}
