package threadtalk;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Server {
    private static final int PORT = 8081;

    public static void main(String[] args) {
        Database database;
        try {
            Files.createDirectories(Path.of("data"));
            database = new Database("data/chat.db");
        } catch (SQLException e) {
            System.err.println("Failed to open database: " + e.getMessage());
            return;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        MessageStore messageStore = new MessageStore(database);

        try (ExecutorService executorService = Executors.newFixedThreadPool(7);
             ServerSocket serverSocket = new ServerSocket(PORT)) {

            List<Message> allMessages = database.loadAllMessages();
            allMessages.forEach(messageStore::loadMessage);

            while (true) {
                Socket socket = serverSocket.accept();
                executorService.submit(new ClientHandler(socket, messageStore));
            }
        } catch (IOException | SQLException e) {
            throw new RuntimeException(e);
        }
    }
}
