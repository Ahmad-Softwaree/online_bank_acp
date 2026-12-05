package bank.service;

import bank.model.Identifiable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A simple GENERIC store: it can keep any kind of object that has an id.
 * The bank uses Repository<Account>.
 *
 * "T extends Identifiable" means: T can be any class, as long as it has getId().
 * Every method is synchronized, so two client threads can never change the
 * map at the same moment (a HashMap is not safe for that).
 */
public class Repository<T extends Identifiable> {

    // id -> object. LinkedHashMap remembers the order in which items were added.
    private final Map<Integer, T> items = new LinkedHashMap<>();

    /** Saves the item under its own id. */
    public synchronized void add(T item) {
        items.put(item.getId(), item);
    }

    /** Returns the item, or null if the id is unknown. */
    public synchronized T findById(int id) {
        return items.get(id);
    }

    /** Returns a COPY of all items, so the caller cannot damage the real map. */
    public synchronized List<T> findAll() {
        return new ArrayList<>(items.values());
    }
}
