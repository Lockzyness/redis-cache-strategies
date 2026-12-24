package org.example.cache;

import org.example.Db;

import java.sql.*;

/** The only class that talks to PostgreSQL. One instance per thread. */
public class ItemDao implements AutoCloseable {
    private final Connection conn;
    private final PreparedStatement select;
    private final PreparedStatement update;

    public ItemDao() throws SQLException {
        conn = Db.connect(); // auto-commit is on: each statement commits immediately
        select = conn.prepareStatement(
                "SELECT value, version FROM items WHERE id = ?");
        update = conn.prepareStatement(
                "UPDATE items SET value = ?, version = version + 1 WHERE id = ? RETURNING version");
    }

    public Item get(int id) throws SQLException {
        Counters.DB_QUERIES.incrementAndGet();
        select.setInt(1, id);
        try (ResultSet rs = select.executeQuery()) {
            rs.next();
            return new Item(id, rs.getString(1), rs.getLong(2));
        }
    }

    /** Updates the row and returns its new version. */
    public long update(int id, String value) throws SQLException {
        Counters.DB_QUERIES.incrementAndGet();
        update.setString(1, value);
        update.setInt(2, id);
        try (ResultSet rs = update.executeQuery()) { // RETURNING gives back one row
            rs.next();
            return rs.getLong(1);
        }
    }

    @Override
    public void close() throws SQLException {
        conn.close();
    }
}