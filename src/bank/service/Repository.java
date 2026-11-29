package bank.service;

import bank.model.Identifiable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A simple GENERIC store: it can keep any kind of object that has an id.
 * The bank uses Repository<Account>.
 */
public class Repository<T extends Identifiable> {

    private final Map<String, T> items = new LinkedHashMap<>();

    public synchronized void add(T item) {
        items.put(item.getId(), item);
    }

    /** Returns the item, or null if the id is unknown. */
    public synchronized T findById(String id) {
        return items.get(id);
    }

    public synchronized List<T> findAll() {
        return new ArrayList<>(items.values());
    }
}
