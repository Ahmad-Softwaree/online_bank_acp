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
 * Every simulated customer is a new user (own username and password) and a thread
 * with its OWN connection: it logs in, deposits money, and then sends random
 * DEPOSIT / WITHDRAW / TRANSFER commands (transfers go to the other customers).
 * At the end it logs in as every customer and checks that no money was lost or
 * created by mistake.
 *
 * Usage: java bank.client.ClientSimulator [customers] [operationsEach] [host] [port]
 */
public class ClientSimulator {

    private static final int START_DEPOSIT = 1000;
    private static final String PASSWORD = "pass1234";

    private final String host;
    private final int port;

    // Atomic variables: safe counters shared by all threads
    private final AtomicInteger successCount = new AtomicInteger();
    private final AtomicInteger failedCount = new AtomicInteger();
    private final AtomicLong netChange = new AtomicLong(); // all deposits - all withdrawals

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

            if (customers < 2 || customers > 100 || operations < 1 || operations > 1000) {
                System.out.println("Use 2-100 customers and 1-1000 operations each.");
                return;
            }
            new ClientSimulator(host, port).run(customers, operations);

        } catch (NumberFormatException e) {
            System.out.println("Usage: ClientSimulator [customers] [operationsEach] [host] [port]");
        }
    }

    public void run(int customers, int operationsEach) {
        try {
            // 1. Create the customers (usernames are unique: they contain a run number)
            String prefix = "sim" + (System.currentTimeMillis() % 1_000_000) + "_";
            List<String> usernames = new ArrayList<>();
            for (int i = 1; i <= customers; i++) {
                String username = prefix + i;
                try (BankConnection connection = new BankConnection(host, port)) {
                    String reply = connection.sendForStatus("REGISTER " + username + " " + PASSWORD);
                    if (!reply.startsWith("OK")) {
                        System.out.println("Cannot create " + username + ": " + reply);
                        return;
                    }
                }
                usernames.add(username);
            }
            System.out.println("Created " + customers + " customers: " + prefix + "1 ... " + prefix + customers);

            // 2. Start all customers at the same time
            long startTime = System.currentTimeMillis();
            ExecutorService pool = Executors.newFixedThreadPool(customers);
            for (int i = 0; i < customers; i++) {
                pool.submit(new CustomerTask(usernames.get(i), usernames, operationsEach));
            }
            pool.shutdown();
            if (!pool.awaitTermination(3, TimeUnit.MINUTES)) {
                System.out.println("Warning: some customers did not finish in time.");
            }
            long duration = System.currentTimeMillis() - startTime;

            // 3. Log in as every customer and add up the money
            double actual = 0;
            for (String username : usernames) {
                try (BankConnection connection = new BankConnection(host, port)) {
                    connection.sendForStatus("LOGIN " + username + " " + PASSWORD);
                    actual += lastNumber(connection.sendForStatus("BALANCE"));
                }
            }
            double expected = netChange.get(); // every account started with 0

            System.out.println();
            System.out.println("---------- Simulation Result ----------");
            System.out.println("Customers (threads)   : " + customers);
            System.out.println("Successful            : " + successCount.get());
            System.out.println("Failed (refused)      : " + failedCount.get());
            System.out.println("Time                  : " + duration + " ms");
            System.out.println("Expected total money  : " + money(expected));
            System.out.println("Actual total money    : " + money(actual));
            System.out.println("Money is consistent   : " + (Math.abs(expected - actual) < 0.001 ? "YES" : "NO"));

        } catch (IOException e) {
            System.out.println("Cannot talk to the server at " + host + ":" + port + " (" + e.getMessage() + ")");
            System.out.println("Is the server running? (run-server.bat)");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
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

        private final String username;
        private final List<String> allUsernames;
        private final int operations;

        CustomerTask(String username, List<String> allUsernames, int operations) {
            this.username = username;
            this.allUsernames = allUsernames;
            this.operations = operations;
        }

        @Override
        public void run() {
            ThreadLocalRandom random = ThreadLocalRandom.current();

            try (BankConnection connection = new BankConnection(host, port)) {
                if (!connection.sendForStatus("LOGIN " + username + " " + PASSWORD).startsWith("OK")) {
                    System.out.println("[" + username + "] could not log in");
                    return;
                }

                // Every customer starts by putting some money in his account
                send(connection, "DEPOSIT " + START_DEPOSIT, START_DEPOSIT);

                for (int i = 0; i < operations; i++) {
                    int amount = random.nextInt(1, 21) * 10; // 10, 20, ... 200
                    int choice = random.nextInt(3);

                    if (choice == 0) {
                        send(connection, "DEPOSIT " + amount, amount);
                    } else if (choice == 1) {
                        send(connection, "WITHDRAW " + amount, -amount);
                    } else {
                        send(connection, "TRANSFER " + randomOtherUser(random) + " " + amount, 0);
                    }
                    Thread.sleep(random.nextInt(5, 20)); // the customer "thinks" for a moment
                }
                connection.sendForStatus("QUIT");

            } catch (IOException e) {
                System.out.println("[" + username + "] connection problem: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        /** Sends one command; if the bank accepts it, the total money changes by moneyChange. */
        private void send(BankConnection connection, String command, int moneyChange) throws IOException {
            String reply = connection.sendForStatus(command);
            if (reply.startsWith("OK")) {
                successCount.incrementAndGet();
                netChange.addAndGet(moneyChange); // a transfer only moves money: change is 0
            } else {
                failedCount.incrementAndGet();
            }
            System.out.println("[" + username + "] " + command + "  ->  " + reply);
        }

        private String randomOtherUser(ThreadLocalRandom random) {
            String other = username;
            while (other.equals(username)) {
                other = allUsernames.get(random.nextInt(allUsernames.size()));
            }
            return other;
        }
    }
}
