package bank.service;

import bank.database.Database;
import bank.exception.AccountNotFoundException;
import bank.exception.BankException;
import bank.exception.InvalidAmountException;
import bank.model.Account;
import bank.model.AccountType;
import bank.model.CheckingAccount;
import bank.model.SavingsAccount;
import bank.model.Transaction;
import bank.model.TransactionStatus;
import bank.model.TransactionType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The bank: keeps all accounts and performs every transaction.
 * All methods are safe to call from many threads at the same time.
 * If a database is given, every change is also saved in MySQL.
 */
public class Bank {

    private final String name;
    private final Database database; // null = no database, memory only
    private final Repository<Account> accounts = new Repository<>();
    private final List<Transaction> transactions = Collections.synchronizedList(new ArrayList<>());

    public Bank(String name, Database database) {
        this.name = name;
        this.database = database;

        // Bring back everything that was saved the last time the program ran
        if (database != null) {
            for (Account account : database.loadAccounts()) {
                accounts.add(account);
            }
            transactions.addAll(database.loadTransactions());
        }
    }

    public String getName() {
        return name;
    }

    // ---------------- Accounts ----------------

    public Account openAccount(AccountType type, String ownerName, String pin, double openingBalance)
            throws InvalidAmountException {
        if (openingBalance < 0) {
            throw new InvalidAmountException();
        }
        Account account;
        if (type == AccountType.SAVINGS) {
            account = new SavingsAccount(ownerName, pin, openingBalance);
        } else {
            account = new CheckingAccount(ownerName, pin, openingBalance);
        }
        accounts.add(account);
        if (database != null) {
            database.saveAccount(account);
        }
        return account;
    }

    public Account findAccount(String accountNumber) throws AccountNotFoundException {
        Account account = accounts.findById(accountNumber);
        if (account == null) {
            throw new AccountNotFoundException(accountNumber);
        }
        return account;
    }

    public Account login(String accountNumber, String pin) throws BankException {
        Account account = findAccount(accountNumber);
        if (!account.checkPin(pin)) {
            throw new BankException("Wrong PIN");
        }
        return account;
    }

    public List<Account> getAllAccounts() {
        return accounts.findAll();
    }

    public double getTotalBalance() {
        double total = 0;
        for (Account account : accounts.findAll()) {
            total += account.getBalance();
        }
        return total;
    }

    // ---------------- Transactions ----------------
    // Each operation holds the account lock until it has also been recorded,
    // so the balances saved in the database are always in the right order.

    public void deposit(String accountNumber, double amount) throws BankException {
        Account account = findAccount(accountNumber);
        account.lock();
        try {
            account.deposit(amount);
            record(TransactionType.DEPOSIT, null, accountNumber, amount, TransactionStatus.SUCCESS, "", account);
        } catch (BankException e) {
            record(TransactionType.DEPOSIT, null, accountNumber, amount, TransactionStatus.FAILED, e.getMessage());
            throw e;
        } finally {
            account.unlock();
        }
    }

    public void withdraw(String accountNumber, double amount) throws BankException {
        Account account = findAccount(accountNumber);
        account.lock();
        try {
            account.withdraw(amount);
            record(TransactionType.WITHDRAW, accountNumber, null, amount, TransactionStatus.SUCCESS, "", account);
        } catch (BankException e) {
            record(TransactionType.WITHDRAW, accountNumber, null, amount, TransactionStatus.FAILED, e.getMessage());
            throw e;
        } finally {
            account.unlock();
        }
    }

    public void transfer(String fromNumber, String toNumber, double amount) throws BankException {
        Account from = findAccount(fromNumber);
        Account to = findAccount(toNumber);
        if (from == to) {
            throw new BankException("Cannot transfer to the same account");
        }

        // DEADLOCK PREVENTION: always lock the smaller account number first.
        // Without this, A->B and B->A at the same time could wait on each other forever.
        Account first = fromNumber.compareTo(toNumber) < 0 ? from : to;
        Account second = (first == from) ? to : from;

        first.lock();
        second.lock();
        try {
            from.withdraw(amount);
            to.deposit(amount);
            record(TransactionType.TRANSFER, fromNumber, toNumber, amount, TransactionStatus.SUCCESS, "", from, to);
        } catch (BankException e) {
            record(TransactionType.TRANSFER, fromNumber, toNumber, amount, TransactionStatus.FAILED, e.getMessage());
            throw e;
        } finally {
            second.unlock();
            first.unlock();
        }
    }

    /**
     * End of month: every account applies its own rule (POLYMORPHISM).
     * Savings accounts receive interest, checking accounts pay a fee.
     */
    public void runMonthEnd() {
        for (Account account : accounts.findAll()) {
            String number = account.getAccountNumber();
            account.lock();
            try {
                double change = account.monthlyChange();
                try {
                    if (change > 0) {
                        account.deposit(change);
                        record(TransactionType.INTEREST, null, number, change, TransactionStatus.SUCCESS, "", account);
                    } else if (change < 0) {
                        account.withdraw(-change);
                        record(TransactionType.FEE, number, null, -change, TransactionStatus.SUCCESS, "", account);
                    }
                } catch (BankException e) {
                    record(TransactionType.FEE, number, null, Math.abs(change), TransactionStatus.FAILED, e.getMessage());
                }
            } finally {
                account.unlock();
            }
        }
    }

    /**
     * Adds a transaction to the history and saves it in the database,
     * together with the new balance of every account that changed (VARARGS).
     */
    private void record(TransactionType type, String from, String to, double amount,
                        TransactionStatus status, String note, Account... changedAccounts) {
        Transaction transaction = new Transaction(type, from, to, amount, status, note);
        transactions.add(transaction);

        if (database != null) {
            for (Account account : changedAccounts) {
                database.saveBalance(account.getAccountNumber(), account.getBalance());
            }
            database.saveTransaction(transaction);
        }
    }

    // ---------------- History ----------------

    public List<Transaction> getAllTransactions() {
        synchronized (transactions) {
            return new ArrayList<>(transactions);
        }
    }

    public List<Transaction> getHistory(String accountNumber) {
        List<Transaction> result = new ArrayList<>();
        for (Transaction transaction : getAllTransactions()) {
            if (transaction.involves(accountNumber)) {
                result.add(transaction);
            }
        }
        return result;
    }
}
