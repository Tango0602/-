package tasktree;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * Lightweight local HTTP server exposing the TaskTree model and static web UI.
 * Reuses TaskManager and TaskFileHandler so web and CLI share the same tasks.txt format.
 */
public class WebServer {
    private static final int DEFAULT_PORT = 8080;

    private final Path dataFile;
    private final Path webRoot;
    private final TaskFileHandler storage;
    private final Object lock = new Object();
    private TaskManager manager;
    private HttpServer server;

    public WebServer(Path dataFile, Path webRoot, int port) throws IOException {
        this.dataFile = dataFile;
        this.webRoot = webRoot.toAbsolutePath().normalize();
        this.storage = new TaskFileHandler();
        this.manager = loadOrEmpty();
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        this.server.setExecutor(Executors.newFixedThreadPool(4));
        registerRoutes();
    }

    public static void main(String[] args) throws IOException {
        int port = resolvePort(args);
        Path dataFile = Path.of("tasks.txt");
        Path webRoot = Path.of("web");
        WebServer app = new WebServer(dataFile, webRoot, port);
        app.start();
        System.out.println("TaskTree Web App running at http://127.0.0.1:" + app.getPort());
        System.out.println("Persisting tasks to " + dataFile.toAbsolutePath());
    }

    private static int resolvePort(String[] args) {
        String raw = args.length > 0 ? args[0] : System.getenv("PORT");
        if (raw == null || raw.trim().isEmpty()) {
            return DEFAULT_PORT;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            return parsed > 0 && parsed <= 65535 ? parsed : DEFAULT_PORT;
        } catch (NumberFormatException ex) {
            return DEFAULT_PORT;
        }
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }

    public int getPort() {
        return server.getAddress().getPort();
    }

    private TaskManager loadOrEmpty() {
        try {
            return storage.load(dataFile);
        } catch (IOException ex) {
            System.err.println("Could not load tasks from " + dataFile + ": " + ex.getMessage());
            return new TaskManager();
        }
    }

    private void registerRoutes() {
        server.createContext("/api/health", exchange -> {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendError(exchange, 405, "Method not allowed.");
                return;
            }
            sendJson(exchange, 200, "{\"ok\":true}");
        });

        server.createContext("/api/tasks", this::handleTasksApi);
        server.createContext("/api/save", this::handleSaveApi);
        server.createContext("/api/reload", this::handleReloadApi);
        server.createContext("/", this::handleStatic);
    }

    private void handleTasksApi(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase();
        String path = exchange.getRequestURI().getPath();

        if ("/api/tasks".equals(path) || "/api/tasks/".equals(path)) {
            switch (method) {
                case "GET":
                    synchronized (lock) {
                        sendJson(exchange, 200, serializeState(null));
                    }
                    return;
                case "POST":
                    handleCreateTask(exchange);
                    return;
                default:
                    sendError(exchange, 405, "Method not allowed.");
                    return;
            }
        }

        String idPart = path.substring("/api/tasks/".length());
        if (idPart.contains("/")) {
            sendError(exchange, 404, "Endpoint not found.");
            return;
        }

        int taskId;
        try {
            taskId = Integer.parseInt(idPart);
        } catch (NumberFormatException ex) {
            sendError(exchange, 400, "Invalid task ID.");
            return;
        }

        switch (method) {
            case "PATCH":
            case "PUT":
                handleUpdateTask(exchange, taskId);
                return;
            case "DELETE":
                handleDeleteTask(exchange, taskId);
                return;
            default:
                sendError(exchange, 405, "Method not allowed.");
        }
    }

    private void handleCreateTask(HttpExchange exchange) throws IOException {
        Map<String, Object> body;
        try {
            body = parseJsonObject(readRequestBody(exchange));
        } catch (IllegalArgumentException ex) {
            sendError(exchange, 400, ex.getMessage());
            return;
        }

        String title = asString(body.get("title"));
        LocalDate dueDate;
        try {
            dueDate = parseOptionalDate(body.get("dueDate"));
        } catch (IllegalArgumentException ex) {
            sendError(exchange, 400, ex.getMessage());
            return;
        }

        Integer parentId;
        try {
            parentId = parseOptionalInt(body.get("parentId"), "parentId");
        } catch (IllegalArgumentException ex) {
            sendError(exchange, 400, ex.getMessage());
            return;
        }

        synchronized (lock) {
            try {
                Task created = manager.addTask(title, dueDate, parentId);
                storage.save(manager, dataFile);
                sendJson(exchange, 201, serializeState(created));
            } catch (IllegalArgumentException ex) {
                sendError(exchange, 400, ex.getMessage());
            }
        }
    }

    private void handleUpdateTask(HttpExchange exchange, int taskId) throws IOException {
        Map<String, Object> body;
        try {
            body = parseJsonObject(readRequestBody(exchange));
        } catch (IllegalArgumentException ex) {
            sendError(exchange, 400, ex.getMessage());
            return;
        }

        synchronized (lock) {
            Task existing = manager.findTask(taskId);
            if (existing == null) {
                sendError(exchange, 404, "Task not found.");
                return;
            }

            try {
                if (body.containsKey("title") || body.containsKey("dueDate")) {
                    String nextTitle = body.containsKey("title")
                            ? asString(body.get("title"))
                            : existing.getTitle();
                    LocalDate nextDueDate = body.containsKey("dueDate")
                            ? parseOptionalDate(body.get("dueDate"))
                            : existing.getDueDate();
                    manager.updateTask(taskId, nextTitle, nextDueDate);
                }

                if (body.containsKey("completed")) {
                    Object rawCompleted = body.get("completed");
                    if (!(rawCompleted instanceof Boolean)) {
                        sendError(exchange, 400, "Field 'completed' must be a boolean.");
                        return;
                    }
                    manager.setCompleted(taskId, (Boolean) rawCompleted);
                }

                storage.save(manager, dataFile);
                sendJson(exchange, 200, serializeState(existing));
            } catch (IllegalArgumentException ex) {
                sendError(exchange, 400, ex.getMessage());
            }
        }
    }

    private void handleDeleteTask(HttpExchange exchange, int taskId) throws IOException {
        synchronized (lock) {
            try {
                manager.deleteTask(taskId);
                storage.save(manager, dataFile);
                sendJson(exchange, 200, serializeState(null));
            } catch (IllegalArgumentException ex) {
                sendError(exchange, 404, ex.getMessage());
            }
        }
    }

    private void handleSaveApi(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendError(exchange, 405, "Method not allowed.");
            return;
        }
        synchronized (lock) {
            storage.save(manager, dataFile);
            sendJson(exchange, 200, serializeState(null));
        }
    }

    private void handleReloadApi(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendError(exchange, 405, "Method not allowed.");
            return;
        }
        synchronized (lock) {
            manager = storage.load(dataFile);
            sendJson(exchange, 200, serializeState(null));
        }
    }

    private void handleStatic(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendError(exchange, 405, "Method not allowed.");
            return;
        }

        String rawPath = exchange.getRequestURI().getPath();
        String relative = ("/".equals(rawPath) || rawPath.isEmpty()) ? "index.html" : rawPath.substring(1);
        Path target = webRoot.resolve(relative).normalize();
        if (!target.startsWith(webRoot) || !Files.isRegularFile(target)) {
            sendText(exchange, 404, "text/plain; charset=utf-8", "Not Found");
            return;
        }

        byte[] content = Files.readAllBytes(target);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", contentTypeFor(target));
        headers.set("Cache-Control", "no-cache");
        exchange.sendResponseHeaders(200, content.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(content);
        }
    }

    private String contentTypeFor(Path path) {
        String name = path.getFileName().toString().toLowerCase();
        if (name.endsWith(".html")) return "text/html; charset=utf-8";
        if (name.endsWith(".css")) return "text/css; charset=utf-8";
        if (name.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (name.endsWith(".svg")) return "image/svg+xml";
        if (name.endsWith(".json")) return "application/json; charset=utf-8";
        return "application/octet-stream";
    }

    private String serializeState(Task highlightTask) {
        LocalDate today = LocalDate.now();
        int total = manager.countTotal();
        int incomplete = manager.countIncomplete();
        int completed = total - incomplete;
        int[] dueCounts = new int[2]; // [overdue, dueSoon]
        countDueBuckets(manager.getRoots(), today, dueCounts);

        StringBuilder sb = new StringBuilder();
        sb.append("{");
        if (highlightTask != null) {
            sb.append("\"task\":");
            appendTaskJson(highlightTask, null, 0, sb);
            sb.append(",");
        }
        sb.append("\"tasks\":[");
        List<Task> roots = manager.getRoots();
        for (int i = 0; i < roots.size(); i++) {
            if (i > 0) sb.append(",");
            appendTaskJson(roots.get(i), null, 0, sb);
        }
        sb.append("],");
        sb.append("\"stats\":{");
        sb.append("\"total\":").append(total).append(",");
        sb.append("\"incomplete\":").append(incomplete).append(",");
        sb.append("\"completed\":").append(completed).append(",");
        sb.append("\"overdue\":").append(dueCounts[0]).append(",");
        sb.append("\"dueSoon\":").append(dueCounts[1]).append(",");
        sb.append("\"today\":\"").append(today).append("\",");
        sb.append("\"dataFile\":\"").append(escapeJson(dataFile.toString())).append("\"");
        sb.append("}}");
        return sb.toString();
    }

    private void countDueBuckets(List<Task> tasks, LocalDate today, int[] counts) {
        LocalDate soonThreshold = today.plusDays(3);
        for (Task task : tasks) {
            if (!task.isCompleted() && task.getDueDate() != null) {
                LocalDate due = task.getDueDate();
                if (due.isBefore(today)) {
                    counts[0]++;
                } else if (!due.isAfter(soonThreshold)) {
                    counts[1]++;
                }
            }
            countDueBuckets(task.getSubtasks(), today, counts);
        }
    }

    private void appendTaskJson(Task task, Integer parentId, int depth, StringBuilder sb) {
        sb.append("{");
        sb.append("\"id\":").append(task.getId()).append(",");
        sb.append("\"parentId\":").append(parentId == null ? "null" : parentId).append(",");
        sb.append("\"depth\":").append(depth).append(",");
        sb.append("\"title\":\"").append(escapeJson(task.getTitle())).append("\",");
        sb.append("\"dueDate\":").append(task.getDueDate() == null ? "null" : "\"" + task.getDueDate() + "\"").append(",");
        sb.append("\"completed\":").append(task.isCompleted()).append(",");
        sb.append("\"incompleteInSubtree\":").append(task.countIncomplete()).append(",");
        sb.append("\"totalInSubtree\":").append(task.countTotal()).append(",");
        sb.append("\"subtasks\":[");
        List<Task> children = task.getSubtasks();
        for (int i = 0; i < children.size(); i++) {
            if (i > 0) sb.append(",");
            appendTaskJson(children.get(i), task.getId(), depth + 1, sb);
        }
        sb.append("]}");
    }

    private static String escapeJson(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }

    private static String readRequestBody(HttpExchange exchange) throws IOException {
        try (InputStream in = exchange.getRequestBody()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        sendText(exchange, status, "application/json; charset=utf-8", json);
    }

    private static void sendError(HttpExchange exchange, int status, String message) throws IOException {
        sendJson(exchange, status, "{\"error\":\"" + escapeJson(message) + "\"}");
    }

    private static void sendText(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", contentType);
        headers.set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static String asString(Object value) {
        if (value == null) return null;
        if (value instanceof String) return (String) value;
        throw new IllegalArgumentException("Expected string value.");
    }

    private static LocalDate parseOptionalDate(Object value) {
        if (value == null) return null;
        if (!(value instanceof String)) {
            throw new IllegalArgumentException("Due date must be a string in YYYY-MM-DD format.");
        }
        String trimmed = ((String) value).trim();
        if (trimmed.isEmpty()) return null;
        try {
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Invalid due date. Use YYYY-MM-DD.");
        }
    }

    private static Integer parseOptionalInt(Object value, String fieldName) {
        if (value == null) return null;
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value instanceof String) {
            String trimmed = ((String) value).trim();
            if (trimmed.isEmpty()) return null;
            try {
                return Integer.valueOf(trimmed);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Invalid integer for " + fieldName + ".");
            }
        }
        throw new IllegalArgumentException("Invalid value for " + fieldName + ".");
    }

    /**
     * Minimal flat JSON object parser supporting strings, booleans, integers, and null.
     */
    static Map<String, Object> parseJsonObject(String json) {
        if (json == null) {
            throw new IllegalArgumentException("Request body is empty.");
        }
        JsonParser parser = new JsonParser(json);
        return parser.parseObject();
    }

    private static final class JsonParser {
        private final String src;
        private int pos;

        JsonParser(String src) {
            this.src = src;
        }

        Map<String, Object> parseObject() {
            skipWhitespace();
            expect('{');
            Map<String, Object> result = new HashMap<>();
            skipWhitespace();
            if (peek('}')) {
                pos++;
                skipWhitespace();
                ensureEnd();
                return result;
            }
            while (true) {
                skipWhitespace();
                String key = readString();
                skipWhitespace();
                expect(':');
                skipWhitespace();
                Object val = readValue();
                result.put(key, val);
                skipWhitespace();
                if (peek(',')) {
                    pos++;
                    continue;
                }
                if (peek('}')) {
                    pos++;
                    break;
                }
                throw new IllegalArgumentException("Malformed JSON object.");
            }
            skipWhitespace();
            ensureEnd();
            return result;
        }

        private Object readValue() {
            if (pos >= src.length()) {
                throw new IllegalArgumentException("Unexpected end of JSON.");
            }
            char c = src.charAt(pos);
            if (c == '"') return readString();
            if (c == 't' && src.startsWith("true", pos)) {
                pos += 4;
                return Boolean.TRUE;
            }
            if (c == 'f' && src.startsWith("false", pos)) {
                pos += 5;
                return Boolean.FALSE;
            }
            if (c == 'n' && src.startsWith("null", pos)) {
                pos += 4;
                return null;
            }
            if (c == '-' || (c >= '0' && c <= '9')) {
                return readNumber();
            }
            throw new IllegalArgumentException("Unsupported JSON value.");
        }

        private Integer readNumber() {
            int start = pos;
            if (src.charAt(pos) == '-') pos++;
            while (pos < src.length() && Character.isDigit(src.charAt(pos))) {
                pos++;
            }
            try {
                return Integer.valueOf(src.substring(start, pos));
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Invalid number in JSON.");
            }
        }

        private String readString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (pos < src.length()) {
                char c = src.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c == '\\') {
                    if (pos >= src.length()) {
                        throw new IllegalArgumentException("Unterminated escape in JSON string.");
                    }
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (pos + 4 > src.length()) {
                                throw new IllegalArgumentException("Invalid unicode escape.");
                            }
                            sb.append((char) Integer.parseInt(src.substring(pos, pos + 4), 16));
                            pos += 4;
                            break;
                        default:
                            throw new IllegalArgumentException("Invalid escape sequence in JSON string.");
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated JSON string.");
        }

        private void skipWhitespace() {
            while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) {
                pos++;
            }
        }

        private boolean peek(char expected) {
            return pos < src.length() && src.charAt(pos) == expected;
        }

        private void expect(char expected) {
            if (pos >= src.length() || src.charAt(pos) != expected) {
                throw new IllegalArgumentException("Expected '" + expected + "' in JSON.");
            }
            pos++;
        }

        private void ensureEnd() {
            if (pos != src.length()) {
                throw new IllegalArgumentException("Unexpected trailing characters in JSON.");
            }
        }
    }
}
