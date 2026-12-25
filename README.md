# Update-Aware TTL Caching with Redis (Memurai) and PostgreSQL

SEG2102 Database Management Systems group project, Sunway University.

This project compares cache freshness strategies for a cache-aside setup, with a Redis-compatible
key-value store (Memurai) in front of PostgreSQL. It re-tests the TTL-versus-invalidation comparison
from Mao et al. [1], which was evaluated by simulation, on a real database and cache, and adds an
**update-aware TTL** strategy: invalidate on write, plus a TTL chosen from each key's recent update count.

The tag `v1.0-results` marks the exact code and results used in the report.

## Strategies compared

| Strategy | Behaviour |
|---|---|
| No cache | Every read goes to PostgreSQL |
| Fixed TTL 5 s | Cached copy expires after 5 s |
| Fixed TTL 300 s | Cached copy expires after 300 s |
| Invalidate-on-write | Cache entry deleted on every write, plus a 300 s safety TTL |
| Adaptive TTL only (ablation) | TTL of 2 / 30 / 300 s by update count, no invalidation |
| Update-aware TTL (proposed) | Invalidate on write, plus TTL of 2 s (5 or more updates in the last 60 s), 30 s (1 to 4) or 300 s (none) |

Each item stores a version number that increases on every write. A read is counted as **stale** if it
returns an older version than the newest write that had finished before the read started.

## Environment used for the results

| Item | Version / detail |
|---|---|
| OS | Windows 11 |
| Hardware | Intel Core i3-N300 (8 cores), 16 GB RAM, NVMe SSD; database, cache and client on one machine |
| Database | PostgreSQL 18.3 |
| Cache | Memurai 8.2.3 Developer (Redis 8.2 compatible), port 6379 |
| Language | Java 21, Gradle |
| Libraries | Jedis 5.2.0, PostgreSQL JDBC 42.7.4, Apache Commons Math 3.6.1 (Zipf generator), SLF4J NOP 1.7.36 |

## Setup

### 1. Install the software
- **Java 21** and **IntelliJ IDEA** (the project is a Gradle project; dependencies download automatically).
- **PostgreSQL 18** (any recent version should work).
- **Memurai Developer** on Windows (https://www.memurai.com). It runs as a Windows service on port 6379.
  On Linux or macOS, Redis 8 on `localhost:6379` works the same way.
  Check it is running:
  ```
  memurai-cli ping
  ```
  Expected output: `PONG`. (The free Developer edition stops after 10 days; restart the service if needed.)

### 2. Create the database
Open `psql` as the `postgres` user and run (same statements as `schema.sql`):
```sql
CREATE USER cache WITH PASSWORD 'cache';
CREATE DATABASE cachedb OWNER cache;
\c cachedb cache
CREATE TABLE items (
    id      INT PRIMARY KEY,
    value   TEXT NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);
```
Connection settings are in `src/main/java/org/example/Db.java`
(`jdbc:postgresql://localhost:5432/cachedb`, user `cache`, password `cache`).

### 3. Open the project
Open the repository folder in IntelliJ IDEA and wait for the Gradle sync to finish.

## Running the experiment

1. **Check the connections:** run `org.example.ConnectionCheck`.
   Expected: `Redis: PONG` and the row count of the `items` table.
2. **Run all experiments:** run `org.example.bench.RunAll` (right-click the file, **Run 'RunAll.main()'**).
    - 25 configurations × 3 repeats = 75 runs, about 90 minutes.
    - Before each run the table is reloaded with 10,000 rows (1 KB each) and the cache is emptied.
    - Each run: 10 s warm-up, then 60 s measured.
    - Console output shows progress such as `[12/75] update-aware-ttl 50/50 threads=8 loss=0% repeat=1`,
      followed by one CSV line per run, and ends with `All runs finished. Results are in results/results.csv`.
    - Results are written to `results/results.csv`. An existing results file is moved to
      `results/old-results-<timestamp>.csv` first.
    - To resume after an interruption at run `n`, set `START_AT = n` in `RunAll.java` and run it again.

Keep the computer awake and other programs closed during the runs; results depend on the machine.

### Experiment settings

| Setting | Value |
|---|---|
| Data | 10,000 items, 1 KB values |
| Key popularity | Zipfian, skew 0.99 |
| Read/write mixes | 95/5 (read-heavy) and 50/50 (balanced) |
| Client threads | 8 (main comparison); 1, 4, 8 and 16 (scalability) |
| Invalidation loss | 0%, 1% and 5% of invalidations dropped on purpose (fixed random seed) |
| Timing | 10 s warm-up + 60 s measured, 3 repeats |

## Output

`results/results.csv` has one row per run:

| Column | Meaning |
|---|---|
| strategy, workload, threads, repeat | Configuration (a `-loss1pct` / `-loss5pct` suffix marks the loss test) |
| throughput_ops | Operations per second |
| read_mean_ms, read_p95_ms | Read latency, mean and 95th percentile |
| write_mean_ms, write_p95_ms | Write latency, mean and 95th percentile |
| hit_rate_pct | Cache hit rate (blank for no cache) |
| stale_rate_pct | Percentage of reads that returned stale data |
| db_qps | Database queries per second (reads and writes) |
| redis_mem_bytes | Memory used by the cache |
| errors | Failed operations (0 in every run) |

The `figures/` folder contains the charts and `tables.md` (mean ± standard deviation over the
3 repeats), produced from `results/results.csv`. The `screenshots/` folder shows the start and end of
the final run.

## Repository structure

```
src/main/java/org/example/         Db, DataLoader, KeyGenerator, ConnectionCheck, ZipfCheck
src/main/java/org/example/cache/   Cache strategies (NoCache, FixedTtl, InvalidateOnWrite, UpdateAwareTtl, ...)
src/main/java/org/example/bench/   Benchmark (one run) and RunAll (full experiment)
results/results.csv                Raw results of the final run
figures/                           Charts and summary tables
screenshots/                       Execution screenshots
schema.sql                         Database setup
```

## Reference

[1] Z. Mao, R. Iyer, S. Shenker, and I. Stoica, "Revisiting cache freshness for emerging real-time
applications," in *Proc. 23rd ACM Workshop on Hot Topics in Networks (HotNets)*, Irvine, CA, USA, 2024,
doi: 10.1145/3696348.3696858.