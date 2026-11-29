package bank.model;

/** Savings account: earns interest every month, cannot go below zero. */
public class SavingsAccount extends Account {

    public static final double INTEREST_RATE = 0.02; // 2% per month

    public SavingsAccount(String ownerName, String pin, double openingBalance) {
        super(ownerName, pin, openingBalance);
    }

    /** For an account loaded from the database. */
    public SavingsAccount(String accountNumber, String ownerName, String pin, double balance) {
        super(accountNumber, ownerName, pin, balance);
    }

    @Override
    public AccountType getType() {
        return AccountType.SAVINGS;
    }

    @Override
    protected boolean canWithdraw(double amount) {
        return amount <= getBalance();
    }

    @Override
    public double monthlyChange() {
        double interest = getBalance() * INTEREST_RATE;
        return Math.round(interest * 100) / 100.0; // round to 2 decimals
    }
}
