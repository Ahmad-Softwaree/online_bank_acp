package bank.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * One TCP connection to the bank server.
 * Used by both the console client and the simulator.
 */
public class BankConnection implements AutoCloseable {

    private final Socket socket;
    private final BufferedReader in;
    private final PrintWriter out;

    public BankConnection(String host, int port) throws IOException {
        socket = new Socket(host, port);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        out = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
    }

    /**
     * Sends one command and returns every line of the reply.
     * The last line always starts with "OK" or "ERROR".
     */
    public List<String> send(String command) throws IOException {
        out.println(command);

        List<String> lines = new ArrayList<>();
        String line;
        while ((line = in.readLine()) != null) {
            lines.add(line);
            if (line.startsWith("OK") || line.startsWith("ERROR")) {
                return lines;
            }
        }
        throw new IOException("The server closed the connection");
    }

    /** Sends one command and returns only the final OK / ERROR line. */
    public String sendForStatus(String command) throws IOException {
        List<String> lines = send(command);
        return lines.get(lines.size() - 1);
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
