package tasktree;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class WebServerTest {
    @Test
    void taskManagerSupportsToggleEditAndDelete() {
        TaskManager manager = new TaskManager();
        Task parent = manager.addTask("Coursework", LocalDate.of(2026, 12, 15), null);
        Task child = manager.addTask("Draft outline", null, parent.getId());

        assertEquals(2, manager.countTotal());
        assertEquals(2, manager.countIncomplete());

        manager.setCompleted(parent.getId(), true);
        assertTrue(parent.isCompleted());
        assertFalse(child.isCompleted());
        assertEquals(1, manager.countIncomplete());

        manager.setCompleted(parent.getId(), false);
        assertFalse(parent.isCompleted());
        assertEquals(2, manager.countIncomplete());

        manager.updateTask(child.getId(), "Final outline", LocalDate.of(2026, 12, 20));
        assertEquals("Final outline", child.getTitle());
        assertEquals(LocalDate.of(2026, 12, 20), child.getDueDate());

        manager.deleteTask(parent.getId());
        assertEquals(0, manager.countTotal());
        assertNull(manager.findTask(child.getId()));
    }

    @Test
    void webServerCrudPersistsTreeToTasksFile() throws Exception {
        Path tempDir = Files.createTempDirectory("tasktree-web-test");
        Path dataFile = tempDir.resolve("tasks.txt");
        Path webRoot = tempDir.resolve("web");
        Files.createDirectories(webRoot);
        Files.writeString(webRoot.resolve("index.html"), "<!doctype html><html><body>TaskTree</body></html>");

        WebServer server = new WebServer(dataFile, webRoot, 0);
        server.start();
        try {
            HttpClient client = HttpClient.newHttpClient();
            String baseUrl = "http://127.0.0.1:" + server.getPort();

            HttpResponse<String> home = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, home.statusCode());
            assertTrue(home.body().contains("TaskTree"));

            HttpResponse<String> createRoot = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/tasks"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"title\":\"CS Assignment\",\"dueDate\":\"2026-12-20\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(201, createRoot.statusCode());
            assertTrue(createRoot.body().contains("\"title\":\"CS Assignment\""));

            HttpResponse<String> createChild = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/tasks"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"title\":\"Write unit tests\",\"parentId\":1}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(201, createChild.statusCode());
            assertTrue(createChild.body().contains("\"incomplete\":2"));

            // Completing parent leaves subtask incomplete.
            HttpResponse<String> completeParent = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/tasks/1"))
                            .header("Content-Type", "application/json")
                            .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"completed\":true}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, completeParent.statusCode());
            assertTrue(completeParent.body().contains("\"incomplete\":1"));

            TaskManager reloaded = new TaskFileHandler().load(dataFile);
            assertTrue(reloaded.findTask(1).isCompleted());
            assertFalse(reloaded.findTask(2).isCompleted());
            assertEquals(1, reloaded.countIncomplete());

            HttpResponse<String> deleteChild = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/tasks/2"))
                            .DELETE()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, deleteChild.statusCode());
            assertTrue(deleteChild.body().contains("\"total\":1"));
        } finally {
            server.stop();
            Files.deleteIfExists(dataFile);
            Files.deleteIfExists(webRoot.resolve("index.html"));
            Files.deleteIfExists(webRoot);
            Files.deleteIfExists(tempDir);
        }
    }
}
