package bank.server;

import bank.database.Database;
import bank.exception.BankException;
import bank.service.Bank;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The banking server (start this first).
 * It listens on a TCP port and serves many clients at the same time:
 * every connected client is handled by its own thread.
 *
 * Usage: java bank.server.BankServer [port]
 */
public class BankServer {

    private static final int DEFAULT_PORT = 5000;
    private static final int IDLE_TIMEOUT_MS = 5 * 60 * 1000; // disconnect clients silent for 5 minutes

    private final int port;
    private final Bank bank;
    private final ExecutorService clientPool = Executors.newCachedThreadPool();
    private final AtomicInteger clientCounter = new AtomicInteger();

    public BankServer(Bank bank, int port) {
        this.port = port;
        this.bank = bank;
    }

    public static void main(String[] args) {
        int port = DEFAULT_PORT;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                System.out.println("Port must be a number, for example: BankServer 5000");
                return;
            }
        }

        Database database;
        Bank bank;
        try {
            database = Database.connect();
            bank = new Bank(database);
        } catch (BankException e) {
            System.out.println("Cannot start the server: " + e.getMessage());
            return;
        }
        System.out.println("Database connected.");

        // Close the database when the server is stopped with Ctrl+C
        Runtime.getRuntime().addShutdownHook(new Thread(database::close));

        new BankServer(bank, port).start();
    }

    /** Accepts clients forever. */
    public void start() {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("Bank server listening on port " + port + "  (press Ctrl+C to stop)");

            while (true) {
                Socket client = serverSocket.accept();                 // waits for a client
                int number = clientCounter.incrementAndGet();
                clientPool.submit(new ClientHandler(client, number));  // one thread per client
            }
        } catch (IOException e) {
            System.out.println("Server error: " + e.getMessage());
        } finally {
            clientPool.shutdownNow();
        }
    }

    /**
     * Talks to one client (member INNER CLASS: it can use the server's bank).
     * Reads one command per line, sends the reply, until the client sends QUIT.
     * Each client has its own CommandProcessor, which remembers who is logged in.
     */
    private class ClientHandler implements Runnable {

        private final Socket socket;
        private final int number;
        private final CommandProcessor processor = new CommandProcessor(bank);

        ClientHandler(Socket socket, int number) {
            this.socket = socket;
            this.number = number;
        }

        @Override
        public void run() {
            log("connected from " + socket.getRemoteSocketAddress());

            try (Socket client = socket;
                 BufferedReader in = new BufferedReader(
                         new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
                 PrintWriter out = new PrintWriter(client.getOutputStream(), true, StandardCharsets.UTF_8)) {

                client.setSoTimeout(IDLE_TIMEOUT_MS);

                String line;
                while ((line = in.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty()) {
                        continue;
                    }
                    if (line.equalsIgnoreCase("QUIT")) {
                        out.println("OK Goodbye");
                        break;
                    }

                    String reply;
                    try {
                        reply = processor.execute(line);
                    } catch (BankException e) {
                        reply = "ERROR " + e.getMessage();
                    } catch (RuntimeException e) {
                        e.printStackTrace();
                        reply = "ERROR Internal server error";
                    }
                    out.println(reply);
                    // passwords are never written to the log
                    log("[" + processor.who() + "] " + processor.describeForLog(line)
                            + "  ->  " + reply.substring(reply.lastIndexOf('\n') + 1));

                    if (processor.shouldClose()) { // too many wrong passwords
                        break;
                    }
                }
            } catch (IOException e) {
                log("connection problem: " + e.getMessage());
            }
            log("disconnected");
        }

        private void log(String message) {
            System.out.println("[Client " + number + "] " + message);
        }
    }
}
