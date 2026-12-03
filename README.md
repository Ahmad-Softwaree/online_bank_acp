# Online Banking Transaction Simulator

Final project for **Advanced Computer Programming (ACP)** – Project 3 of the
assignment sheet. A console-based (no GUI) banking **server** that many
**clients** connect to at the same time over TCP sockets. Accounts and
transactions are stored in MySQL with JDBC, and every balance change is
thread-safe.

## How to run

Requires Java 17 or newer and MySQL running on this computer.

**Quickest way (one command):** write your MySQL password in `db.properties`
(after `db.password=`), then run `.\run.bat` in a terminal in this folder (or
double-click it). It builds the project, starts the server in its own window and
opens one customer in your terminal. For more customers, run `run-client.bat`
in other windows. Close the "Bank Server" window to stop the server.

Or step by step:

1. Open `db.properties` and write your MySQL password after `db.password=`.
2. Double-click **`run-server.bat`** and leave that window open.
   It builds the project, connects to MySQL (the database `online_bank` and its
   tables are created automatically) and waits for clients.
3. Double-click **`run-client.bat`** to open a customer. Run it again for more
   customers – every window is a separate client of the same bank.
4. Optional: double-click **`run-simulation.bat`** to start many customers at
   once automatically (or `run-simulation.bat 30 50` for 30 customers doing 50
   operations each).

By hand, from this folder:

```
build.bat
java -cp "out;lib\*" bank.server.BankServer
java -cp "out;lib\*" bank.client.BankClient
java -cp "out;lib\*" bank.client.ClientSimulator 10 20
```

The server listens on port 5000 (change it with `BankServer 6000`; clients take
`BankClient localhost 6000`).

## Protocol

One command per line. The server answers with one or more lines; the last line
always starts with `OK` or `ERROR`. Commands are not case sensitive.

| Command | Meaning | Example reply |
|---------|---------|---------------|
| `CREATE <name> <balance>` | open an account, the server gives it an id | `OK Account created. ID: 1` |
| `DEPOSIT <id> <amount>` | add money | `OK New balance: 700.00` |
| `WITHDRAW <id> <amount>` | take money out (not more than the balance) | `OK New balance: 600.00` |
| `TRANSFER <from> <to> <amount>` | move money between two accounts | `OK Transferred 50.00 from 1 to 2` |
| `BALANCE <id>` | show the balance | `OK Balance: 550.00` |
| `HISTORY <id>` | all transactions of the account, from the database | `#3 2026-12-03 13:24:51 TRANSFER 1 -> 2 50.00` then `OK 1 transaction(s)` |
| `QUIT` | close the connection | `OK Goodbye` |

Example session:

```
> CREATE John 500
OK Account created. ID: 1
> DEPOSIT 1 200
OK New balance: 700.00
> WITHDRAW 1 1000
ERROR Insufficient funds in account 1
```

**Validation:** unknown commands, wrong number of arguments, non-numeric ids or
amounts, more than 2 decimals, zero or negative amounts, unknown accounts,
transfer to the same account, empty names and overdrafts all return an `ERROR`
line and never stop the server.

## Database (JDBC)

The two tables from the assignment (written for MySQL: `AUTOINCREMENT` becomes
`AUTO_INCREMENT`). They are created by `Database.java` if they do not exist.

```sql
CREATE TABLE accounts(id INTEGER PRIMARY KEY AUTO_INCREMENT, name TEXT, balance REAL);
CREATE TABLE transactions(id INTEGER PRIMARY KEY AUTO_INCREMENT, src INTEGER, dest INTEGER,
                          amount REAL, type TEXT, timestamp INTEGER);
```

- `type` is `DEPOSIT`, `WITHDRAW` or `TRANSFER`.
- `src` is empty (NULL) for a deposit and `dest` is empty for a withdrawal.
- `timestamp` is seconds since 1970. Only successful operations are stored.
- A balance change and its transaction row are saved together in one database
  transaction (`commit` / `rollback`).

To start again with a fresh bank, run `DROP DATABASE online_bank;` in MySQL.

## Requirements checklist

| Requirement from the assignment | Where it is done |
|---------------------------------|------------------|
| Clients connect to a banking server | `BankServer` (`ServerSocket`) and `BankClient` (`Socket`) |
| 1. Concurrent access by multiple clients | one thread per client (`ClientHandler` + cached thread pool); `ClientSimulator` proves it with many clients at once |
| 2. Safe deposits, withdrawals, transfers | a `ReentrantLock` per `Account`; transfers lock the smaller id first (no deadlock); the simulator checks that no money is lost |
| 3. DB-backed transaction history | `Database.record()` saves, `Database.loadHistory()` reads, command `HISTORY` |
| 4. Error handling and validation | `BankException` classes + `CommandProcessor` input checks |
| Database schema | exactly the two tables above |
| Protocol example | `CREATE`, `DEPOSIT`, `WITHDRAW`, `TRANSFER`, `BALANCE`, `HISTORY`, `QUIT` |

## Project structure

```
Online Banking Transaction Simulator/
├── build.bat               compile everything into "out"
├── run-server.bat          build + start the server
├── run-client.bat          start one customer
├── run-simulation.bat      start many customers at once
├── db.properties           MySQL url, user and password
├── README.md
├── lib/
│   └── mysql-connector-j-9.7.0.jar     MySQL JDBC driver
└── src/bank/
    ├── server/
    │   ├── BankServer.java         accepts connections, one thread per client
    │   └── CommandProcessor.java   reads a command line, calls the bank, builds the reply
    ├── client/
    │   ├── BankClient.java         console client (you type commands)
    │   ├── ClientSimulator.java    many automatic clients + money check
    │   └── BankConnection.java     one socket connection (used by both)
    ├── service/
    │   ├── Bank.java               create / deposit / withdraw / transfer / history rules
    │   └── Repository.java         generic store Repository<T>
    ├── database/
    │   └── Database.java           all JDBC code (MySQL)
    ├── model/
    │   ├── Account.java            id, name, balance, lock
    │   ├── Transaction.java        one history row
    │   ├── TransactionType.java    enum: DEPOSIT, WITHDRAW, TRANSFER
    │   └── Identifiable.java       interface: "has an id"
    └── exception/
        ├── BankException.java              parent of all bank errors
        ├── AccountNotFoundException.java
        ├── InsufficientFundsException.java
        ├── InvalidAmountException.java
        └── InvalidCommandException.java
```

## Where each lecture topic is used

| Lecture | Topic | Where in the code |
|---------|-------|-------------------|
| 01 | Classes, objects, constructors | every class |
| 01 | Encapsulation (private + getters) | `Account` – the balance changes only through `deposit()` / `withdraw()` |
| 01 | Inheritance, `super` | the exception classes extend `BankException` |
| 01 | Interface, `@Override` | `Identifiable`, `Runnable`, `AutoCloseable` |
| 01 | `static`, `final` | constants such as `MAX_AMOUNT`, `DEFAULT_PORT` |
| 01 | Packages | `bank.model`, `bank.service`, `bank.server`, `bank.client`, ... |
| 02 | Generics | `Repository<T extends Identifiable>` |
| 02 | Enums | `TransactionType` |
| 03 | Inner class | `ClientHandler` in `BankServer`, `CustomerTask` in `ClientSimulator` |
| 03 | Varargs | `Database.record(..., Account... changedAccounts)` |
| 04 | Threads / `Runnable` | `ClientHandler`, `CustomerTask` |
| 04 | `ReentrantLock` | every `Account` has its own lock |
| 04 | Deadlock prevention | `Bank.transfer()` locks the smaller account id first |
| 05 | Executor framework (thread pools) | `Executors.newCachedThreadPool()` in the server, `newFixedThreadPool()` in the simulator |
| 05 | Atomic variables | success / failed / net-change counters in `ClientSimulator`, client counter in `BankServer` |
| 05 | Race condition prevention | the "Money is consistent" check at the end of the simulation |
| 06 | JDBC driver, `DriverManager`, `Connection` | `Database.connect()` |
| 06 | `Statement`, `ResultSet` | `createTables()`, `loadAccounts()` |
| 06 | `PreparedStatement` (INSERT / UPDATE / SELECT) | `insertAccount()`, `record()`, `loadHistory()` |
| 06 | `SQLException`, try-with-resources | every method of `Database` |
| 07 | `ServerSocket`, `Socket`, ports | `BankServer`, `BankConnection` |
| 07 | Multi-threaded server (one thread per client) | `BankServer.ClientHandler` |
| 07 | Client / server text protocol | `CommandProcessor`, `BankClient` |
