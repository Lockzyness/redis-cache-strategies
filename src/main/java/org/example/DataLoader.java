package org.example;

import java.sql.*;

public class DataLoader {
    private static final int BATCH_SIZE = 1000; // rows sent per round trip
    private static final int VALUE_SIZE = 1024; // about 1 KB per value

    public static void main(String[] args) throws Exception {
        int rows = args.length > 0 ? Integer.parseInt(args[0]) : 10_000;
        load(rows);
    }

    /** Empties the items table and inserts rows 1..rows, all at version 0. */
    public static void load(int rows) throws Exception {
        long start = System.nanoTime();

        try (Connection conn = Db.connect()) {
            conn.setAutoCommit(false); // one transaction for the whole load

            try (Statement st = conn.createStatement()) {
                st.execute("TRUNCATE items");
            }

            String sql = "INSERT INTO items (id, value, version) VALUES (?, ?, 0)";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                for (int id = 1; id <= rows; id++) {
                    ps.setInt(1, id);
                    ps.setString(2, makeValue(id));
                    ps.addBatch();
                    if (id % BATCH_SIZE == 0) {
                        ps.executeBatch();
                    }
                }
                ps.executeBatch(); // any leftover rows
            }

            conn.commit();

            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM items")) {
                rs.next();
                long ms = (System.nanoTime() - start) / 1_000_000;
                System.out.println("Loaded " + rs.getInt(1) + " rows in " + ms + " ms");
            }
        }
    }

    static String makeValue(int id) {
        String prefix = "item-" + id + "-";
        return prefix + "x".repeat(VALUE_SIZE - prefix.length());
    }
}