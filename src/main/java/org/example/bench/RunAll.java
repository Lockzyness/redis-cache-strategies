package org.example.bench;

import org.example.cache.FixedTtl;
import org.example.cache.InvalidateOnWrite;
import org.example.cache.NoCache;
import org.example.cache.UpdateAwareTtl;
import org.example.cache.UpdateTracker;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;

import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Runs every final experiment configuration 3 times and writes results/results.csv. */
public class RunAll {
    private static final int WARMUP_SEC = 10;
    private static final int MEASURE_SEC = 60;
    private static final int NUM_ITEMS = 10_000;
    private static final int REPEATS = 3;
    private static final int START_AT = 1; // to resume after a crash: set to the [n] of the run that was interrupted

    /** One experiment configuration. */
    record Plan(String strategy, String workload, double readRatio, int threads, double loss) {}

    public static void main(String[] args) throws Exception {
        List<Plan> plans = buildPlans();
        int total = plans.size() * REPEATS;
        System.out.printf("Total runs: %d (about %d minutes), starting at run %d%n",
                total, (total - START_AT + 1) * (WARMUP_SEC + MEASURE_SEC + 3) / 60, START_AT);

        if (START_AT == 1) backupOldResults(); // only clear old results on a fresh start

        JedisPoolConfig poolConfig = new JedisPoolConfig();
        poolConfig.setMaxTotal(64); // enough connections for up to 16 threads
        try (JedisPool pool = new JedisPool(poolConfig, "localhost", 6379)) {
            try (Jedis j = pool.getResource()) {
                j.configSet("save", ""); // no snapshots during runs
            }
            int n = 0;
            for (int repeat = 1; repeat <= REPEATS; repeat++) {  // repeat loop outermost
                for (Plan p : plans) {
                    n++;
                    if (n < START_AT) continue; // skip runs already finished
                    System.out.printf("[%d/%d] %s %s threads=%d loss=%.0f%% repeat=%d%n",
                            n, total, p.strategy(), p.workload(), p.threads(), p.loss() * 100, repeat);
                    Benchmark.Config cfg = new Benchmark.Config(p.workload(), p.threads(), p.readRatio(),
                            WARMUP_SEC, MEASURE_SEC, NUM_ITEMS, repeat);
                    Benchmark.run(factoryFor(p, pool), cfg, pool);
                }
            }
        }
        System.out.println("All runs finished. Results are in results/results.csv");
    }

    static List<Plan> buildPlans() {
        List<Plan> plans = new ArrayList<>();
        String[] all = {"no-cache", "fixed-ttl-5s", "fixed-ttl-300s",
                "invalidate-on-write", "adaptive-ttl-only", "update-aware-ttl"};

        // A. Main comparison: all strategies, both mixes, 8 threads, no loss
        for (String s : all) {
            plans.add(new Plan(s, "95/5", 0.95, 8, 0.0));
            plans.add(new Plan(s, "50/50", 0.50, 8, 0.0));
        }
        // B. Invalidation loss: 95/5, 8 threads, 1% and 5%
        for (double loss : new double[]{0.01, 0.05}) {
            plans.add(new Plan("invalidate-on-write", "95/5", 0.95, 8, loss));
            plans.add(new Plan("update-aware-ttl", "95/5", 0.95, 8, loss));
        }
        // C. Client sweep: 95/5, no loss (8 threads already covered in A)
        for (int threads : new int[]{1, 4, 16}) {
            for (String s : new String[]{"no-cache", "invalidate-on-write", "update-aware-ttl"}) {
                plans.add(new Plan(s, "95/5", 0.95, threads, 0.0));
            }
        }
        return plans;
    }

    static Benchmark.StrategyFactory factoryFor(Plan p, JedisPool pool) {
        UpdateTracker tracker = new UpdateTracker(); // fresh tracker for every run
        return switch (p.strategy()) {
            case "no-cache" -> NoCache::new;
            case "fixed-ttl-5s" -> () -> new FixedTtl(pool, 5, "fixed-ttl-5s");
            case "fixed-ttl-300s" -> () -> new FixedTtl(pool, 300, "fixed-ttl-300s");
            case "invalidate-on-write" -> () -> new InvalidateOnWrite(pool, p.loss());
            case "adaptive-ttl-only" -> () -> new UpdateAwareTtl(pool, tracker, false, p.loss());
            case "update-aware-ttl" -> () -> new UpdateAwareTtl(pool, tracker, true, p.loss());
            default -> throw new IllegalArgumentException("Unknown strategy: " + p.strategy());
        };
    }

    /** Moves any existing results file aside, so test rows don't mix with final results. */
    static void backupOldResults() throws Exception {
        Path results = Paths.get("results", "results.csv");
        if (Files.exists(results)) {
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            Path backup = Paths.get("results", "old-results-" + stamp + ".csv");
            Files.move(results, backup);
            System.out.println("Moved old test results to " + backup);
        }
    }
}