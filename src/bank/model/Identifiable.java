package bank.model;

/**
 * Anything that has a unique numeric id (used by the generic Repository).
 * An INTERFACE is a contract: every class that "implements" it must
 * provide a getId() method. Account does.
 */
public interface Identifiable {

    int getId();
}
