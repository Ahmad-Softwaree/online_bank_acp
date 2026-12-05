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
    private final Bank bank;   // ONE bank shared by all client threads
    // Thread pool: reuses threads, creates a new one when all are busy.
    private final ExecutorService clientPool = Executors.newCachedThreadPool();
    // Numbers the clients 1, 2, 3 ... (atomic = safe to increase from several threads)
    private final AtomicInteger clientCounter = new AtomicInteger();

    public BankServer(Bank bank, int port) {
        this.port = port;
        this.bank = bank;
    }

    /** Program entry point: connects to MySQL, builds the bank and starts listening. */
    public static void main(String[] args) {
        // 1. Which port? Default 5000, or the number given on the command line.
        int port = DEFAULT_PORT;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                System.out.println("Port must be a number, for example: BankServer 5000");
                return;
            }
        }

        // 2. Connect to MySQL and load the saved accounts. Without a database we cannot run.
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

        // 3. Start accepting clients (this call never returns)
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
            clientPool.shutdownNow();   // stop all client threads when the server stops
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
        // A new processor for every client: it stores "who is logged in" for THIS client only.
        private final CommandProcessor processor = new CommandProcessor(bank);

        ClientHandler(Socket socket, int number) {
            this.socket = socket;
            this.number = number;
        }

        /** This method runs on the client's own thread. */
        @Override
        public void run() {
            log("connected from " + socket.getRemoteSocketAddress());

            // try-with-resources: the socket and both streams are closed automatically at the end
            try (Socket client = socket;
                 BufferedReader in = new BufferedReader(
                         new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));  // what the client sends
                 PrintWriter out = new PrintWriter(client.getOutputStream(), true, StandardCharsets.UTF_8)) { // what we send back

                client.setSoTimeout(IDLE_TIMEOUT_MS);   // readLine() fails if the client is silent too long

                // Main loop: one line = one command. readLine() returns null when the client disconnects.
                String line;
                while ((line = in.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty()) {
                        continue;                       // ignore empty lines
                    }
                    if (line.equalsIgnoreCase("QUIT")) {
                        out.println("OK Goodbye");
                        break;                          // leave the loop: the connection is closed
                    }

                    // Run the command. Every error becomes an "ERROR ..." line; the server never crashes.
                    String reply;
                    try {
                        reply = processor.execute(line);
                    } catch (BankException e) {
                        reply = "ERROR " + e.getMessage();
                    } catch (RuntimeException e) {
                        e.printStackTrace();            // a bug in our code: show it on the server only
                        reply = "ERROR Internal server error";
                    }
                    out.println(reply);                 // send the reply to the client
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

        /** Writes a line on the server console, starting with the client number. */
        private void log(String message) {
            System.out.println("[Client " + number + "] " + message);
        }
    }
}
