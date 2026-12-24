package org.example.cache;

import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;

/**
 * Our strategy: TTL depends on how often the key was updated in the last 60 s.
 * useInvalidation = true  -> full method (update-aware TTL + invalidate on write)
 * useInvalidation = false -> ablation (adaptive TTL only)
 */
public class UpdateAwareTtl extends CachedStrategy {
    private final UpdateTracker tracker;
    private final boolean useInvalidation;

    public UpdateAwareTtl(JedisPool pool, UpdateTracker tracker, boolean useInvalidation) throws Exception {
        this(pool, tracker, useInvalidation, 0.0);
    }

    public UpdateAwareTtl(JedisPool pool, UpdateTracker tracker, boolean useInvalidation,
                          double lossRate) throws Exception {
        super(pool, lossRate);
        this.tracker = tracker;
        this.useInvalidation = useInvalidation;
    }

    @Override
    protected int ttlSeconds(int id) {
        int n = tracker.recentUpdates(id);
        if (n >= 5) return 2;    // frequently updated: short TTL
        if (n >= 1) return 30;   // occasionally updated
        return 300;              // stable: long TTL
    }

    @Override
    protected void afterWrite(int id, Jedis jedis) {
        tracker.record(id);
        if (useInvalidation) invalidate(jedis, id);
    }

    @Override
    public String name() {
        return (useInvalidation ? "update-aware-ttl" : "adaptive-ttl-only") + lossSuffix();
    }
}