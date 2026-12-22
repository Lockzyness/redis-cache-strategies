package org.example;

import java.sql.*;

public class DataLoader {
    private static final int BATCH_SIZE = 1000; // rows sent per round trip
    private static final int VALUE_SIZE = 1024; // about 1 KB per value

    public static void main(String[] args) throws Exception {
        // Row count from the program arguments, default 10,000
        int rows = args.length > 0 ? Integer.parseInt(args[0]) : 10_000;
        long start = System.nanoTime();

        try (Connection conn = Db.connect()) {
            conn.setAutoCommit(false); // one transaction for the whole load

            // 1. Empty the table so every load starts clean
            try (Statement st = conn.createStatement()) {
                st.execute("TRUNCATE items");
            }

            // 2. Insert rows in batches
            String sql = "INSERT INTO items (id, value, version) VALUES (?, ?, 0)";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                for (int id = 1; id <= rows; id++) {
                    ps.setInt(1, id);
                    ps.setString(2, makeValue(id));
                    ps.addBatch();
                    if (id % BATCH_SIZE == 0) {
                        ps.executeBatch(); // send every 1,000 rows
                    }
                }
                ps.executeBatch(); // send any leftover rows
            }

            conn.commit();

            // 3. Verify and report
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM items")) {
                rs.next();
                long ms = (System.nanoTime() - start) / 1_000_000;
                System.out.println("Loaded " + rs.getInt(1) + " rows in " + ms + " ms");
            }
        }
    }

    // Same input always gives the same value, so loads are reproducible
    static String makeValue(int id) {
        String prefix = "item-" + id + "-";
        return prefix + "x".repeat(VALUE_SIZE - prefix.length());
    }
}