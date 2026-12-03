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
    private Account user;          // null = nobody is logged in
    private int failedLogins;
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
            return command + " " + parts[1] + " ********";
        }
        if (command.equals("UPDATE") && parts.length >= 2 && parts[1].equalsIgnoreCase("PASSWORD")) {
            return "UPDATE PASSWORD ********";
        }
        return line.trim();
    }

    public String execute(String line) throws BankException {
        String[] parts = line.trim().split("\\s+");
        String command = parts[0].toUpperCase();

        // HELP (or MENU) works at any time, before and after login
        if (command.equals("HELP") || command.equals("MENU")) {
            return menu() + "\nOK Type one of the commands above";
        }
        return (user == null) ? executeLoggedOut(command, parts) : executeLoggedIn(command, parts);
    }

    // ---------------- Before login ----------------

    private String executeLoggedOut(String command, String[] parts) throws BankException {
        switch (command) {
            case "REGISTER":
                checkArguments(parts, 3, "REGISTER <username> <password>");
                user = bank.register(parts[1], parts[2]);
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
                throw new InvalidCommandException("Please LOGIN or REGISTER first");
            default:
                throw unknownCommand(parts[0]);
        }
    }

    private String login(String username, String password) throws BankException {
        try {
            user = bank.login(username, password);
            failedLogins = 0;
            return LOGGED_IN_MENU + "\nOK Welcome back, " + user.getUsername();
        } catch (BankException e) {
            failedLogins++;
            if (failedLogins >= MAX_FAILED_LOGINS) {
                closing = true;
                throw new BankException("Too many failed login attempts. Disconnecting.");
            }
            throw e;
        }
    }

    // ---------------- After login ----------------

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
                checkArguments(parts, 1, "BALANCE");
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
                user = null;
                return LOGGED_OUT_MENU + "\nOK Logged out";
            default:
                throw unknownCommand(parts[0]);
        }
    }

    private String transfer(String[] parts) throws BankException {
        checkArguments(parts, 3, "TRANSFER <username> <amount>");
        Account receiver = bank.findByUsername(parts[1]);
        double amount = parseAmount(parts[2]);

        bank.transfer(user.getId(), receiver.getId(), amount);
        return "OK Transferred " + money(amount) + " to " + receiver.getUsername();
    }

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
        throw new InvalidCommandException("Usage: " + usage);
    }

    /** All the data of the logged-in user. */
    private String profile() throws BankException {
        int count = bank.getHistory(user.getId()).size();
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
            String what;
            if (t.getType() == TransactionType.DEPOSIT) {
                what = "DEPOSIT   +" + money(t.getAmount());
            } else if (t.getType() == TransactionType.WITHDRAW) {
                what = "WITHDRAW  -" + money(t.getAmount());
            } else if (t.getSrc() != null && t.getSrc() == myId) {
                what = "TRANSFER  sent " + money(t.getAmount()) + " to " + bank.usernameOf(t.getDest());
            } else {
                what = "TRANSFER  received " + money(t.getAmount()) + " from " + bank.usernameOf(t.getSrc());
            }
            reply.append('#').append(t.getId()).append(' ').append(t.getTimeText()).append(' ')
                    .append(what).append('\n');
        }
        reply.append("OK ").append(transactions.size()).append(" transaction(s)");
        return reply.toString();
    }

    // ---------------- Helpers ----------------

    private String menu() {
        return (user == null) ? LOGGED_OUT_MENU : LOGGED_IN_MENU;
    }

    private InvalidCommandException unknownCommand(String text) {
        return new InvalidCommandException("Unknown command '" + text + "'. Type HELP to see the commands");
    }

    private void checkArguments(String[] parts, int expected, String usage) throws InvalidCommandException {
        if (parts.length != expected) {
            throw new InvalidCommandException("Usage: " + usage);
        }
    }

    /** Accepts 50, 50.5 or 50.25 (at most 2 decimals). A minus sign is read here and rejected by the Bank. */
    private double parseAmount(String text) throws InvalidCommandException {
        if (!text.matches("-?\\d{1,12}(\\.\\d{1,2})?")) {
            throw new InvalidCommandException(
                    "Amount must be a number with at most 2 decimals (like 50 or 50.25), got '" + text + "'");
        }
        return Double.parseDouble(text);
    }

    private String money(double value) {
        return String.format(Locale.US, "%.2f", value);
    }
}
