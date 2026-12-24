package org.example.cache;

/** One row of the items table. The version goes up by 1 on every update. */
public record Item(int id, String value, long version) {}
