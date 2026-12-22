-- Run as the postgres superuser:
CREATE USER cache WITH PASSWORD 'cache';
CREATE DATABASE cachedb OWNER cache;

-- Then connect to cachedb as user cache and run:
CREATE TABLE items (
                       id      INT PRIMARY KEY,
                       value   TEXT NOT NULL,
                       version BIGINT NOT NULL DEFAULT 0
);