package org.example.cache;

import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;

/** Baseline: delete the cached copy on every write; 300 s TTL as a safety limit. */
public class InvalidateOnWrite extends CachedStrategy {

    public InvalidateOnWrite(JedisPool pool) throws Exception {
        this(pool, 0.0);
    }

    public InvalidateOnWrite(JedisPool pool, double lossRate) throws Exception {
        super(pool, lossRate);
    }

    @Override
    protected int ttlSeconds(int id) {
        return 300;
    }

    @Override
    protected void afterWrite(int id, Jedis jedis) {
        invalidate(jedis, id);
    }

    @Override
    public String name() {
        return "invalidate-on-write" + lossSuffix();
    }
}