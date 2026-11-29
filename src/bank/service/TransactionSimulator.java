package bank.service;

import bank.exception.BankException;
import bank.model.Account;
import bank.model.Money;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Simulates many online customers using the bank AT THE SAME TIME.
 * Each customer is a task running on its own thread (MULTITHREADING).
 * At the end we check that no money was lost or created by mistake.
 */
public class TransactionSimulator {

    private final Bank bank;

    // Atomic variables: safe counters shared by all threads
    private final AtomicInteger successCount = new AtomicInteger();
    private final AtomicInteger failedCount = new AtomicInteger();
    private final AtomicLong netChange = new AtomicLong(); // deposits - withdrawals

    public TransactionSimulator(Bank bank) {
        this.bank = bank;
    }

    public void run(int customers, int transactionsEach) {
        List<Account> accounts = bank.getAllAccounts();
        if (accounts.size() < 2) {
            System.out.println("The simulation needs at least 2 accounts.");
            return;
        }

        double totalBefore = bank.getTotalBalance();
        long startTime = System.currentTimeMillis();

        // Thread pool: one thread per simulated customer
        ExecutorService pool = Executors.newFixedThreadPool(customers);
        for (int i = 1; i <= customers; i++) {
            pool.submit(new CustomerTask("Customer-" + i, accounts, transactionsEach));
        }

        // Wait until all customers have finished
        pool.shutdown();
        try {
            pool.awaitTermination(1, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        long duration = System.currentTimeMillis() - startTime;
        double expected = totalBefore + netChange.get();
        double actual = bank.getTotalBalance();

        System.out.println();
        System.out.println("---------- Simulation Result ----------");
        System.out.println("Customers (threads)   : " + customers);
        System.out.println("Successful            : " + successCount.get());
        System.out.println("Failed                : " + failedCount.get());
        System.out.println("Time                  : " + duration + " ms");
        System.out.println("Bank total before     : " + Money.format(totalBefore));
        System.out.println("Expected total after  : " + Money.format(expected));
        System.out.println("Actual total after    : " + Money.format(actual));
        System.out.println("Money is consistent   : " + (Math.abs(expected - actual) < 0.001 ? "YES" : "NO"));
    }

    /**
     * One simulated customer (member INNER CLASS).
     * Being an inner class, it can use the bank and the counters of the simulator.
     */
    private class CustomerTask implements Runnable {

        private final String customerName;
        private final List<Account> accounts;
        private final int transactionCount;

        CustomerTask(String customerName, List<Account> accounts, int transactionCount) {
            this.customerName = customerName;
            this.accounts = accounts;
            this.transactionCount = transactionCount;
        }

        @Override
        public void run() {
            ThreadLocalRandom random = ThreadLocalRandom.current();

            for (int i = 0; i < transactionCount; i++) {
                String account = randomAccount(random);
                int amount = random.nextInt(1, 21) * 10; // 10, 20, ... 200
                int choice = random.nextInt(3);
                String description = "";

                try {
                    if (choice == 0) {
                        description = "DEPOSIT  " + Money.format(amount) + " to " + account;
                        bank.deposit(account, amount);
                        netChange.addAndGet(amount);
                    } else if (choice == 1) {
                        description = "WITHDRAW " + Money.format(amount) + " from " + account;
                        bank.withdraw(account, amount);
                        netChange.addAndGet(-amount);
                    } else {
                        String other = randomAccount(random);
                        while (other.equals(account)) {
                            other = randomAccount(random);
                        }
                        description = "TRANSFER " + Money.format(amount) + " " + account + " -> " + other;
                        bank.transfer(account, other, amount);
                    }
                    successCount.incrementAndGet();
                    System.out.println("[" + customerName + "] " + description + " : SUCCESS");
                } catch (BankException e) {
                    failedCount.incrementAndGet();
                    System.out.println("[" + customerName + "] " + description + " : FAILED (" + e.getMessage() + ")");
                }

                pause(random.nextInt(10, 50)); // the customer "thinks" for a moment
            }
        }

        private String randomAccount(ThreadLocalRandom random) {
            return accounts.get(random.nextInt(accounts.size())).getAccountNumber();
        }

        private void pause(int milliseconds) {
            try {
                Thread.sleep(milliseconds);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
