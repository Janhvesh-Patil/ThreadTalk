package threadtalk;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

public class ClientHandler implements Runnable {
    private final Socket socket;
    private final MessageStore messageStore;

    public ClientHandler(Socket socket, MessageStore messageStore) {
        this.socket = socket;
        this.messageStore = messageStore;
    }

    @Override
    public void run() {
        try (Socket socket = this.socket;
             BufferedInputStream bufferedInputStream = new BufferedInputStream(socket.getInputStream());
             PrintWriter printWriter = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(),
                     StandardCharsets.UTF_8), true)) {

            socket.setSoTimeout(5000);
            try {
                HttpUtils httpUtils = new HttpUtils();
                httpUtils.parser(bufferedInputStream);
                String response = route(httpUtils);

                printWriter.print(response);
                printWriter.flush();
            } catch (HttpUtils.HttpException e) {
                String response = HttpUtils.buildErrorResponse(e.getStatusCode(), e.getMessage());

                printWriter.print(response);
                printWriter.flush();
            } catch (IllegalArgumentException e) {
                String response = HttpUtils.buildErrorResponse(400, "Invalid form data");
                printWriter.print(response);
                printWriter.flush();
            } catch (MessageStore.DatabaseException e) {
                e.printStackTrace();

                String response = HttpUtils.buildErrorResponse(
                        500, "Internal Server Error"
                );

                printWriter.print(response);
                printWriter.flush();
            }

        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private String route(HttpUtils httpUtils) {
        if (httpUtils.getMethod().isEmpty()) {
            return HttpUtils.buildErrorResponse(400, "No HTTP method was called");
        }

        if (httpUtils.getMethod().equals("OPTIONS")) {
            return "HTTP/1.1 204 No Content\r\n" +
                    "Access-Control-Allow-Origin: *\r\n" +
                    "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n" +
                    "\r\n";
        }

        String method = httpUtils.getMethod();
        String path = httpUtils.getPath();

        if (path.equals("/favicon.ico")) {
            return "HTTP/1.1 204 No Content\r\n\r\n";
        }

        switch (method) {
            case "GET" -> {
                switch (path) {
                    case "/" -> {
                        try {
                            return HttpUtils.buildHtmlResponse(readFile("frontend/index.html"));
                        } catch (IOException e) {
                            return HttpUtils.buildErrorResponse(500, "Could not read file");
                        }
                    }
                    case "/style.css" -> {
                        try {
                            return HttpUtils.buildTextResponse(
                                    readFile("frontend/style.css"),
                                    "text/css"
                            );
                        } catch (IOException e) {
                            return HttpUtils.buildErrorResponse(500, "Could not read CSS file");
                        }
                    }
                    case "/script.js" -> {
                        try {
                            return HttpUtils.buildTextResponse(readFile("frontend/script.js"),
                                    "application/javascript");
                        } catch (IOException e) {
                            return HttpUtils.buildErrorResponse(500,
                                    "Could not read JavaScript file");
                        }
                    }
                    case "/messages" -> {
                        List<Message> messages = messageStore.getAllMessages();
                        String jsonMessages = HttpUtils.messagesToJson(messages);
                        return HttpUtils.buildJsonResponse(jsonMessages);
                    } default -> {
                        return HttpUtils.buildErrorResponse(404, "Could not find the resource");
                    }
                }
            } case "POST" -> {
                if (path.equals("/send")) {
                    Map<String, String> formData = httpUtils.parseFormBody();
                    String username = formData.get("username");
                    String content = formData.get("content");

                    if (username == null || username.isBlank()) {
                        return HttpUtils.buildErrorResponse(400, "Username is required");
                    }

                    if (content == null || content.isBlank()) {
                        return HttpUtils.buildErrorResponse(400, "Content is required");
                    }

                    if (containsControlCharacters(username) || containsControlCharacters(content)) {
                        return HttpUtils.buildErrorResponse(400, "Control characters are not allowed");
                    }

                    if (username.length() > 40) {
                        return HttpUtils.buildErrorResponse(400, "Username has " +
                                username.length() +
                                " characters, but username characters cannot exceed 40 characters");
                    }

                    if (content.length() > 2000) {
                        return HttpUtils.buildErrorResponse(400, "Content has " +
                                content.length() +
                                " characters, but content characters cannot exceed 2000 characters");
                    }

                    messageStore.addMessage(username, content);
                    return HttpUtils.buildJsonResponse("Message sent successfully");
                } else {
                    return HttpUtils.buildErrorResponse(404,
                            "An error occurred when sending the message");
                }
            } default -> {
                return HttpUtils.buildErrorResponse(404,
                        "An error occurred when sending the message");
            }
        }
    }

    private String readFile(String filePath) throws IOException {
        try (BufferedReader bufferedReader = new BufferedReader(new FileReader(filePath))) {
            StringBuilder stringBuilder = new StringBuilder();

            String line;
            while ((line = bufferedReader.readLine()) != null) {
                stringBuilder.append(line);
                stringBuilder.append('\n');
            }

            return stringBuilder.toString();
        }
    }

    private boolean containsControlCharacters(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t') {
                return true;
            }
        }
        return false;
    }
}
