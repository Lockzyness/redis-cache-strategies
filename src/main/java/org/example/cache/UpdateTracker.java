package org.example.cache;

import java.util.ArrayDeque;
import java.util.concurrent.ConcurrentHashMap;

/** Remembers recent update times per key, shared by all threads in a run. */
public class UpdateTracker {
    private static final long WINDOW_NS = 60_000_000_000L; // 60 seconds
    private static final int MAX_TRACKED = 5;              // the rule only needs to know "5 or more"

    private final ConcurrentHashMap<Integer, ArrayDeque<Long>> recent = new ConcurrentHashMap<>();

    public void record(int id) {
        long now = System.nanoTime();
        recent.compute(id, (k, q) -> {
            if (q == null) q = new ArrayDeque<>();
            q.addLast(now);
            if (q.size() > MAX_TRACKED) q.removeFirst();
            return q;
        });
    }

    /** Number of updates to this key in the last 60 s (capped at 5). */
    public int recentUpdates(int id) {
        long cutoff = System.nanoTime() - WINDOW_NS;
        int[] count = {0};
        recent.computeIfPresent(id, (k, q) -> {
            q.removeIf(t -> t < cutoff);
            count[0] = q.size();
            return q.isEmpty() ? null : q;
        });
        return count[0];
    }
}