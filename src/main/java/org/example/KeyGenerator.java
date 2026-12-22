package org.example;

import org.apache.commons.math3.distribution.ZipfDistribution;
import org.apache.commons.math3.random.JDKRandomGenerator;

/**
 * Picks item IDs (1..numItems) with a Zipfian distribution:
 * ID 1 is the most popular, ID 2 the next, and so on.
 * Not thread-safe: give each worker thread its own instance.
 */
public class KeyGenerator {
    private final ZipfDistribution zipf;

    public KeyGenerator(int numItems, double skew, int seed) {
        JDKRandomGenerator rng = new JDKRandomGenerator(seed); // seeded so runs are reproducible
        this.zipf = new ZipfDistribution(rng, numItems, skew);
    }

    public int nextKey() {
        return zipf.sample(); // returns a value from 1 to numItems
    }
}