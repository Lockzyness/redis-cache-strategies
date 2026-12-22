package org.example;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class Db {
    public static final String URL = "jdbc:postgresql://localhost:5432/cachedb";
    public static final String USER = "cache";
    public static final String PASSWORD = "cache";

    private Db() {} // static helper, never instantiated

    public static Connection connect() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }
}