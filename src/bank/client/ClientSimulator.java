package bank.client;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Simulates many online customers using the bank AT THE SAME TIME.
 * Every simulated customer is a thread with its OWN connection to the server
 * and sends random DEPOSIT / WITHDRAW / TRANSFER commands to the same few accounts.
 * At the end it checks that no money was lost or created by mistake.
 *
 * Usage: java bank.client.ClientSimulator [customers] [operationsEach] [host] [port]
 */
public class ClientSimulator {

    private static final int ACCOUNT_COUNT = 5;
    private static final int START_BALANCE = 1000;

    private final String host;
    private final int port;

    // Atomic variables: safe counters shared by all threads
    private final AtomicInteger successCount = new AtomicInteger();
    private final AtomicInteger failedCount = new AtomicInteger();
    private final AtomicLong netChange = new AtomicLong(); // deposits - withdrawals

    public ClientSimulator(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public static void main(String[] args) {
        try {
            int customers = (args.length > 0) ? Integer.parseInt(args[0]) : 10;
            int operations = (args.length > 1) ? Integer.parseInt(args[1]) : 20;
            String host = (args.length > 2) ? args[2] : "localhost";
            int port = (args.length > 3) ? Integer.parseInt(args[3]) : 5000;

            if (customers < 1 || customers > 100 || operations < 1 || operations > 1000) {
                System.out.println("Use 1-100 customers and 1-1000 operations each.");
                return;
            }
            new ClientSimulator(host, port).run(customers, operations);

        } catch (NumberFormatException e) {
            System.out.println("Usage: ClientSimulator [customers] [operationsEach] [host] [port]");
        }
    }

    public void run(int customers, int operationsEach) {
        try (BankConnection setup = new BankConnection(host, port)) {

            // 1. Create a few accounts that all customers will share
            List<Integer> accountIds = new ArrayList<>();
            for (int i = 1; i <= ACCOUNT_COUNT; i++) {
                String reply = setup.sendForStatus("CREATE Sim-" + i + " " + START_BALANCE);
                accountIds.add((int) lastNumber(reply));
            }
            System.out.println("Created accounts " + accountIds + " with " + START_BALANCE + " each.");
            double totalBefore = totalBalance(setup, accountIds);

            // 2. Start all customers at the same time
            long startTime = System.currentTimeMillis();
            ExecutorService pool = Executors.newFixedThreadPool(customers);
            for (int i = 1; i <= customers; i++) {
                pool.submit(new CustomerTask("Customer-" + i, accountIds, operationsEach));
            }
            pool.shutdown();
            if (!pool.awaitTermination(2, TimeUnit.MINUTES)) {
                System.out.println("Warning: some customers did not finish in time.");
            }
            long duration = System.currentTimeMillis() - startTime;

            // 3. Check the money
            double expected = totalBefore + netChange.get();
            double actual = totalBalance(setup, accountIds);

            System.out.println();
            System.out.println("---------- Simulation Result ----------");
            System.out.println("Customers (threads)   : " + customers);
            System.out.println("Successful            : " + successCount.get());
            System.out.println("Failed (refused)      : " + failedCount.get());
            System.out.println("Time                  : " + duration + " ms");
            System.out.println("Total money before    : " + money(totalBefore));
            System.out.println("Expected total after  : " + money(expected));
            System.out.println("Actual total after    : " + money(actual));
            System.out.println("Money is consistent   : " + (Math.abs(expected - actual) < 0.001 ? "YES" : "NO"));

        } catch (IOException e) {
            System.out.println("Cannot talk to the server at " + host + ":" + port + " (" + e.getMessage() + ")");
            System.out.println("Is the server running? (run-server.bat)");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private double totalBalance(BankConnection connection, List<Integer> accountIds) throws IOException {
        double total = 0;
        for (int id : accountIds) {
            total += lastNumber(connection.sendForStatus("BALANCE " + id));
        }
        return total;
    }

    /** Reads the number at the end of a reply such as "OK Balance: 1250.00". */
    private double lastNumber(String reply) {
        return Double.parseDouble(reply.substring(reply.lastIndexOf(' ') + 1));
    }

    private String money(double value) {
        return String.format(Locale.US, "%.2f", value);
    }

    /**
     * One simulated customer (member INNER CLASS).
     * It can use the counters of the simulator.
     */
    private class CustomerTask implements Runnable {

        private final String customerName;
        private final List<Integer> accountIds;
        private final int operations;

        CustomerTask(String customerName, List<Integer> accountIds, int operations) {
            this.customerName = customerName;
            this.accountIds = accountIds;
            this.operations = operations;
        }

        @Override
        public void run() {
            ThreadLocalRandom random = ThreadLocalRandom.current();

            try (BankConnection connection = new BankConnection(host, port)) {
                for (int i = 0; i < operations; i++) {
                    int account = randomAccount(random);
                    int amount = random.nextInt(1, 21) * 10; // 10, 20, ... 200
                    int choice = random.nextInt(3);

                    String command;
                    if (choice == 0) {
                        command = "DEPOSIT " + account + " " + amount;
                    } else if (choice == 1) {
                        command = "WITHDRAW " + account + " " + amount;
                    } else {
                        int other = randomAccount(random);
                        while (other == account) {
                            other = randomAccount(random);
                        }
                        command = "TRANSFER " + account + " " + other + " " + amount;
                    }

                    String reply = connection.sendForStatus(command);
                    if (reply.startsWith("OK")) {
                        successCount.incrementAndGet();
                        if (choice == 0) {
                            netChange.addAndGet(amount);
                        } else if (choice == 1) {
                            netChange.addAndGet(-amount);
                        }
                    } else {
                        failedCount.incrementAndGet();
                    }
                    System.out.println("[" + customerName + "] " + command + "  ->  " + reply);

                    Thread.sleep(random.nextInt(5, 20)); // the customer "thinks" for a moment
                }
                connection.sendForStatus("QUIT");

            } catch (IOException e) {
                System.out.println("[" + customerName + "] connection problem: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        private int randomAccount(ThreadLocalRandom random) {
            return accountIds.get(random.nextInt(accountIds.size()));
        }
    }
}
