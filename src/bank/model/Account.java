package bank.model;

import bank.exception.InsufficientFundsException;
import java.util.concurrent.locks.ReentrantLock;

/**
 * A bank account: id, username, password hash and balance (the "accounts" table).
 * The balance is private and can only change through deposit() and
 * withdraw() (ENCAPSULATION). Each account has its own lock, so many
 * client threads can use the same account safely.
 */
public class Account implements Identifiable {

    private final int id;                  // given by MySQL, never changes
    private volatile String username;      // can be changed by its owner
    private volatile String passwordHash;  // "salt:hash", never the real password
    private double balance;                // only read/written while holding the lock

    // "volatile" on username/passwordHash: when one thread changes them, every
    // other thread sees the new value immediately.

    // One lock per account: two different accounts never wait for each other.
    private final ReentrantLock lock = new ReentrantLock();

    /** Builds an account object (for a new account, or one loaded from the database). */
    public Account(int id, String username, String passwordHash, double balance) {
        this.id = id;
        this.username = username;
        this.passwordHash = passwordHash;
        this.balance = balance;
    }

    /** The caller has already checked that the amount is valid (see Bank). */
    public void deposit(double amount) {
        lock.lock();            // only one thread at a time may change the balance
        try {
            balance = roundToCents(balance + amount);
        } finally {
            lock.unlock();      // "finally" = the lock is released even if an error happens
        }
    }

    /** Takes money out. Throws InsufficientFundsException if the balance is too small. */
    public void withdraw(double amount) throws InsufficientFundsException {
        lock.lock();
        try {
            // The check and the change are inside the same lock, so no other thread
            // can take the money between "is there enough?" and "take it".
            if (amount > balance) {
                throw new InsufficientFundsException();
            }
            balance = roundToCents(balance - amount);
        } finally {
            lock.unlock();
        }
    }

    /** Used only to undo a change when saving it in the database failed. */
    public void restoreBalance(double oldBalance) {
        lock.lock();
        try {
            balance = oldBalance;
        } finally {
            lock.unlock();
        }
    }

    /** Keeps the balance at 2 decimals so tiny floating-point errors do not add up. */
    private static double roundToCents(double value) {
        return Math.round(value * 100) / 100.0; // 10.0000001 -> 10.0
    }

    // The bank uses these to hold two accounts at once during a transfer.
    // ReentrantLock lets the same thread lock again (deposit() locks inside Bank's lock).
    public void lock() {
        lock.lock();
    }

    public void unlock() {
        lock.unlock();
    }

    // ---- Getters and setters ----

    @Override
    public int getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    /** Reading also takes the lock, so we never read a half-finished change. */
    public double getBalance() {
        lock.lock();
        try {
            return balance;
        } finally {
            lock.unlock();
        }
    }
}
