package tasktree;

import java.time.LocalDate;
import java.util.ArrayList;

// Store top-level tasks and provide operations including add, find, complete and count.
public class TaskManager {
    public final ArrayList<Task> roots = new ArrayList<>();
    public int nextId = 1;

    public ArrayList<Task> getRoots() {
        return new ArrayList<>(roots);
    }

    // Create a task after validating its title and optional parent.
    // Assign the ID only after validation so rejected requests do not consume IDs.
    public Task addTask(String title, LocalDate dueDate, Integer parentId) {
        if (title == null || title.trim().isEmpty()) {
            throw new IllegalArgumentException("ID and title are required.");
        }

        Task parent = null;
        if (parentId != null) {
            parent = findTask(parentId);
            if (parent == null) {
                throw new IllegalArgumentException("Parent task not found.");
            }
        }

        Task task = new Task(nextId, title, dueDate);
        nextId++;
        if (parent == null) {
            roots.add(task);
        } else {
            parent.addSubtask(task);
        }
        return task;
    }

    // Search every task tree because the requested ID may belong to a nested subtask.
    public Task findTask(int id) {
        for (Task root : roots) {
            Task found = root.findById(id);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    // Mark the matching task complete; reject IDs that do not exist.
    public void markComplete(int id) {
        Task task = findTask(id);
        if (task == null) {
            throw new IllegalArgumentException("Task not found.");
        }
        task.setCompleted(true);
    }

    // Return the total number of incomplete tasks across all task trees.
    public int countIncomplete() {
        int count = 0;
        for (Task root : roots) {
            count += root.countIncomplete();
        }
        return count;
    }

    // Add a loaded task under its parent, or as a root, and keep the next ID available.
    void addLoaded(Task task, Integer parentId) {
        if (parentId == null) {
            roots.add(task);
        } else {
            Task parent = findTask(parentId);
            if (parent == null) {
                throw new IllegalArgumentException("Invalid parent reference.");
            }
            parent.addSubtask(task);
        }
        nextId = Math.max(nextId, task.getId() + 1);
    }
}
