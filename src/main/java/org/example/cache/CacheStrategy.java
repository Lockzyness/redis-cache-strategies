package org.example.cache;

/** Every caching strategy looks like this to the benchmark. */
public interface CacheStrategy extends AutoCloseable {
    Item read(int id) throws Exception;
    long write(int id, String value) throws Exception; // returns the new version
    String name();
}