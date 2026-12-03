package bank.server;

import bank.exception.BankException;
import bank.exception.InvalidCommandException;
import bank.model.Account;
import bank.model.Transaction;
import bank.service.Bank;
import java.util.List;
import java.util.Locale;

/**
 * Turns one line sent by a client into a bank operation and a reply.
 *
 *   CREATE John 500        DEPOSIT 1 200       WITHDRAW 1 100
 *   TRANSFER 1 2 50        BALANCE 1           HISTORY 1
 *
 * Every reply ends with a line that starts with "OK" or "ERROR"
 * (HISTORY first sends one line per transaction).
 * QUIT is handled by the server, because it closes the connection.
 */
public class CommandProcessor {

    private final Bank bank;

    public CommandProcessor(Bank bank) {
        this.bank = bank;
    }

    public String execute(String line) throws BankException {
        String[] parts = line.trim().split("\\s+");
        String command = parts[0].toUpperCase();

        switch (command) {
            case "CREATE":
                return create(parts);
            case "DEPOSIT":
                checkArguments(parts, 3, "DEPOSIT <accountId> <amount>");
                return "OK New balance: "
                        + money(bank.deposit(parseId(parts[1]), parseAmount(parts[2])));
            case "WITHDRAW":
                checkArguments(parts, 3, "WITHDRAW <accountId> <amount>");
                return "OK New balance: "
                        + money(bank.withdraw(parseId(parts[1]), parseAmount(parts[2])));
            case "TRANSFER":
                return transfer(parts);
            case "BALANCE":
                checkArguments(parts, 2, "BALANCE <accountId>");
                return "OK Balance: " + money(bank.getBalance(parseId(parts[1])));
            case "HISTORY":
                return history(parts);
            default:
                throw new InvalidCommandException("Unknown command '" + parts[0]
                        + "'. Commands: CREATE, DEPOSIT, WITHDRAW, TRANSFER, BALANCE, HISTORY, QUIT");
        }
    }

    // ---------------- Commands ----------------

    private String create(String[] parts) throws BankException {
        // The name may contain spaces, so it is everything between CREATE and the balance
        if (parts.length < 3) {
            throw new InvalidCommandException("Usage: CREATE <name> <balance>");
        }
        String name = String.join(" ", java.util.Arrays.copyOfRange(parts, 1, parts.length - 1));
        double balance = parseAmount(parts[parts.length - 1]);

        Account account = bank.createAccount(name, balance);
        return "OK Account created. ID: " + account.getId();
    }

    private String transfer(String[] parts) throws BankException {
        checkArguments(parts, 4, "TRANSFER <fromId> <toId> <amount>");
        int from = parseId(parts[1]);
        int to = parseId(parts[2]);
        double amount = parseAmount(parts[3]);

        bank.transfer(from, to, amount);
        return "OK Transferred " + money(amount) + " from " + from + " to " + to;
    }

    private String history(String[] parts) throws BankException {
        checkArguments(parts, 2, "HISTORY <accountId>");
        List<Transaction> transactions = bank.getHistory(parseId(parts[1]));

        StringBuilder reply = new StringBuilder();
        for (Transaction transaction : transactions) {
            reply.append(transaction).append('\n');
        }
        reply.append("OK ").append(transactions.size()).append(" transaction(s)");
        return reply.toString();
    }

    // ---------------- Reading the numbers ----------------

    private void checkArguments(String[] parts, int expected, String usage) throws InvalidCommandException {
        if (parts.length != expected) {
            throw new InvalidCommandException("Usage: " + usage);
        }
    }

    private int parseId(String text) throws InvalidCommandException {
        if (!text.matches("\\d{1,9}")) {
            throw new InvalidCommandException("Account id must be a whole number, got '" + text + "'");
        }
        return Integer.parseInt(text);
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
