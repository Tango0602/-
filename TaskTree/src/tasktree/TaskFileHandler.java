package tasktree;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Save and load the task hierarchy in a pipe-separated text file.
public class TaskFileHandler {
    // Write a header and every task record to the requested file.
    public void save(TaskManager manager, Path path) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(path)) {
            writer.write("id|parent|done|date|title");
            writer.newLine();
            for (Task task : manager.getRoots()) {
                writeTree(task, "", writer);
            }
        }
    }

    // Write this task's record, then recursively write its descendants with their parent IDs.
    public void writeTree(Task task, String parent, BufferedWriter writer) throws IOException {
        writer.write(task.getId() + "|" + parent + "|" + task.isCompleted() + "|"
                + (task.getDueDate() == null ? "" : task.getDueDate()) + "|"
                + task.getTitle().replace("\\", "\\\\").replace("|", "\\p").replace("\n", "\\n"));
        writer.newLine();
        for (Task child : task.getSubtasks()) {
            writeTree(child, Integer.toString(task.getId()), writer);
        }
    }

    // Rebuild the task hierarchy from records; a missing file represents a new, empty task list.
    // Invalid records are reported as IOExceptions that include the source line number.
    public TaskManager load(Path path) throws IOException {
        TaskManager manager = new TaskManager();
        if (!Files.exists(path)) {
            return manager;
        }

        List<String> lines = Files.readAllLines(path);
        Map<Integer, Task> loaded = new HashMap<>();
        for (int lineIndex = 1; lineIndex < lines.size(); lineIndex++) {
            // Keep title separators in the final field by splitting into at most five fields.
            String[] fields = lines.get(lineIndex).split("\\|", 5);
            if (fields.length != 5) {
                throw new IOException("Invalid task record at line " + (lineIndex + 1));
            }

            try {
                int id = Integer.parseInt(fields[0]);
                Integer parentId = fields[1].isEmpty() ? null : Integer.valueOf(fields[1]);
                LocalDate dueDate = fields[3].isEmpty() ? null : LocalDate.parse(fields[3]);
                String title = fields[4].replace("\\n", "\n").replace("\\p", "|").replace("\\\\", "\\");
                Task task = new Task(id, title, dueDate);
                task.setCompleted(Boolean.parseBoolean(fields[2]));

                if (loaded.containsKey(id)) {
                    throw new IllegalArgumentException("Duplicate ID.");
                }
                manager.addLoaded(task, parentId);
                loaded.put(id, task);
            } catch (RuntimeException ex) {
                throw new IOException("Invalid task record at line " + (lineIndex + 1) + ": " + ex.getMessage(), ex);
            }
        }
        return manager;
    }
}
