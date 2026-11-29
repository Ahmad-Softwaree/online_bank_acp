package bank.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicInteger;

/** One record in the bank's history. It never changes after it is created. */
public class Transaction {

    // AtomicInteger gives every transaction a unique id, even with many threads
    private static final AtomicInteger nextId = new AtomicInteger(1);
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss");

    private final int id;
    private final TransactionType type;
    private final String fromAccount; // null for deposits
    private final String toAccount;   // null for withdrawals
    private final double amount;
    private final TransactionStatus status;
    private final String note;
    private final LocalDateTime time;

    public Transaction(TransactionType type, String fromAccount, String toAccount,
                       double amount, TransactionStatus status, String note) {
        this.id = nextId.getAndIncrement();
        this.type = type;
        this.fromAccount = fromAccount;
        this.toAccount = toAccount;
        this.amount = amount;
        this.status = status;
        this.note = note;
        this.time = LocalDateTime.now();
    }

    /** Second constructor (OVERLOADING): for a transaction loaded from the database. */
    public Transaction(int id, TransactionType type, String fromAccount, String toAccount,
                       double amount, TransactionStatus status, String note, LocalDateTime time) {
        this.id = id;
        this.type = type;
        this.fromAccount = fromAccount;
        this.toAccount = toAccount;
        this.amount = amount;
        this.status = status;
        this.note = (note == null) ? "" : note;
        this.time = time;

        // new transactions must continue after the biggest saved id
        if (id >= nextId.get()) {
            nextId.set(id + 1);
        }
    }

    public int getId() {
        return id;
    }

    public String getFromAccount() {
        return fromAccount;
    }

    public String getToAccount() {
        return toAccount;
    }

    public String getNote() {
        return note;
    }

    public LocalDateTime getTime() {
        return time;
    }

    /** Does this transaction touch the given account? */
    public boolean involves(String accountNumber) {
        return accountNumber.equals(fromAccount) || accountNumber.equals(toAccount);
    }

    public TransactionType getType() {
        return type;
    }

    public double getAmount() {
        return amount;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    @Override
    public String toString() {
        String accounts;
        if (fromAccount != null && toAccount != null) {
            accounts = fromAccount + " -> " + toAccount;
        } else if (fromAccount != null) {
            accounts = fromAccount;
        } else {
            accounts = toAccount;
        }
        String text = String.format("#%-4d %s  %-8s %-19s %12s  %s",
                id, time.format(TIME_FORMAT), type, accounts, Money.format(amount), status);
        return note.isEmpty() ? text : text + "  (" + note + ")";
    }
}
