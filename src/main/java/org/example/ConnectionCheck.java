package org.example;

import redis.clients.jedis.Jedis;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

public class ConnectionCheck {

    public static void main(String[] args) throws Exception {
        // 1. Redis (Memurai)
        try (Jedis jedis = new Jedis("localhost", 6379)) {
            System.out.println("Redis: " + jedis.ping());
        }

        // 2. PostgreSQL
        String url = "jdbc:postgresql://localhost:5432/cachedb";
        try (Connection conn = DriverManager.getConnection(url, "cache", "cache");
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM items")) {

            rs.next();
            int count = rs.getInt(1);
            System.out.println("PostgreSQL: items has " + count + " rows");
        }
    }
}