package bank.service;

import bank.database.Database;
import bank.exception.AccountNotFoundException;
import bank.exception.BankException;
import bank.exception.InvalidAmountException;
import bank.model.Account;
import bank.model.Transaction;
import bank.model.TransactionType;
import java.util.List;

/**
 * The bank: keeps all accounts and performs every operation.
 * All methods are safe to call from many client threads at the same time,
 * and every change is saved in the database.
 */
public class Bank {

    private static final double MAX_AMOUNT = 1_000_000_000;
    private static final int MAX_NAME_LENGTH = 50;

    private final Database database;
    private final Repository<Account> accounts = new Repository<>();

    public Bank(Database database) throws BankException {
        this.database = database;

        // Bring back the accounts that were saved the last time the server ran
        for (Account account : database.loadAccounts()) {
            accounts.add(account);
        }
    }

    // ---------------- Accounts ----------------

    public Account createAccount(String name, double openingBalance) throws BankException {
        if (name == null || name.isBlank()) {
            throw new BankException("Name cannot be empty");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new BankException("Name is too long (maximum " + MAX_NAME_LENGTH + " characters)");
        }
        if (Double.isNaN(openingBalance) || openingBalance < 0) {
            throw new InvalidAmountException("Opening balance cannot be negative");
        }
        checkMaximum(openingBalance);

        int id = database.insertAccount(name, openingBalance); // MySQL chooses the id
        Account account = new Account(id, name, openingBalance);
        accounts.add(account);
        return account;
    }

    public Account findAccount(int id) throws AccountNotFoundException {
        Account account = accounts.findById(id);
        if (account == null) {
            throw new AccountNotFoundException(id);
        }
        return account;
    }

    public double getBalance(int id) throws BankException {
        return findAccount(id).getBalance();
    }

    // ---------------- Money operations ----------------
    // Each operation holds the account lock(s) from the check until the
    // database write is finished, so two clients can never see or save
    // a half-finished balance.

    /** Returns the new balance. */
    public double deposit(int id, double amount) throws BankException {
        checkAmount(amount);
        Account account = findAccount(id);

        account.lock();
        try {
            double oldBalance = account.getBalance();
            account.deposit(amount);
            try {
                database.record(TransactionType.DEPOSIT, null, id, amount, account);
            } catch (BankException e) {
                account.restoreBalance(oldBalance); // keep memory equal to the database
                throw e;
            }
            return account.getBalance();
        } finally {
            account.unlock();
        }
    }

    /** Returns the new balance. */
    public double withdraw(int id, double amount) throws BankException {
        checkAmount(amount);
        Account account = findAccount(id);

        account.lock();
        try {
            double oldBalance = account.getBalance();
            account.withdraw(amount); // throws InsufficientFundsException if there is not enough money
            try {
                database.record(TransactionType.WITHDRAW, id, null, amount, account);
            } catch (BankException e) {
                account.restoreBalance(oldBalance);
                throw e;
            }
            return account.getBalance();
        } finally {
            account.unlock();
        }
    }

    public void transfer(int srcId, int destId, double amount) throws BankException {
        checkAmount(amount);
        Account from = findAccount(srcId);
        Account to = findAccount(destId);
        if (from == to) {
            throw new BankException("Cannot transfer to the same account");
        }

        // DEADLOCK PREVENTION: always lock the account with the smaller id first.
        // Without this, TRANSFER 1 2 and TRANSFER 2 1 at the same moment
        // could each hold one lock and wait for the other forever.
        Account first = (srcId < destId) ? from : to;
        Account second = (first == from) ? to : from;

        first.lock();
        second.lock();
        try {
            double oldFrom = from.getBalance();
            double oldTo = to.getBalance();
            from.withdraw(amount);
            to.deposit(amount);
            try {
                database.record(TransactionType.TRANSFER, srcId, destId, amount, from, to);
            } catch (BankException e) {
                from.restoreBalance(oldFrom);
                to.restoreBalance(oldTo);
                throw e;
            }
        } finally {
            second.unlock();
            first.unlock();
        }
    }

    // ---------------- History ----------------

    /** The history is read from the database. */
    public List<Transaction> getHistory(int id) throws BankException {
        findAccount(id); // make sure the account exists
        return database.loadHistory(id);
    }

    // ---------------- Validation ----------------

    private void checkAmount(double amount) throws InvalidAmountException {
        if (Double.isNaN(amount) || amount <= 0) {
            throw new InvalidAmountException("Amount must be greater than zero");
        }
        checkMaximum(amount);
    }

    private void checkMaximum(double amount) throws InvalidAmountException {
        if (amount > MAX_AMOUNT) {
            throw new InvalidAmountException("Amount is too large (maximum 1000000000)");
        }
    }
}
