package com.scaffold.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/** Stores opaque blobs in a private directory controlled by the application operator. */
public final class LocalFileStorage implements FileStorage {
    private static final Pattern KEY = Pattern.compile("[a-f0-9]{32}");
    private final Path root;
    private final long maxBytes;

    public LocalFileStorage(Path root, long maxBytes) throws IOException {
        if (root == null || !root.isAbsolute()) {
            throw new IllegalArgumentException("scaffold.storage.root must be an absolute directory");
        }
        if (maxBytes <= 0) {
            throw new IllegalArgumentException("scaffold.storage.max-size must be positive");
        }
        this.root = Files.createDirectories(root).toRealPath();
        this.maxBytes = maxBytes;
    }

    @Override
    public StoredFile put(InputStream input) throws IOException {
        Objects.requireNonNull(input, "input");
        String key = UUID.randomUUID().toString().replace("-", "");
        Path temp = Files.createTempFile(root, ".upload-", ".tmp");
        long size = 0;
        try {
            try (var out = Files.newOutputStream(temp, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    if (read > maxBytes - size) {
                        throw new StorageLimitExceededException(maxBytes);
                    }
                    out.write(buffer, 0, read);
                    size += read;
                }
            }
            // Never publish a partially written object.
            Files.move(temp, path(key), StandardCopyOption.ATOMIC_MOVE);
            return new StoredFile(key, size);
        } catch (IOException | RuntimeException | Error failure) {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    @Override
    public InputStream open(String key) throws IOException {
        return Files.newInputStream(path(key), StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
    }

    @Override
    public boolean delete(String key) throws IOException {
        return Files.deleteIfExists(path(key));
    }

    private Path path(String key) {
        if (key == null || !KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Invalid local storage key");
        }
        return root.resolve(key);
    }
}
