package org.example.cache;

import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;

import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

/** Shared cache-aside logic. Subclasses choose the TTL and what happens after a write. */
public abstract class CachedStrategy implements CacheStrategy {
    private static final AtomicInteger SEEDS = new AtomicInteger(); // fixed seeds for loss simulation

    protected final JedisPool pool;
    protected final ItemDao dao;
    protected final double lossRate;  // share of invalidations dropped (0 = none)
    private final Random lossRandom = new Random(42L + SEEDS.getAndIncrement());

    protected CachedStrategy(JedisPool pool, double lossRate) throws Exception {
        this.pool = pool;
        this.dao = new ItemDao();
        this.lossRate = lossRate;
    }

    /** TTL in seconds to use when caching this item. */
    protected abstract int ttlSeconds(int id);

    /** Runs after the database update. Default: do nothing. */
    protected void afterWrite(int id, Jedis jedis) {}

    @Override
    public Item read(int id) throws Exception {
        String key = key(id);
        try (Jedis jedis = pool.getResource()) {
            String cached = jedis.get(key);
            if (cached != null) {                      // cache hit
                Counters.CACHE_HITS.incrementAndGet();
                return decode(id, cached);
            }
            Counters.CACHE_MISSES.incrementAndGet();   // cache miss: load from DB, then cache it
            Item item = dao.get(id);
            jedis.setex(key, ttlSeconds(id), encode(item));
            return item;
        }
    }

    @Override
    public long write(int id, String value) throws Exception {
        long version = dao.update(id, value);          // the database is always updated first
        try (Jedis jedis = pool.getResource()) {
            afterWrite(id, jedis);
        }
        return version;
    }

    /** Deletes the cached copy, unless this invalidation is "lost" (simulated failure). */
    protected void invalidate(Jedis jedis, int id) {
        if (lossRate > 0 && lossRandom.nextDouble() < lossRate) {
            return; // simulated lost invalidation: the stale copy stays in the cache
        }
        jedis.del(key(id));
    }

    /** Adds e.g. "-loss5pct" to the strategy name when loss is simulated. */
    protected String lossSuffix() {
        return lossRate > 0 ? "-loss" + Math.round(lossRate * 100) + "pct" : "";
    }

    protected static String key(int id) {
        return "item:" + id;
    }

    private static String encode(Item item) {
        return item.version() + "|" + item.value();
    }

    private static Item decode(int id, String cached) {
        int bar = cached.indexOf('|');
        return new Item(id, cached.substring(bar + 1), Long.parseLong(cached.substring(0, bar)));
    }

    @Override
    public void close() throws Exception {
        dao.close();
    }
}