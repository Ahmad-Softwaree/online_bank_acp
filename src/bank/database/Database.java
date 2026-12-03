package bank.database;

import bank.exception.BankException;
import bank.model.Account;
import bank.model.Transaction;
import bank.model.TransactionType;
import java.io.FileInputStream;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * All JDBC code of the project is in this one class.
 * It uses the two tables required by the assignment:
 *
 *   accounts(id, name, balance)
 *   transactions(id, src, dest, amount, type, timestamp)
 *
 * Every method is synchronized because one Connection is shared by all the
 * client threads, and a Connection must be used by one thread at a time.
 */
public class Database {

    private final Connection connection;

    private Database(Connection connection) {
        this.connection = connection;
    }

    /** Connects to MySQL using the settings in db.properties and prepares the tables. */
    public static Database connect() throws BankException {
        try {
            Properties settings = new Properties();
            try (FileInputStream file = new FileInputStream("db.properties")) {
                settings.load(file);
            }
            String url = settings.getProperty("db.url");
            String name = settings.getProperty("db.name");
            String user = settings.getProperty("db.user");
            String password = settings.getProperty("db.password");

            Class.forName("com.mysql.cj.jdbc.Driver");                                // 1. load the driver
            Connection connection = DriverManager.getConnection(url, user, password); // 2. connect

            Database database = new Database(connection);
            database.createTables(name);                                              // 3. prepare tables
            return database;

        } catch (IOException e) {
            throw new BankException("Cannot read db.properties (" + e.getMessage() + ")");
        } catch (ClassNotFoundException e) {
            throw new BankException("MySQL driver not found. Check the lib folder.");
        } catch (SQLException e) {
            throw new BankException("Cannot connect to MySQL (" + e.getMessage() + ")");
        }
    }

    private void createTables(String databaseName) throws SQLException {
        if (databaseName == null || !databaseName.matches("\\w+")) {
            throw new SQLException("invalid database name in db.properties");
        }
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE DATABASE IF NOT EXISTS " + databaseName);
            statement.execute("USE " + databaseName);
            statement.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS accounts("
                    + "id INTEGER PRIMARY KEY AUTO_INCREMENT, "
                    + "name TEXT, "
                    + "balance REAL)");
            statement.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS transactions("
                    + "id INTEGER PRIMARY KEY AUTO_INCREMENT, "
                    + "src INTEGER, "
                    + "dest INTEGER, "
                    + "amount REAL, "
                    + "type TEXT, "
                    + "timestamp INTEGER)");
        }
    }

    // ---------------- Accounts ----------------

    /** CREATE: insert a new account and return the id that MySQL gave it. */
    public synchronized int insertAccount(String name, double balance) throws BankException {
        String sql = "INSERT INTO accounts (name, balance) VALUES (?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setDouble(2, balance);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        } catch (SQLException e) {
            throw databaseError(e);
        }
    }

    /** READ: load every account (used when the server starts). */
    public synchronized List<Account> loadAccounts() throws BankException {
        List<Account> accounts = new ArrayList<>();
        String sql = "SELECT id, name, balance FROM accounts ORDER BY id";
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {
            while (rs.next()) {
                accounts.add(new Account(rs.getInt("id"), rs.getString("name"), rs.getDouble("balance")));
            }
        } catch (SQLException e) {
            throw databaseError(e);
        }
        return accounts;
    }

    // ---------------- Transactions ----------------

    /**
     * Saves one transaction AND the new balance of every account it changed (VARARGS).
     * Both steps are one database transaction: either everything is saved or nothing.
     * src is null for a deposit, dest is null for a withdrawal.
     */
    public synchronized void record(TransactionType type, Integer src, Integer dest, double amount,
                                    Account... changedAccounts) throws BankException {
        String updateSql = "UPDATE accounts SET balance = ? WHERE id = ?";
        String insertSql = "INSERT INTO transactions (src, dest, amount, type, timestamp) VALUES (?, ?, ?, ?, ?)";
        try {
            connection.setAutoCommit(false);
            try (PreparedStatement update = connection.prepareStatement(updateSql);
                 PreparedStatement insert = connection.prepareStatement(insertSql)) {

                for (Account account : changedAccounts) {            // UPDATE the balances
                    update.setDouble(1, account.getBalance());
                    update.setInt(2, account.getId());
                    update.executeUpdate();
                }

                setNullableInt(insert, 1, src);                      // INSERT the history row
                setNullableInt(insert, 2, dest);
                insert.setDouble(3, amount);
                insert.setString(4, type.name());
                insert.setLong(5, Instant.now().getEpochSecond());
                insert.executeUpdate();

                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw databaseError(e);
        }
    }

    /** READ: all transactions where the account is the source or the destination. */
    public synchronized List<Transaction> loadHistory(int accountId) throws BankException {
        List<Transaction> history = new ArrayList<>();
        String sql = "SELECT id, src, dest, amount, type, timestamp FROM transactions "
                + "WHERE src = ? OR dest = ? ORDER BY id";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, accountId);
            ps.setInt(2, accountId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    history.add(new Transaction(
                            rs.getInt("id"),
                            getNullableInt(rs, "src"),
                            getNullableInt(rs, "dest"),
                            rs.getDouble("amount"),
                            TransactionType.valueOf(rs.getString("type")),
                            rs.getLong("timestamp")));
                }
            }
        } catch (SQLException e) {
            throw databaseError(e);
        }
        return history;
    }

    // ---------------- Closing and helpers ----------------

    public synchronized void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            System.out.println("Database error while closing: " + e.getMessage());
        }
    }

    private static void setNullableInt(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }

    private static Integer getNullableInt(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    private static BankException databaseError(SQLException e) {
        return new BankException("Database error: " + e.getMessage());
    }
}
