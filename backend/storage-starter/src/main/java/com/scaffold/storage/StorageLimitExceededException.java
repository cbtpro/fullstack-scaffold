package com.scaffold.storage;

import java.io.IOException;

public class StorageLimitExceededException extends IOException {
    public StorageLimitExceededException(long maxBytes) {
        super("File exceeds the storage limit of " + maxBytes + " bytes");
    }
}
