package bank.database;

import bank.model.Account;
import bank.model.AccountType;
import bank.model.CheckingAccount;
import bank.model.SavingsAccount;
import bank.model.Transaction;
import bank.model.TransactionStatus;
import bank.model.TransactionType;
import java.io.FileInputStream;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * All JDBC code of the project is in this one class.
 * It saves accounts and transactions in MySQL and loads them again at startup.
 *
 * Every method is synchronized because one Connection is shared by all the
 * threads of the simulation, and a Connection must be used by one thread at a time.
 */
public class Database {

    private final Connection connection;

    private Database(Connection connection) {
        this.connection = connection;
    }

    /**
     * Connects to MySQL using the settings in db.properties.
     * Returns null if the connection fails, so the program can still run in memory.
     */
    public static Database connect() {
        try {
            Properties settings = new Properties();
            try (FileInputStream file = new FileInputStream("db.properties")) {
                settings.load(file);
            }
            String url = settings.getProperty("db.url");
            String name = settings.getProperty("db.name");
            String user = settings.getProperty("db.user");
            String password = settings.getProperty("db.password");

            Class.forName("com.mysql.cj.jdbc.Driver");                               // 1. load the driver
            Connection connection = DriverManager.getConnection(url, user, password); // 2. connect

            Database database = new Database(connection);
            database.createTables(name);                                              // 3. prepare tables
            System.out.println("Database connected: " + name);
            return database;

        } catch (IOException e) {
            System.out.println("Database: cannot read db.properties (" + e.getMessage() + ")");
        } catch (ClassNotFoundException e) {
            System.out.println("Database: MySQL driver not found. Check the lib folder.");
        } catch (SQLException e) {
            System.out.println("Database: cannot connect (" + e.getMessage() + ")");
        }
        System.out.println("Running WITHOUT a database: data will not be saved.");
        return null;
    }

    private void createTables(String databaseName) throws SQLException {
        if (databaseName == null || !databaseName.matches("\\w+")) {
            throw new SQLException("invalid database name in db.properties");
        }
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE DATABASE IF NOT EXISTS " + databaseName);
            statement.execute("USE " + databaseName);
            statement.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS accounts ("
                    + "account_number VARCHAR(10) PRIMARY KEY, "
                    + "type VARCHAR(10) NOT NULL, "
                    + "owner_name VARCHAR(50) NOT NULL, "
                    + "pin VARCHAR(4) NOT NULL, "
                    + "balance DOUBLE NOT NULL)");
            statement.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS transactions ("
                    + "id INT PRIMARY KEY, "
                    + "type VARCHAR(10) NOT NULL, "
                    + "from_account VARCHAR(10), "
                    + "to_account VARCHAR(10), "
                    + "amount DOUBLE NOT NULL, "
                    + "status VARCHAR(10) NOT NULL, "
                    + "note VARCHAR(100), "
                    + "created_at DATETIME NOT NULL)");
        }
    }

    // ---------------- Accounts ----------------

    /** CREATE: insert a new account. */
    public synchronized void saveAccount(Account account) {
        String sql = "INSERT INTO accounts (account_number, type, owner_name, pin, balance) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, account.getAccountNumber());
            ps.setString(2, account.getType().name());
            ps.setString(3, account.getOwnerName());
            ps.setString(4, account.getPin());
            ps.setDouble(5, account.getBalance());
            ps.executeUpdate();
        } catch (SQLException e) {
            printError(e);
        }
    }

    /** UPDATE: store the new balance of an account. */
    public synchronized void saveBalance(String accountNumber, double balance) {
        String sql = "UPDATE accounts SET balance = ? WHERE account_number = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setDouble(1, balance);
            ps.setString(2, accountNumber);
            ps.executeUpdate();
        } catch (SQLException e) {
            printError(e);
        }
    }

    /** READ: load every account. */
    public synchronized List<Account> loadAccounts() {
        List<Account> accounts = new ArrayList<>();
        String sql = "SELECT account_number, type, owner_name, pin, balance FROM accounts ORDER BY account_number";
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {
            while (rs.next()) {
                String number = rs.getString("account_number");
                String owner = rs.getString("owner_name");
                String pin = rs.getString("pin");
                double balance = rs.getDouble("balance");

                if (AccountType.valueOf(rs.getString("type")) == AccountType.SAVINGS) {
                    accounts.add(new SavingsAccount(number, owner, pin, balance));
                } else {
                    accounts.add(new CheckingAccount(number, owner, pin, balance));
                }
            }
        } catch (SQLException e) {
            printError(e);
        }
        return accounts;
    }

    // ---------------- Transactions ----------------

    /** CREATE: insert one transaction record. */
    public synchronized void saveTransaction(Transaction transaction) {
        String sql = "INSERT INTO transactions (id, type, from_account, to_account, amount, status, note, created_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, transaction.getId());
            ps.setString(2, transaction.getType().name());
            ps.setString(3, transaction.getFromAccount());
            ps.setString(4, transaction.getToAccount());
            ps.setDouble(5, transaction.getAmount());
            ps.setString(6, transaction.getStatus().name());
            ps.setString(7, transaction.getNote());
            ps.setTimestamp(8, Timestamp.valueOf(transaction.getTime()));
            ps.executeUpdate();
        } catch (SQLException e) {
            printError(e);
        }
    }

    /** READ: load the whole transaction history. */
    public synchronized List<Transaction> loadTransactions() {
        List<Transaction> transactions = new ArrayList<>();
        String sql = "SELECT id, type, from_account, to_account, amount, status, note, created_at "
                + "FROM transactions ORDER BY id";
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {
            while (rs.next()) {
                transactions.add(new Transaction(
                        rs.getInt("id"),
                        TransactionType.valueOf(rs.getString("type")),
                        rs.getString("from_account"),
                        rs.getString("to_account"),
                        rs.getDouble("amount"),
                        TransactionStatus.valueOf(rs.getString("status")),
                        rs.getString("note"),
                        rs.getTimestamp("created_at").toLocalDateTime()));
            }
        } catch (SQLException e) {
            printError(e);
        }
        return transactions;
    }

    // ---------------- Closing ----------------

    public synchronized void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            printError(e);
        }
    }

    private void printError(SQLException e) {
        System.out.println("Database error: " + e.getMessage());
    }
}
