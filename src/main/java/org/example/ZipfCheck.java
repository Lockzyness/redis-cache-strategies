package org.example;

public class ZipfCheck {
    public static void main(String[] args) {
        int numItems = 10_000;
        int draws = 100_000;
        KeyGenerator gen = new KeyGenerator(numItems, 0.99, 42);

        int[] counts = new int[numItems + 1]; // index = item ID
        for (int i = 0; i < draws; i++) {
            counts[gen.nextKey()]++;
        }

        int top10 = 0;
        for (int id = 1; id <= 10; id++) {
            top10 += counts[id];
        }

        System.out.println("Item 1 share: " + (100.0 * counts[1] / draws) + "%");
        System.out.println("Top 10 items share: " + (100.0 * top10 / draws) + "%");
        System.out.println("Item 5000 count: " + counts[5000]);
    }
}