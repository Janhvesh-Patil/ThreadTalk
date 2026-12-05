package threadtalk;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

public class HttpUtils {
    private String method;
    private String path;
    private String body;
    private final Map<String, String> header = new HashMap<>();
    private int contentLength;

    public static class HttpException extends IOException {
        private final int statusCode;

        public HttpException(int statusCode, String message) {
            super(message);
            this.statusCode = statusCode;
        }

        public HttpException(int statusCode, String message, Throwable cause) {
            super(message, cause);
            this.statusCode = statusCode;
        }

        public int getStatusCode() {
            return statusCode;
        }
    }

    public void parser(InputStream inputStream) throws IOException {
        //method and path
        method = null;
        path = null;
        body = "";
        contentLength = 0;
        header.clear();

        String firstLine = readLine(inputStream);

        if (firstLine == null || firstLine.isBlank()) {
            method = "";
            path = "";
            return;
        }

        String[] methodAndPath = firstLine.split(" ", -1);

        if (methodAndPath.length != 3) {
            throw new HttpException(400, "Request line format is invalid");
        }

        if (!methodAndPath[2].equals("HTTP/1.1")) {
            throw new HttpException(400, "Unsupported HTTP version");
        }

        if (methodAndPath[0].isBlank() || methodAndPath[1].isBlank()) {
            throw new HttpException(400 ,"Invalid HTTP method or path");
        }

        method = methodAndPath[0];
        path = methodAndPath[1];



        //headers
        String line;
        while (true) {
            line = readLine(inputStream);

            if (line == null) {
                throw new HttpException(400, "Incomplete HTTP headers");
            }

            if (line.isEmpty()) {
                break;
            }

            String[] keyValuePair = line.split(":", 2);
            if (keyValuePair.length != 2) {
                throw new HttpException(400, "Header malformed");
            }

            String key = keyValuePair[0].trim().toLowerCase(Locale.ROOT);

            if (key.isEmpty()) {
                throw new HttpException(400, "Header name cannot be empty");
            }

            if (key.equals("content-length") && header.containsKey(key)) {
                throw new HttpException(400, "Duplicate Content-Length header");
            }

            header.put(key.toLowerCase(Locale.ROOT), keyValuePair[1].trim());
        }

        String cl = header.get("content-length");

        try {
            contentLength = (cl == null) ? 0 : Integer.parseInt(cl);
        } catch (NumberFormatException e) {
            throw new HttpException(400, "Invalid Content-Length: expected a valid integer", e);
        }

        if (contentLength < 0) {
            throw new HttpException(400, "Invalid Content-Length: value cannot be negative");
        }

        if (contentLength > 65536) {
            throw new HttpException(413, "Request body too large: maximum allowed size is 64 KB");
        }

        if (header.containsKey("transfer-encoding")) {
            throw new HttpException(400, "Transfer-Encoding is not supported");
        }

        //body
        byte[] bodyBytes = new byte[contentLength];
        int totalRead = 0;

        while (totalRead < contentLength) {
            int read = inputStream.read(bodyBytes, totalRead, contentLength - totalRead);

            if (read == -1) break;

            totalRead += read;
        }

        if (totalRead != contentLength) {
            throw new HttpException(400, "Incomplete HTTP request body");
        }

        body = new String(bodyBytes, StandardCharsets.UTF_8);
    }

    public String getMethod() {
        return method;
    }

    public String getPath() {
        return path;
    }

    public String getBody() {
        return body;
    }

    public static String buildJsonResponse(String jsonBody) {
        return "HTTP/1.1 200 OK" +  "\r\n"
                //Headers
                + "Content-Type: application/json; charset=UTF-8\r\n" +
                "Content-Length: " + jsonBody.getBytes(StandardCharsets.UTF_8).length + "\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Connection: close\r\n" +
                //Body
                "\r\n" +
                jsonBody;
    }

    public static String buildHtmlResponse(String htmlBody) {
        return "HTTP/1.1 200 OK" +  "\r\n"
                //Headers
                + "Content-Type: text/html; charset=UTF-8\r\n" +
                "Content-Length: " + htmlBody.getBytes(StandardCharsets.UTF_8).length + "\r\n" +
                "Access-Control-Allow-Origin: *" + "\r\n" +
                "Connection: close \r\n" +
                //Body
                "\r\n" +
                htmlBody;
    }

    public static String buildErrorResponse(int statusCode, String message) {
        return "HTTP/1.1 " + statusCode + " " +
                switch (statusCode) {
                    case 400 -> "Bad Request";
                    case 404 -> "Not Found";
                    case 413 -> "Content Too Large";
                    case 500 -> "Internal Server Error";
                    default -> "Unknown";
                } + "\r\n" +
                "Content-Type: text/plain" + "\r\n" +
                "Content-Length: " + message.getBytes(StandardCharsets.UTF_8).length + "\r\n" +
                "Connection: close \r\n" +
                //Body
                "\r\n" +
                message;
    }

    public static String messagesToJson(List<Message> messages) {
        String elements = messages.stream()
                .map(m -> "{" +
                        "\"id\":" + m.getId() + "," +
                        "\"username\":\"" + escapeJson(m.getUsername()) + "\"," +
                        "\"content\":\"" + escapeJson(m.getContent()) + "\"," +
                        "\"timestamp\":\"" + m.getTimestamp() + "\"" +
                        "}")
                .collect(Collectors.joining(","));

        return "[" + elements + "]";
    }


    public static String buildTextResponse(String content, String contentType) {
        return "HTTP/1.1 200 OK\r\n" +
                "Content-Type: " + contentType + "; charset=UTF-8\r\n" +
                "Content-Length: " +
                content.getBytes(StandardCharsets.UTF_8).length + "\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Connection: close\r\n" +
                "\r\n" +
                content;
    }


    private static String escapeJson(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private static String readLine(InputStream input) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();

        while (true) {
            int data = input.read();

            //End of stream
            if (data == -1) {
                if (buffer.size() == 0) {
                    return null;
                }
                break;
            }

            //End of Line
            if (data == '\n') {
                break;
            }

            if (data == '\r') {
                continue;
            }

            if (buffer.size() >= 8192) {
                throw new IOException("Maximum header length reached");
            }

            buffer.write(data);
        }

        return buffer.toString(StandardCharsets.ISO_8859_1);
    }

    public Map<String, String> parseFormBody() {
        Map<String, String> bodyParams = new HashMap<>();

        String[] params = body.split("&", -1);

        for (String param: params) {
            String[] pairs = param.split("=", 2);

            if (pairs.length != 2) {
                throw new IllegalArgumentException("Invalid parameters passed");
            }
            String decodedKey = URLDecoder.decode(pairs[0], StandardCharsets.UTF_8);
            String decodedValue = URLDecoder.decode(pairs[1], StandardCharsets.UTF_8);
            bodyParams.put(decodedKey, decodedValue);
        }

        return bodyParams;
    }
}
