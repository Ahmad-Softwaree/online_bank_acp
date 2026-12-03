package bank.model;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * One row of the "transactions" table. It never changes after it is created.
 * src or dest is null when there is no account on that side:
 * a DEPOSIT has no source, a WITHDRAW has no destination.
 */
public class Transaction {

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private final int id;
    private final Integer src;       // null for deposits
    private final Integer dest;      // null for withdrawals
    private final double amount;
    private final TransactionType type;
    private final long timestamp;    // seconds since 1970

    public Transaction(int id, Integer src, Integer dest, double amount, TransactionType type, long timestamp) {
        this.id = id;
        this.src = src;
        this.dest = dest;
        this.amount = amount;
        this.type = type;
        this.timestamp = timestamp;
    }

    @Override
    public String toString() {
        String accounts;
        if (type == TransactionType.DEPOSIT) {
            accounts = "to " + dest;
        } else if (type == TransactionType.WITHDRAW) {
            accounts = "from " + src;
        } else {
            accounts = src + " -> " + dest;
        }
        return String.format(Locale.US, "#%d %s %s %s %.2f",
                id, TIME_FORMAT.format(Instant.ofEpochSecond(timestamp)), type, accounts, amount);
    }
}
