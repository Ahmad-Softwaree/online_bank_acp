package bank.service;

import bank.database.Database;
import bank.exception.AccountNotFoundException;
import bank.exception.BankException;
import bank.exception.InvalidAmountException;
import bank.model.Account;
import bank.model.Transaction;
import bank.model.TransactionType;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The bank: keeps all accounts and performs every operation.
 * All methods are safe to call from many client threads at the same time,
 * and every change is saved in the database.
 */
public class Bank {

    private static final double MAX_AMOUNT = 1_000_000_000;

    private final Database database;
    private final Repository<Account> accounts = new Repository<>();

    // username (lower case) -> account. Usernames are not case sensitive.
    private final Map<String, Account> usernames = new ConcurrentHashMap<>();

    // Held while a username is created or changed, so two clients can never take the same name.
    private final Object usernameLock = new Object();

    public Bank(Database database) throws BankException {
        this.database = database;

        // Bring back the accounts that were saved the last time the server ran
        for (Account account : database.loadAccounts()) {
            accounts.add(account);
            usernames.put(account.getUsername().toLowerCase(Locale.ROOT), account);
        }
    }

    // ---------------- Register, login, update ----------------

    /** Creates a new account (balance 0). The username must be unique. */
    public Account register(String username, String password) throws BankException {
        String name = checkUsername(username);
        checkPassword(password);
        String hash = PasswordHasher.hash(password); // slow on purpose, so done before taking the lock

        synchronized (usernameLock) {
            if (usernames.containsKey(name)) {
                throw new BankException("Username '" + name + "' is already taken");
            }
            int id = database.insertAccount(name, hash); // MySQL chooses the id
            Account account = new Account(id, name, hash, 0);
            accounts.add(account);
            usernames.put(name, account);
            return account;
        }
    }

    /** Returns the account if the username and password are right. */
    public Account login(String username, String password) throws BankException {
        Account account = (username == null) ? null : usernames.get(username.toLowerCase(Locale.ROOT));

        // The same message for "no such user" and "wrong password": do not help guessers
        if (account == null || !PasswordHasher.matches(password, account.getPasswordHash())) {
            throw new BankException("Wrong username or password");
        }
        return account;
    }

    public void changeUsername(int id, String newUsername) throws BankException {
        String name = checkUsername(newUsername);
        Account account = findAccount(id);

        synchronized (usernameLock) {
            String oldName = account.getUsername();
            if (name.equals(oldName)) {
                throw new BankException("That is already your username");
            }
            if (usernames.containsKey(name)) {
                throw new BankException("Username '" + name + "' is already taken");
            }
            database.updateUsername(id, name);
            usernames.remove(oldName.toLowerCase(Locale.ROOT));
            usernames.put(name, account);
            account.setUsername(name);
        }
    }

    public void changePassword(int id, String currentPassword, String newPassword) throws BankException {
        Account account = findAccount(id);
        if (!PasswordHasher.matches(currentPassword, account.getPasswordHash())) {
            throw new BankException("Current password is wrong");
        }
        checkPassword(newPassword);

        String hash = PasswordHasher.hash(newPassword);
        database.updatePassword(id, hash);
        account.setPasswordHash(hash);
    }

    // ---------------- Finding accounts ----------------

    public Account findAccount(int id) throws AccountNotFoundException {
        Account account = accounts.findById(id);
        if (account == null) {
            throw new AccountNotFoundException(id);
        }
        return account;
    }

    public Account findByUsername(String username) throws AccountNotFoundException {
        Account account = usernames.get(username.toLowerCase(Locale.ROOT));
        if (account == null) {
            throw new AccountNotFoundException(username);
        }
        return account;
    }

    /** The current username of an account (used to show names in the history). */
    public String usernameOf(Integer id) {
        if (id == null) {
            return "?";
        }
        Account account = accounts.findById(id);
        return (account == null) ? "?" : account.getUsername();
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
            throw new BankException("Cannot transfer to your own account");
        }

        // DEADLOCK PREVENTION: always lock the account with the smaller id first.
        // Without this, two users sending money to each other at the same moment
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

    /** Returns the username in lower case, or throws if it is not allowed. */
    private String checkUsername(String username) throws BankException {
        if (username == null || !username.matches("[A-Za-z0-9_]{3,20}")) {
            throw new BankException("Username must be 3-20 characters: letters, digits or underscore");
        }
        return username.toLowerCase(Locale.ROOT);
    }

    private void checkPassword(String password) throws BankException {
        if (password == null || password.length() < 4 || password.length() > 30 || password.matches(".*\\s.*")) {
            throw new BankException("Password must be 4-30 characters without spaces");
        }
    }

    private void checkAmount(double amount) throws InvalidAmountException {
        if (Double.isNaN(amount) || amount <= 0) {
            throw new InvalidAmountException("Amount must be greater than zero");
        }
        if (amount > MAX_AMOUNT) {
            throw new InvalidAmountException("Amount is too large (maximum 1000000000)");
        }
    }
}
