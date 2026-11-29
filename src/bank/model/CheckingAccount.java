package bank.model;

/** Checking account: can go below zero up to a limit, pays a monthly fee. */
public class CheckingAccount extends Account {

    public static final double OVERDRAFT_LIMIT = 500;
    public static final double MONTHLY_FEE = 5;

    public CheckingAccount(String ownerName, String pin, double openingBalance) {
        super(ownerName, pin, openingBalance);
    }

    /** For an account loaded from the database. */
    public CheckingAccount(String accountNumber, String ownerName, String pin, double balance) {
        super(accountNumber, ownerName, pin, balance);
    }

    @Override
    public AccountType getType() {
        return AccountType.CHECKING;
    }

    @Override
    protected boolean canWithdraw(double amount) {
        return getBalance() - amount >= -OVERDRAFT_LIMIT;
    }

    @Override
    public double monthlyChange() {
        return -MONTHLY_FEE;
    }
}
