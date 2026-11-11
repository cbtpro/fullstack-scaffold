package com.scaffold.storage;

import java.io.IOException;
import java.io.InputStream;

/** Storage only; the application owns authorization and business metadata. */
public interface FileStorage {
    /** Store a stream under a new opaque key. The caller owns and closes the input. */
    StoredFile put(InputStream input) throws IOException;

    /** Open a previously stored file. The caller closes the returned stream. */
    InputStream open(String key) throws IOException;

    /** Delete a file if it exists. Returns false when the key was already absent. */
    boolean delete(String key) throws IOException;

    record StoredFile(String key, long size) {}
}
