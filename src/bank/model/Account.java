package bank.model;

import bank.exception.InsufficientFundsException;
import java.util.concurrent.locks.ReentrantLock;

/**
 * A bank account: id, owner name and balance (the "accounts" table).
 * The balance is private and can only change through deposit() and
 * withdraw() (ENCAPSULATION). Each account has its own lock, so many
 * client threads can use the same account safely.
 */
public class Account implements Identifiable {

    private final int id;
    private final String name;
    private double balance;

    private final ReentrantLock lock = new ReentrantLock();

    public Account(int id, String name, double balance) {
        this.id = id;
        this.name = name;
        this.balance = balance;
    }

    /** The caller has already checked that the amount is valid (see Bank). */
    public void deposit(double amount) {
        lock.lock();
        try {
            balance = roundToCents(balance + amount);
        } finally {
            lock.unlock();
        }
    }

    public void withdraw(double amount) throws InsufficientFundsException {
        lock.lock();
        try {
            if (amount > balance) {
                throw new InsufficientFundsException(id);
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
        return Math.round(value * 100) / 100.0;
    }

    // The bank uses these to hold two accounts at once during a transfer.
    public void lock() {
        lock.lock();
    }

    public void unlock() {
        lock.unlock();
    }

    @Override
    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public double getBalance() {
        lock.lock();
        try {
            return balance;
        } finally {
            lock.unlock();
        }
    }
}
