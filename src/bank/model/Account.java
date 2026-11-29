package bank.model;

import bank.exception.InsufficientFundsException;
import bank.exception.InvalidAmountException;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Base class for every bank account (ABSTRACTION).
 * The balance is private and can only change through deposit() and
 * withdraw() (ENCAPSULATION). Each account has its own lock, so many
 * threads can use the same account safely.
 */
public abstract class Account implements Identifiable {

    // static: shared by all accounts, used to create account numbers
    private static int nextNumber = 1001;

    private final String accountNumber;
    private final String ownerName;
    private final String pin;
    private double balance;

    private final ReentrantLock lock = new ReentrantLock();

    protected Account(String ownerName, String pin, double openingBalance) {
        this.accountNumber = generateAccountNumber();
        this.ownerName = ownerName;
        this.pin = pin;
        this.balance = openingBalance;
    }

    /** Second constructor (OVERLOADING): for an account loaded from the database. */
    protected Account(String accountNumber, String ownerName, String pin, double balance) {
        this.accountNumber = accountNumber;
        this.ownerName = ownerName;
        this.pin = pin;
        this.balance = balance;
        skipUsedNumber(accountNumber);
    }

    private static synchronized String generateAccountNumber() {
        return "ACC" + nextNumber++;
    }

    /** Makes sure new accounts never reuse a number that already exists. */
    private static synchronized void skipUsedNumber(String accountNumber) {
        int number = Integer.parseInt(accountNumber.substring(3)); // "ACC1005" -> 1005
        if (number >= nextNumber) {
            nextNumber = number + 1;
        }
    }

    // ---- Each account type must answer these (POLYMORPHISM) ----

    public abstract AccountType getType();

    /** Is this account allowed to take out this amount? */
    protected abstract boolean canWithdraw(double amount);

    /** Money added (+) or removed (-) at the end of each month. */
    public abstract double monthlyChange();

    // ---- Operations ----

    public void deposit(double amount) throws InvalidAmountException {
        checkAmount(amount);
        lock.lock();
        try {
            balance += amount;
        } finally {
            lock.unlock();
        }
    }

    public void withdraw(double amount) throws InvalidAmountException, InsufficientFundsException {
        checkAmount(amount);
        lock.lock();
        try {
            if (!canWithdraw(amount)) {
                throw new InsufficientFundsException(accountNumber);
            }
            balance -= amount;
        } finally {
            lock.unlock();
        }
    }

    private void checkAmount(double amount) throws InvalidAmountException {
        if (amount <= 0) {
            throw new InvalidAmountException();
        }
    }

    public boolean checkPin(String enteredPin) {
        return pin.equals(enteredPin);
    }

    // The bank uses these to hold two accounts at once during a transfer.
    public void lock() {
        lock.lock();
    }

    public void unlock() {
        lock.unlock();
    }

    // ---- Getters ----

    @Override
    public String getId() {
        return accountNumber;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public String getOwnerName() {
        return ownerName;
    }

    /** Needed only to save the account in the database. */
    public String getPin() {
        return pin;
    }

    public double getBalance() {
        lock.lock();
        try {
            return balance;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public String toString() {
        return String.format("%-8s %-9s %-15s %12s",
                accountNumber, getType(), ownerName, Money.format(getBalance()));
    }
}
