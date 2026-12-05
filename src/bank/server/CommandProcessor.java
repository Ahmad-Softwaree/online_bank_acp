package bank.server;

import bank.exception.BankException;
import bank.exception.InvalidCommandException;
import bank.model.Account;
import bank.model.Transaction;
import bank.model.TransactionType;
import bank.service.Bank;
import java.util.List;
import java.util.Locale;

/**
 * One CommandProcessor per connected client. It remembers who is logged in
 * (the "session") and turns each line the client sends into a bank operation.
 *
 * Before login:   REGISTER <username> <password>      LOGIN <username> <password>
 * After login:    DEPOSIT, WITHDRAW, TRANSFER, BALANCE, HISTORY, PROFILE, UPDATE, LOGOUT
 *
 * A logged-in client works only on HIS OWN account: no command takes an account id,
 * so nobody can read or change another user's balance.
 *
 * Every reply ends with a line that starts with "OK" or "ERROR"
 * (some replies send other lines first, such as the history).
 * QUIT is handled by the server, because it closes the connection.
 */
public class CommandProcessor {

    private static final int MAX_FAILED_LOGINS = 5;

    // The two lists of commands. They are shown after login/logout and by HELP.
    // (None of their lines starts with OK or ERROR, so the client knows they are not the final line.)
    private static final String LOGGED_OUT_MENU =
            "Please log in or create an account:\n"
            + "  LOGIN <username> <password>\n"
            + "  REGISTER <username> <password>\n"
            + "  HELP   (shows this list again)\n"
            + "  QUIT";

    private static final String LOGGED_IN_MENU =
            "Options:\n"
            + "  DEPOSIT <amount>\n"
            + "  WITHDRAW <amount>\n"
            + "  TRANSFER <username> <amount>\n"
            + "  BALANCE\n"
            + "  HISTORY\n"
            + "  PROFILE\n"
            + "  UPDATE USERNAME <newUsername>\n"
            + "  UPDATE PASSWORD <currentPassword> <newPassword>\n"
            + "  LOGOUT\n"
            + "  HELP   (shows this list again)\n"
            + "  QUIT";

    private final Bank bank;
    private Account user;          // null = nobody is logged in (this is the "session")
    private int failedLogins;      // wrong passwords so far on this connection
    private boolean closing;       // true after too many wrong passwords

    public CommandProcessor(Bank bank) {
        this.bank = bank;
    }

    /** Should the server close the connection after sending the reply? */
    public boolean shouldClose() {
        return closing;
    }

    /** The logged-in username, for the server log. */
    public String who() {
        return (user == null) ? "-" : user.getUsername();
    }

    /** The command as it may be written in the server log: passwords are hidden. */
    public String describeForLog(String line) {
        String[] parts = line.trim().split("\\s+");
        String command = parts[0].toUpperCase();
        if ((command.equals("LOGIN") || command.equals("REGISTER")) && parts.length >= 2) {
            return command + " " + parts[1] + " ********";   // keep the username, hide the password
        }
        if (command.equals("UPDATE") && parts.length >= 2 && parts[1].equalsIgnoreCase("PASSWORD")) {
            return "UPDATE PASSWORD ********";
        }
        return line.trim();
    }

    /**
     * Runs one command line and returns the reply text.
     * Errors are thrown as BankException; the server turns them into "ERROR ..." lines.
     */
    public String execute(String line) throws BankException {
        // Split the line into words: "DEPOSIT 100" -> ["DEPOSIT", "100"]
        String[] parts = line.trim().split("\\s+");
        String command = parts[0].toUpperCase();   // commands are not case sensitive

        // HELP (or MENU) works at any time, before and after login
        if (command.equals("HELP") || command.equals("MENU")) {
            return menu() + "\nOK Type one of the commands above";
        }
        // Which commands are allowed depends on whether somebody is logged in
        return (user == null) ? executeLoggedOut(command, parts) : executeLoggedIn(command, parts);
    }

    // ---------------- Before login ----------------

    /** Commands for a client that is not logged in: only REGISTER and LOGIN work. */
    private String executeLoggedOut(String command, String[] parts) throws BankException {
        switch (command) {
            case "REGISTER":
                checkArguments(parts, 3, "REGISTER <username> <password>");
                user = bank.register(parts[1], parts[2]);   // a new account; we are logged in right away
                return LOGGED_IN_MENU + "\nOK Account created. You are now logged in as " + user.getUsername();
            case "LOGIN":
                checkArguments(parts, 3, "LOGIN <username> <password>");
                return login(parts[1], parts[2]);
            case "DEPOSIT":
            case "WITHDRAW":
            case "TRANSFER":
            case "BALANCE":
            case "HISTORY":
            case "PROFILE":
            case "UPDATE":
            case "LOGOUT":
                // real commands, but not allowed yet
                throw new InvalidCommandException("Please LOGIN or REGISTER first");
            default:
                throw unknownCommand(parts[0]);
        }
    }

    /** Checks the password; after 5 wrong tries the connection is closed. */
    private String login(String username, String password) throws BankException {
        try {
            user = bank.login(username, password);   // throws if username/password are wrong
            failedLogins = 0;
            return LOGGED_IN_MENU + "\nOK Welcome back, " + user.getUsername();
        } catch (BankException e) {
            failedLogins++;
            if (failedLogins >= MAX_FAILED_LOGINS) {
                closing = true;                      // the server will close the connection
                throw new BankException("Too many failed login attempts. Disconnecting.");
            }
            throw e;                                 // otherwise: just report the wrong password
        }
    }

    // ---------------- After login ----------------

    /** Commands for a logged-in client. Every command works on the client's OWN account (myId). */
    private String executeLoggedIn(String command, String[] parts) throws BankException {
        int myId = user.getId();

        switch (command) {
            case "REGISTER":
            case "LOGIN":
                throw new InvalidCommandException("You are already logged in as " + user.getUsername()
                        + ". Use LOGOUT first");
            case "DEPOSIT":
                checkArguments(parts, 2, "DEPOSIT <amount>");
                return "OK New balance: " + money(bank.deposit(myId, parseAmount(parts[1])));
            case "WITHDRAW":
                checkArguments(parts, 2, "WITHDRAW <amount>");
                return "OK New balance: " + money(bank.withdraw(myId, parseAmount(parts[1])));
            case "TRANSFER":
                return transfer(parts);
            case "BALANCE":
                checkArguments(parts, 1, "BALANCE");   // BALANCE takes no argument: only MY balance
                return "OK Balance: " + money(bank.getBalance(myId));
            case "HISTORY":
                checkArguments(parts, 1, "HISTORY");
                return history();
            case "PROFILE":
                checkArguments(parts, 1, "PROFILE");
                return profile();
            case "UPDATE":
                return update(parts);
            case "LOGOUT":
                user = null;                           // forget the session: back to the login step
                return LOGGED_OUT_MENU + "\nOK Logged out";
            default:
                throw unknownCommand(parts[0]);
        }
    }

    /** TRANSFER <username> <amount>: sends money from me to another user. */
    private String transfer(String[] parts) throws BankException {
        checkArguments(parts, 3, "TRANSFER <username> <amount>");
        Account receiver = bank.findByUsername(parts[1]);   // throws if there is no such user
        double amount = parseAmount(parts[2]);

        bank.transfer(user.getId(), receiver.getId(), amount);
        return "OK Transferred " + money(amount) + " to " + receiver.getUsername();
    }

    /** UPDATE USERNAME <new>  or  UPDATE PASSWORD <current> <new>. */
    private String update(String[] parts) throws BankException {
        String usage = "UPDATE USERNAME <newUsername>  or  UPDATE PASSWORD <currentPassword> <newPassword>";
        if (parts.length < 2) {
            throw new InvalidCommandException("Usage: " + usage);
        }

        if (parts[1].equalsIgnoreCase("USERNAME")) {
            checkArguments(parts, 3, "UPDATE USERNAME <newUsername>");
            bank.changeUsername(user.getId(), parts[2]);
            return "OK Username changed to " + user.getUsername();
        }
        if (parts[1].equalsIgnoreCase("PASSWORD")) {
            checkArguments(parts, 4, "UPDATE PASSWORD <currentPassword> <newPassword>");
            bank.changePassword(user.getId(), parts[2], parts[3]);
            return "OK Password changed";
        }
        throw new InvalidCommandException("Usage: " + usage);   // neither USERNAME nor PASSWORD
    }

    /** All the data of the logged-in user. */
    private String profile() throws BankException {
        int count = bank.getHistory(user.getId()).size();   // number of transactions
        return "Account ID   : " + user.getId() + "\n"
                + "Username     : " + user.getUsername() + "\n"
                + "Balance      : " + money(user.getBalance()) + "\n"
                + "Transactions : " + count + "\n"
                + "OK Profile of " + user.getUsername();
    }

    /** The history of the logged-in user, written from his point of view. */
    private String history() throws BankException {
        int myId = user.getId();
        List<Transaction> transactions = bank.getHistory(myId);

        StringBuilder reply = new StringBuilder();
        for (Transaction t : transactions) {
            // Describe each transaction in words
            String what;
            if (t.getType() == TransactionType.DEPOSIT) {
                what = "DEPOSIT   +" + money(t.getAmount());
            } else if (t.getType() == TransactionType.WITHDRAW) {
                what = "WITHDRAW  -" + money(t.getAmount());
            } else if (t.getSrc() != null && t.getSrc() == myId) {
                // a transfer where I am the sender
                what = "TRANSFER  sent " + money(t.getAmount()) + " to " + bank.usernameOf(t.getDest());
            } else {
                // a transfer where I am the receiver
                what = "TRANSFER  received " + money(t.getAmount()) + " from " + bank.usernameOf(t.getSrc());
            }
            reply.append('#').append(t.getId()).append(' ').append(t.getTimeText()).append(' ')
                    .append(what).append('\n');
        }
        // The last line tells the client that the reply is finished
        reply.append("OK ").append(transactions.size()).append(" transaction(s)");
        return reply.toString();
    }

    // ---------------- Helpers ----------------

    /** The list of commands that fits the current state (logged in or not). */
    private String menu() {
        return (user == null) ? LOGGED_OUT_MENU : LOGGED_IN_MENU;
    }

    private InvalidCommandException unknownCommand(String text) {
        return new InvalidCommandException("Unknown command '" + text + "'. Type HELP to see the commands");
    }

    /** The command must have exactly "expected" words (the command word counts as one). */
    private void checkArguments(String[] parts, int expected, String usage) throws InvalidCommandException {
        if (parts.length != expected) {
            throw new InvalidCommandException("Usage: " + usage);
        }
    }

    /** Accepts 50, 50.5 or 50.25 (at most 2 decimals). A minus sign is read here and rejected by the Bank. */
    private double parseAmount(String text) throws InvalidCommandException {
        // regular expression: optional minus, 1-12 digits, optional "." and 1-2 digits
        // (this also rejects things like 1e3, NaN or 5.123)
        if (!text.matches("-?\\d{1,12}(\\.\\d{1,2})?")) {
            throw new InvalidCommandException(
                    "Amount must be a number with at most 2 decimals (like 50 or 50.25), got '" + text + "'");
        }
        return Double.parseDouble(text);
    }

    /** Shows a number with exactly 2 decimals, for example 50 -> "50.00". */
    private String money(double value) {
        return String.format(Locale.US, "%.2f", value);
    }
}
