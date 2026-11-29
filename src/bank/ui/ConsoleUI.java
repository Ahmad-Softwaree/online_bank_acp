package bank.ui;

import bank.exception.BankException;
import bank.model.Account;
import bank.model.AccountType;
import bank.model.Money;
import bank.model.Transaction;
import bank.service.Bank;
import bank.service.TransactionSimulator;
import java.util.List;
import java.util.Scanner;

/** Everything the user sees and types in the terminal. */
public class ConsoleUI {

    private final Bank bank;
    private final Scanner scanner = new Scanner(System.in);

    public ConsoleUI(Bank bank) {
        this.bank = bank;
    }

    // ---------------- Main menu ----------------

    public void start() {
        while (true) {
            printMenu(bank.getName(),
                    "Open a new account",
                    "Log in to my account",
                    "Run transaction simulation (multithreading)",
                    "Show all accounts",
                    "Show all transactions",
                    "Run month-end (interest and fees)");

            int choice = readInt("Choose: ");
            switch (choice) {
                case 1 -> openAccount();
                case 2 -> login();
                case 3 -> runSimulation();
                case 4 -> showAllAccounts();
                case 5 -> showTransactions(bank.getAllTransactions());
                case 6 -> runMonthEnd();
                case 0 -> {
                    System.out.println("Goodbye!");
                    return;
                }
                default -> System.out.println("Invalid choice.");
            }
        }
    }

    private void openAccount() {
        System.out.println("Account type:  1. Savings   2. Checking");
        int typeChoice = readInt("Choose: ");
        if (typeChoice != 1 && typeChoice != 2) {
            System.out.println("Invalid account type.");
            return;
        }
        AccountType type = (typeChoice == 1) ? AccountType.SAVINGS : AccountType.CHECKING;

        String name = readText("Owner name: ");
        if (name.isEmpty()) {
            System.out.println("Name cannot be empty.");
            return;
        }
        String pin = readText("Choose a 4-digit PIN: ");
        if (!pin.matches("\\d{4}")) {
            System.out.println("PIN must be exactly 4 digits.");
            return;
        }
        double openingBalance = readDouble("Opening balance: ");

        try {
            Account account = bank.openAccount(type, name, pin, openingBalance);
            System.out.println("Account created. Your account number is " + account.getAccountNumber());
        } catch (BankException e) {
            System.out.println("Error: " + e.getMessage());
        }
    }

    private void login() {
        String number = readText("Account number: ").toUpperCase();
        String pin = readText("PIN: ");
        try {
            Account account = bank.login(number, pin);
            customerMenu(account);
        } catch (BankException e) {
            System.out.println("Error: " + e.getMessage());
        }
    }

    private void runSimulation() {
        int customers = readInt("How many customers at the same time (1-20)? ");
        int each = readInt("How many transactions per customer (1-50)? ");
        if (customers < 1 || customers > 20 || each < 1 || each > 50) {
            System.out.println("Values are out of range.");
            return;
        }
        new TransactionSimulator(bank).run(customers, each);
    }

    private void showAllAccounts() {
        System.out.println();
        System.out.printf("%-8s %-9s %-15s %12s%n", "Number", "Type", "Owner", "Balance");
        for (Account account : bank.getAllAccounts()) {
            System.out.println(account);
        }
        System.out.println("Bank total: " + Money.format(bank.getTotalBalance()));
    }

    private void runMonthEnd() {
        bank.runMonthEnd();
        System.out.println("Month-end done: interest added to savings, fees taken from checking.");
        showAllAccounts();
    }

    // ---------------- Customer menu ----------------

    private void customerMenu(Account account) {
        String number = account.getAccountNumber();
        System.out.println("Welcome, " + account.getOwnerName() + "!");

        while (true) {
            printMenu(number + " (" + account.getType() + ")",
                    "Check balance",
                    "Deposit",
                    "Withdraw",
                    "Transfer",
                    "My transactions");

            int choice = readInt("Choose: ");
            try {
                switch (choice) {
                    case 1 -> System.out.println("Balance: " + Money.format(account.getBalance()));
                    case 2 -> {
                        bank.deposit(number, readDouble("Amount: "));
                        System.out.println("Done. New balance: " + Money.format(account.getBalance()));
                    }
                    case 3 -> {
                        bank.withdraw(number, readDouble("Amount: "));
                        System.out.println("Done. New balance: " + Money.format(account.getBalance()));
                    }
                    case 4 -> {
                        String target = readText("Send to account number: ").toUpperCase();
                        bank.transfer(number, target, readDouble("Amount: "));
                        System.out.println("Done. New balance: " + Money.format(account.getBalance()));
                    }
                    case 5 -> showTransactions(bank.getHistory(number));
                    case 0 -> {
                        System.out.println("Logged out.");
                        return;
                    }
                    default -> System.out.println("Invalid choice.");
                }
            } catch (BankException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    // ---------------- Helpers ----------------

    /** VARARGS: accepts any number of menu options. Option 0 is always "exit". */
    private void printMenu(String title, String... options) {
        System.out.println();
        System.out.println("===== " + title + " =====");
        for (int i = 0; i < options.length; i++) {
            System.out.println((i + 1) + ". " + options[i]);
        }
        System.out.println("0. Exit");
    }

    private void showTransactions(List<Transaction> list) {
        if (list.isEmpty()) {
            System.out.println("No transactions yet.");
            return;
        }
        // show only the newest 20 so the screen stays readable
        int from = Math.max(0, list.size() - 20);
        if (from > 0) {
            System.out.println("(showing the last 20 of " + list.size() + ")");
        }
        for (int i = from; i < list.size(); i++) {
            System.out.println(list.get(i));
        }
    }

    private String readText(String prompt) {
        System.out.print(prompt);
        if (!scanner.hasNextLine()) { // input was closed
            System.out.println();
            System.exit(0);
        }
        return scanner.nextLine().trim();
    }

    private int readInt(String prompt) {
        while (true) {
            try {
                return Integer.parseInt(readText(prompt));
            } catch (NumberFormatException e) {
                System.out.println("Please enter a whole number.");
            }
        }
    }

    private double readDouble(String prompt) {
        while (true) {
            try {
                double value = Double.parseDouble(readText(prompt));
                if (Double.isNaN(value) || Double.isInfinite(value)) {
                    throw new NumberFormatException();
                }
                return value;
            } catch (NumberFormatException e) {
                System.out.println("Please enter a number.");
            }
        }
    }
}
