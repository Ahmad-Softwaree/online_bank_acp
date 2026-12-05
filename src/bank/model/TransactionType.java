package bank.model;

/**
 * The kinds of transaction the bank can perform.
 * An ENUM is a fixed list of allowed values, so a transaction can never have
 * a misspelled type. The name (for example "DEPOSIT") is what is saved in the database.
 */
public enum TransactionType {
    DEPOSIT,
    WITHDRAW,
    TRANSFER
}
