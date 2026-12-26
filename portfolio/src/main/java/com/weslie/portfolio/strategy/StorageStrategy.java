package com.weslie.portfolio.strategy;

import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;

import java.io.OutputStream;
import java.util.UUID;

public interface StorageStrategy {

    String provider();

    void check();

    /** Store a new object without overwriting an existing key. */
    void upload(UUID key, Resource content, MediaType type);

    /** Stream to the caller's output without closing it. */
    void download(UUID key, OutputStream output);

    /** Deleting an already absent object is safe to retry. */
    void delete(UUID key);
}
