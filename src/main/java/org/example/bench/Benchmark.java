package org.example.bench;

import org.example.DataLoader;
import org.example.KeyGenerator;
import org.example.cache.CacheStrategy;
import org.example.cache.Counters;
import org.example.cache.Item;
import org.example.cache.NoCache;
import org.example.cache.FixedTtl;
import org.example.cache.InvalidateOnWrite;
import org.example.cache.UpdateAwareTtl;
import org.example.cache.UpdateTracker;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class Benchmark {

    /** Creates one strategy instance per worker thread. */
    public interface StrategyFactory {
        CacheStrategy create() throws Exception;
    }

    /** Settings for one run. */
    public record Config(String workload, int threads, double readRatio,
                         int warmupSec, int measureSec, int numItems, int repeat) {}

    private static final String NEW_VALUE = "v".repeat(1024); // about 1 KB, same size as the loaded data
    private static final Path RESULTS = Paths.get("results", "results.csv");

    public static void run(StrategyFactory factory, Config cfg, JedisPool pool) throws Exception {
        // 1. Clean starting state: fresh data, empty cache
        DataLoader.load(cfg.numItems());
        try (Jedis j = pool.getResource()) {
            j.flushAll();
        }

        // Newest version written so far for each item (all rows start at version 0)
        AtomicLongArray latest = new AtomicLongArray(cfg.numItems() + 1);
        AtomicLong staleReads = new AtomicLong();
        AtomicLong errors = new AtomicLong();
        AtomicBoolean errorPrinted = new AtomicBoolean();
        Recorder[] readLat = new Recorder[cfg.threads()];
        Recorder[] writeLat = new Recorder[cfg.threads()];

        long start = System.nanoTime();
        long measureStart = start + cfg.warmupSec() * 1_000_000_000L;
        long end = measureStart + cfg.measureSec() * 1_000_000_000L;

        // 2. Start the worker threads
        ExecutorService exec = Executors.newFixedThreadPool(cfg.threads());
        List<Future<String>> futures = new ArrayList<>();
        for (int t = 0; t < cfg.threads(); t++) {
            final int tid = t;
            readLat[t] = new Recorder();
            writeLat[t] = new Recorder();
            futures.add(exec.submit(() -> {
                int seed = cfg.repeat() * 1000 + tid; // different per thread, fixed per repeat
                KeyGenerator keys = new KeyGenerator(cfg.numItems(), 0.99, seed);
                Random rnd = new Random(seed);
                try (CacheStrategy s = factory.create()) {
                    long now;
                    while ((now = System.nanoTime()) < end) {
                        boolean measured = now >= measureStart; // ignore the warm-up period
                        int id = keys.nextKey();
                        try {
                            if (rnd.nextDouble() < cfg.readRatio()) {
                                // READ: note the newest known version BEFORE reading
                                long expected = latest.get(id);
                                long t0 = System.nanoTime();
                                Item item = s.read(id);
                                long dt = System.nanoTime() - t0;
                                if (measured) {
                                    readLat[tid].add(dt);
                                    if (item.version() < expected) staleReads.incrementAndGet();
                                }
                            } else {
                                // WRITE: update, then record the new version as the newest known
                                long t0 = System.nanoTime();
                                long v = s.write(id, NEW_VALUE);
                                long dt = System.nanoTime() - t0;
                                latest.accumulateAndGet(id, v, Math::max);
                                if (measured) writeLat[tid].add(dt);
                            }
                        } catch (Exception e) {
                            errors.incrementAndGet();
                            if (errorPrinted.compareAndSet(false, true)) e.printStackTrace();
                        }
                    }
                    return s.name();
                }
            }));
        }

        // 3. Reset the counters when the measured period starts
        long sleepMs = (measureStart - System.nanoTime()) / 1_000_000;
        if (sleepMs > 0) Thread.sleep(sleepMs);
        Counters.reset();

        String name = null;
        for (Future<String> f : futures) name = f.get(); // waits for all threads
        exec.shutdown();

        // 4. Compute the metrics
        long[] reads = merge(readLat);
        long[] writes = merge(writeLat);
        double throughput = (reads.length + writes.length) / (double) cfg.measureSec();
        long hits = Counters.CACHE_HITS.get();
        long misses = Counters.CACHE_MISSES.get();
        String hitRate = (hits + misses) == 0 ? "" : fmt(100.0 * hits / (hits + misses));
        double staleRate = reads.length == 0 ? 0 : 100.0 * staleReads.get() / reads.length;
        double dbQps = Counters.DB_QUERIES.get() / (double) cfg.measureSec();
        long redisMem = redisUsedMemory(pool);

        String row = String.join(",",
                name, cfg.workload(), String.valueOf(cfg.threads()), String.valueOf(cfg.repeat()),
                fmt(throughput),
                fmt(meanMs(reads)), fmt(p95Ms(reads)),
                fmt(meanMs(writes)), fmt(p95Ms(writes)),
                hitRate, fmt(staleRate), fmt(dbQps),
                String.valueOf(redisMem), String.valueOf(errors.get()));
        System.out.println(row);
        appendCsv(row);
    }

    // ---------- helpers ----------

    /** Growable list of latencies (in nanoseconds) for one thread. */
    static final class Recorder {
        long[] data = new long[1 << 16];
        int size;

        void add(long v) {
            if (size == data.length) data = Arrays.copyOf(data, size * 2);
            data[size++] = v;
        }
    }

    static long[] merge(Recorder[] recs) {
        int total = 0;
        for (Recorder r : recs) total += r.size;
        long[] all = new long[total];
        int pos = 0;
        for (Recorder r : recs) {
            System.arraycopy(r.data, 0, all, pos, r.size);
            pos += r.size;
        }
        Arrays.sort(all);
        return all;
    }

    static double meanMs(long[] sorted) {
        if (sorted.length == 0) return 0;
        double sum = 0;
        for (long v : sorted) sum += v;
        return sum / sorted.length / 1_000_000.0;
    }

    static double p95Ms(long[] sorted) {
        if (sorted.length == 0) return 0;
        int idx = (int) Math.ceil(0.95 * sorted.length) - 1;
        return sorted[idx] / 1_000_000.0;
    }

    static long redisUsedMemory(JedisPool pool) {
        try (Jedis j = pool.getResource()) {
            for (String line : j.info("memory").split("\r?\n")) {
                if (line.startsWith("used_memory:")) return Long.parseLong(line.substring(12).trim());
            }
        }
        return -1;
    }

    static String fmt(double v) {
        return String.format(Locale.ROOT, "%.4f", v);
    }

    static void appendCsv(String row) throws IOException {
        Files.createDirectories(RESULTS.getParent());
        if (!Files.exists(RESULTS)) {
            Files.writeString(RESULTS,
                    "strategy,workload,threads,repeat,throughput_ops,read_mean_ms,read_p95_ms,"
                            + "write_mean_ms,write_p95_ms,hit_rate_pct,stale_rate_pct,db_qps,"
                            + "redis_mem_bytes,errors\n");
        }
        Files.writeString(RESULTS, row + "\n", StandardOpenOption.APPEND);
    }

    // ---------- quick test: invalidation loss ----------
    public static void main(String[] args) throws Exception {
        JedisPoolConfig poolConfig = new JedisPoolConfig();
        poolConfig.setMaxTotal(64);
        try (JedisPool pool = new JedisPool(poolConfig, "localhost", 6379)) {
            try (Jedis j = pool.getResource()) {
                j.configSet("save", "");
            }
            Config test = new Config("95/5", 8, 0.95, 2, 10, 10_000, 1);

            for (double loss : new double[]{0.01, 0.05}) {
                run(() -> new InvalidateOnWrite(pool, loss), test, pool);
                UpdateTracker tracker = new UpdateTracker(); // fresh tracker per run
                run(() -> new UpdateAwareTtl(pool, tracker, true, loss), test, pool);
            }
        }
    }
}