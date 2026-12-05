package bank.client;

import java.io.IOException;
import java.util.Scanner;

/**
 * Console client: connects to the bank server and sends what you type.
 * Open several of these in different terminals to be several customers.
 * The client does not know any banking rules: it only sends lines and prints the replies.
 *
 * Usage: java bank.client.BankClient [host] [port]
 */
public class BankClient {

    /** Program entry point. */
    public static void main(String[] args) {
        // Which server? Default: this computer ("localhost"), port 5000.
        String host = (args.length > 0) ? args[0] : "localhost";
        int port = 5000;
        if (args.length > 1) {
            try {
                port = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                System.out.println("Port must be a number.");
                return;
            }
        }

        // The connection and the keyboard reader are closed automatically at the end.
        try (BankConnection connection = new BankConnection(host, port);
             Scanner keyboard = new Scanner(System.in)) {

            // Welcome text. After login the SERVER sends the list of options.
            System.out.println("Connected to the bank at " + host + ":" + port);
            System.out.println("Please log in or create an account:");
            System.out.println("  LOGIN <username> <password>");
            System.out.println("  REGISTER <username> <password>");
            System.out.println("  HELP   (shows the list again, at any time)");
            System.out.println("  QUIT");
            System.out.println("(after you log in, the bank shows you the options)");

            // Main loop: read a line from the keyboard, send it, print the reply.
            while (true) {
                System.out.print("> ");
                if (!keyboard.hasNextLine()) { // input was closed
                    break;
                }
                String command = keyboard.nextLine().trim();
                if (command.isEmpty()) {
                    continue;                  // ignore empty lines
                }

                // The reply can have several lines (for example the history)
                for (String line : connection.send(command)) {
                    System.out.println(line);
                }
                if (command.equalsIgnoreCase("QUIT")) {
                    break;                     // the server closed the connection: stop
                }
            }

        } catch (IOException e) {
            // Server not started, or the server closed the connection
            System.out.println("Connection problem: " + e.getMessage());
            System.out.println("The server may not be started yet, or it closed your connection.");
            System.out.println("Start the client again to continue.");
        }
    }
}
