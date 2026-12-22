package org.example;

import redis.clients.jedis.Jedis;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

public class ConnectionCheck {

    public static void main(String[] args) throws Exception {
        // 1. Redis (Memurai)
        try (Jedis jedis = new Jedis("localhost", 6379)) {
            System.out.println("Redis: " + jedis.ping());
        }

        // 2. PostgreSQL
        try (Connection conn = Db.connect();
             Statement stmt = conn.createStatement()) {

            // Row count
            try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM items")) {
                rs.next();
                System.out.println("PostgreSQL: items has " + rs.getInt(1) + " rows");
            }

            // Data check: id range and average value length
            String check = "SELECT MIN(id), MAX(id), AVG(LENGTH(value)) FROM items";
            try (ResultSet rs = stmt.executeQuery(check)) {
                rs.next();
                System.out.println("ids: " + rs.getInt(1) + " to " + rs.getInt(2)
                        + ", average value length: " + rs.getDouble(3));
            }
        }
    }
}