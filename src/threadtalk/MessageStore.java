    package threadtalk;

    import java.sql.SQLException;
    import java.time.LocalDateTime;
    import java.util.ArrayList;
    import java.util.List;

    public class MessageStore {
        private final List<Message> messages = new ArrayList<>();
        private final Database database;

        public static class DatabaseException extends RuntimeException {

            public DatabaseException(String message, Throwable cause) {
                super(message, cause);
            }
        }

        public MessageStore(Database database) {
            this.database = database;
        }

        public synchronized Message addMessage(String username, String content) {
            Message message = new Message(0, username, content, LocalDateTime.now());
            try {
                Message returnedMessage = database.saveMessage(message);
                messages.add(returnedMessage);
                return returnedMessage;
            } catch (SQLException e) {
                throw new DatabaseException("Failed to save message to database", e);
            }
        }

        public synchronized List<Message> getMessagesSince(int fromIndex) {
            if (fromIndex < 0 || fromIndex >= messages.size()) return new ArrayList<>();
            return List.copyOf(messages.subList(fromIndex, messages.size()));
        }

        public synchronized void loadMessage(Message message) {
            messages.add(message);
        }

        public synchronized List<Message> getAllMessages() {
            return List.copyOf(messages);
        }
    }