package org.example.cache;

import redis.clients.jedis.JedisPool;

/** Baseline: every item cached for the same fixed time; writes don't touch the cache. */
public class FixedTtl extends CachedStrategy {
    private final int ttl;
    private final String name;

    public FixedTtl(JedisPool pool, int ttlSeconds, String name) throws Exception {
        super(pool, 0.0); // no invalidations, so loss doesn't apply
        this.ttl = ttlSeconds;
        this.name = name;
    }

    @Override
    protected int ttlSeconds(int id) {
        return ttl;
    }

    @Override
    public String name() {
        return name;
    }
}