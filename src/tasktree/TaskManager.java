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
        setCompleted(id, true);
    }

    // Update a task's completion status; reject IDs that do not exist.
    public void setCompleted(int id, boolean completed) {
        Task task = findTask(id);
        if (task == null) {
            throw new IllegalArgumentException("Task not found.");
        }
        task.setCompleted(completed);
    }

    // Update a task's title and optional due date; reject missing IDs or blank titles.
    public Task updateTask(int id, String title, LocalDate dueDate) {
        Task task = findTask(id);
        if (task == null) {
            throw new IllegalArgumentException("Task not found.");
        }
        task.setTitle(title);
        task.setDueDate(dueDate);
        return task;
    }

    // Remove a task and its subtree by ID; reject IDs that do not exist.
    public void deleteTask(int id) {
        for (int i = 0; i < roots.size(); i++) {
            Task root = roots.get(i);
            if (root.getId() == id) {
                roots.remove(i);
                return;
            }
            if (root.removeSubtask(id)) {
                return;
            }
        }
        throw new IllegalArgumentException("Task not found.");
    }

    // Return the total number of tasks across all task trees.
    public int countTotal() {
        int count = 0;
        for (Task root : roots) {
            count += root.countTotal();
        }
        return count;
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
