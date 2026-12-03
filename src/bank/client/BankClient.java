package bank.client;

import java.io.IOException;
import java.util.Scanner;

/**
 * Console client: connects to the bank server and sends what you type.
 * Open several of these in different terminals to be several customers.
 *
 * Usage: java bank.client.BankClient [host] [port]
 */
public class BankClient {

    public static void main(String[] args) {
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

        try (BankConnection connection = new BankConnection(host, port);
             Scanner keyboard = new Scanner(System.in)) {

            System.out.println("Connected to the bank at " + host + ":" + port);
            System.out.println("Please log in or create an account:");
            System.out.println("  LOGIN <username> <password>");
            System.out.println("  REGISTER <username> <password>");
            System.out.println("  HELP   (shows the list again, at any time)");
            System.out.println("  QUIT");
            System.out.println("(after you log in, the bank shows you the options)");

            while (true) {
                System.out.print("> ");
                if (!keyboard.hasNextLine()) { // input was closed
                    break;
                }
                String command = keyboard.nextLine().trim();
                if (command.isEmpty()) {
                    continue;
                }

                for (String line : connection.send(command)) {
                    System.out.println(line);
                }
                if (command.equalsIgnoreCase("QUIT")) {
                    break;
                }
            }

        } catch (IOException e) {
            System.out.println("Connection problem: " + e.getMessage());
            System.out.println("The server may be stopped (run-server.bat), or it closed your connection.");
            System.out.println("Start the client again to continue.");
        }
    }
}
