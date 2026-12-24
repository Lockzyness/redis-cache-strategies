package org.example.cache;

/** Baseline: no cache at all, every request goes to PostgreSQL. */
public class NoCache implements CacheStrategy {
    private final ItemDao dao;

    public NoCache() throws Exception {
        this.dao = new ItemDao();
    }

    @Override
    public Item read(int id) throws Exception {
        return dao.get(id);
    }

    @Override
    public long write(int id, String value) throws Exception {
        return dao.update(id, value);
    }

    @Override
    public String name() {
        return "no-cache";
    }

    @Override
    public void close() throws Exception {
        dao.close();
    }
}
