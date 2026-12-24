package org.example.cache;

import java.util.concurrent.atomic.AtomicLong;

/** Shared counters, updated by all threads. Reset before each measured period. */
public final class Counters {
    public static final AtomicLong DB_QUERIES = new AtomicLong();
    public static final AtomicLong CACHE_HITS = new AtomicLong();
    public static final AtomicLong CACHE_MISSES = new AtomicLong();

    private Counters() {}

    public static void reset() {
        DB_QUERIES.set(0);
        CACHE_HITS.set(0);
        CACHE_MISSES.set(0);
    }
}