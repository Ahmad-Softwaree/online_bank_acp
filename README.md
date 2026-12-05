# Online Banking Transaction Simulator

Final project for **Advanced Computer Programming (ACP)** – Project 3 of the
assignment sheet. A console-based (no GUI) banking **server** that many
**clients** connect to at the same time over TCP sockets. Every customer has a
username and password, and can only see and use his own account. Accounts and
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

### Without the `.bat` files (for example when the project was sent by email)

Email services block zip files that contain `.bat` or `.jar` files, so the
emailed version has neither. Do this once:

1. Download the MySQL driver
   <https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/9.7.0/mysql-connector-j-9.7.0.jar>
   and put it in a folder named `lib` next to `src`.
2. Write your MySQL password in `db.properties` (after `db.password=`).
3. In a terminal in the project folder, compile (Windows, macOS and Linux):
   ```
   javac -d out -cp "lib/*" -sourcepath src src/bank/server/BankServer.java src/bank/client/BankClient.java src/bank/client/ClientSimulator.java
   ```
4. Start the server, then (in other terminals) the clients. On Windows:
   ```
   java -cp "out;lib/*" bank.server.BankServer
   java -cp "out;lib/*" bank.client.BankClient
   java -cp "out;lib/*" bank.client.ClientSimulator 10 20
   ```
   On macOS / Linux use `:` instead of `;` in `-cp "out:lib/*"`.

> **If you ran an older version of this project:** its `online_bank` database
> has accounts without passwords, so the server refuses to start and tells you
> to run `DROP DATABASE online_bank;` in MySQL first.

## How a customer uses the bank

When a client connects he must **log in** or **create an account** first. Nothing
else works before that.

```
Please log in or create an account:
  LOGIN <username> <password>
  REGISTER <username> <password>
  HELP   (shows this list again)
  QUIT
```

After a successful `LOGIN` or `REGISTER` the bank shows the options:

| Command | Meaning | Example reply |
|---------|---------|---------------|
| `DEPOSIT <amount>` | add money to my account | `OK New balance: 700.00` |
| `WITHDRAW <amount>` | take money out (not more than my balance) | `OK New balance: 600.00` |
| `TRANSFER <username> <amount>` | send money to another user | `OK Transferred 50.00 to sara` |
| `BALANCE` | show **my** balance | `OK Balance: 550.00` |
| `HISTORY` | **my** transactions, from the database | `#3 2026-12-03 13:24:51 TRANSFER  sent 50.00 to sara` |
| `PROFILE` | all my data: account id, username, balance, number of transactions | `Username : john ...` |
| `UPDATE USERNAME <newUsername>` | change my username (must be unique) | `OK Username changed to johnny` |
| `UPDATE PASSWORD <current> <new>` | change my password | `OK Password changed` |
| `HELP` (or `MENU`) | show this list again – works at any time, also before login | the list, then `OK Type one of the commands above` |
| `LOGOUT` | go back to the login step | `OK Logged out` |
| `QUIT` | close the connection | `OK Goodbye` |

Example:

```
> REGISTER john secret1
OK Account created. You are now logged in as john
> DEPOSIT 500
OK New balance: 500.00
> TRANSFER sara 120.50
OK Transferred 120.50 to sara
> BALANCE
OK Balance: 379.50
```

### Rules

- **Usernames** are unique, 3-20 characters (letters, digits, `_`), and not case
  sensitive (`John` and `john` are the same user; they are stored in lower case).
- **Passwords** are 4-30 characters without spaces.
- **Privacy:** no command takes an account id, so a customer can only read or
  change **his own** account. `BALANCE john` and `HISTORY 1` are refused. The
  only thing another user can do to you is send you money, and you see it in
  your own history.
- After **5 wrong passwords** in one connection, the server disconnects the client.
- Passwords are stored only as a salted PBKDF2 hash (never as text) and are
  hidden in the server log.
- Amounts: a number with at most 2 decimals (`50`, `50.25`).
- Every reply ends with a line that starts with `OK` or `ERROR`. Wrong input
  (unknown command, wrong number of arguments, invalid amount, unknown user,
  not enough money, ...) returns an `ERROR` line and never stops the server.

## Database (JDBC)

The two tables from the assignment, written for MySQL (`AUTOINCREMENT` becomes
`AUTO_INCREMENT`). They are created by `Database.java` if they do not exist.

```sql
CREATE TABLE accounts(id INTEGER PRIMARY KEY AUTO_INCREMENT, name VARCHAR(20) NOT NULL UNIQUE,
                      password VARCHAR(100) NOT NULL, balance REAL);
CREATE TABLE transactions(id INTEGER PRIMARY KEY AUTO_INCREMENT, src INTEGER, dest INTEGER,
                          amount REAL, type TEXT, timestamp INTEGER);
```

- In `accounts`, the column `name` is the **username** and is `UNIQUE`; the
  `password` column was added for the login (it holds `salt:hash`).
- `type` is `DEPOSIT`, `WITHDRAW` or `TRANSFER`. `src` is empty (NULL) for a
  deposit and `dest` is empty for a withdrawal.
- `timestamp` is seconds since 1970. Only successful operations are stored.
- A balance change and its transaction row are saved together in one database
  transaction (`commit` / `rollback`).

To start again with a fresh bank, run `DROP DATABASE online_bank;` in MySQL.

## Requirements checklist

| Requirement from the assignment | Where it is done |
|---------------------------------|------------------|
| Clients connect to a banking server | `BankServer` (`ServerSocket`) and `BankClient` (`Socket`) |
| Account creation, deposits, withdrawals, transfers | `REGISTER`, `DEPOSIT`, `WITHDRAW`, `TRANSFER` |
| 1. Concurrent access by multiple clients | one thread per client (`ClientHandler` + cached thread pool); `ClientSimulator` proves it with many clients at once |
| 2. Safe deposits, withdrawals, transfers | a `ReentrantLock` per `Account`; transfers lock the smaller id first (no deadlock); the simulator checks that no money is lost |
| 3. DB-backed transaction history | `Database.record()` saves, `Database.loadHistory()` reads, command `HISTORY` |
| 4. Error handling and validation | `BankException` classes + `CommandProcessor` input checks |
| Database schema | the two tables above (plus the `password` column and a `UNIQUE` username) |
| Protocol | `DEPOSIT`, `WITHDRAW`, `TRANSFER`, `BALANCE`, `HISTORY`, `QUIT`; `CREATE <name> <balance>` was replaced by `REGISTER`/`LOGIN`, and the account id is now the logged-in user |

## Project structure

```
Online Banking Transaction Simulator/
├── run.bat                 build + server (own window) + one client: everything in one command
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
    │   └── CommandProcessor.java   one per client: remembers who is logged in, runs the commands
    ├── client/
    │   ├── BankClient.java         console client (you type commands)
    │   ├── ClientSimulator.java    many automatic customers + money check
    │   └── BankConnection.java     one socket connection (used by both)
    ├── service/
    │   ├── Bank.java               register / login / update / deposit / withdraw / transfer rules
    │   ├── PasswordHasher.java     salted password hashing
    │   └── Repository.java         generic store Repository<T>
    ├── database/
    │   └── Database.java           all JDBC code (MySQL)
    ├── model/
    │   ├── Account.java            id, username, password hash, balance, lock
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
| 04 | `synchronized` | `Database` methods, `Repository`, `Bank.usernameLock` (unique usernames) |
| 04 | `ReentrantLock` | every `Account` has its own lock |
| 04 | Deadlock prevention | `Bank.transfer()` locks the smaller account id first |
| 05 | Executor framework (thread pools) | `Executors.newCachedThreadPool()` in the server, `newFixedThreadPool()` in the simulator |
| 05 | Atomic variables, concurrent collections | counters in `ClientSimulator`, `ConcurrentHashMap` of usernames in `Bank` |
| 05 | Race condition prevention | the "Money is consistent" check at the end of the simulation |
| 06 | JDBC driver, `DriverManager`, `Connection` | `Database.connect()` |
| 06 | `Statement`, `ResultSet` | `createTables()`, `loadAccounts()` |
| 06 | `PreparedStatement` (INSERT / UPDATE / SELECT) | `insertAccount()`, `updateUsername()`, `updatePassword()`, `record()`, `loadHistory()` |
| 06 | `SQLException`, try-with-resources | every method of `Database` |
| 07 | `ServerSocket`, `Socket`, ports | `BankServer`, `BankConnection` |
| 07 | Multi-threaded server (one thread per client) | `BankServer.ClientHandler` |
| 07 | Client / server text protocol | `CommandProcessor`, `BankClient` |
