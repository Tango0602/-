package tasktree;

import java.time.LocalDate;
import java.util.ArrayList;

// Creates a Task that stores the data of a single task
public class Task {
    private final int id;
    private String title;
    // Uses LocalDate, the built-in Java date type, which represents a date
    // with no time of day and no time zone
    private LocalDate dueDate;
    private boolean completed;
    private final ArrayList<Task> subtasks = new ArrayList<>();

    public Task(int id, String title, LocalDate dueDate) {
        // Task IDs must be positive, and titles must not be blank so every task can be identified and displayed.
        if (id < 1 || title == null || title.trim().isEmpty()) throw new IllegalArgumentException("ID and title are required.");
        this.id = id; this.title = title.trim(); 
        this.dueDate = dueDate; 
        this.completed = false;
    }
    public int getId() { 
        return id; 
    }
    public String getTitle() { 
        return title; 
    }
    public void setTitle(String title) {
        if (title == null || title.trim().isEmpty()) {
            throw new IllegalArgumentException("Title is required.");
        }
        this.title = title.trim();
    }
    public LocalDate getDueDate() { 
        return dueDate; 
    }
    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }
    public boolean isCompleted() {
         return completed; 
        }
     // Set whether the task is completed
    public void setCompleted(boolean completed) { 
        this.completed = completed; 
    }
    public ArrayList<Task> getSubtasks() { 
        return new ArrayList<>(subtasks);
     }
    void addSubtask(Task task) { 
        subtasks.add(task); 
    }
    boolean removeSubtask(int targetId) {
        for (int i = 0; i < subtasks.size(); i++) {
            Task child = subtasks.get(i);
            if (child.getId() == targetId) {
                subtasks.remove(i);
                return true;
            }
            if (child.removeSubtask(targetId)) {
                return true;
            }
        }
        return false;
    }
    public int countTotal() {
        int count = 1;
        for (Task child : subtasks) {
            count += child.countTotal();
        }
        return count;
    }
// Recursively search the subtree from this task; return null if not found
    public Task findById(int targetId) {
        if (id == targetId) return this;
        // Find the target task by recursion
        // Search each subtree because a task can be nested at any depth.
        for (Task child : subtasks) { 
            Task found = child.findById(targetId); 
            if (found != null) return found; 
        }
        return null;
    }
    // Returns count of incomplete tasks in this task and its full subtree; parent completion status is independent of children
    public int countIncomplete() {
        int count = completed ? 0 : 1;
        // Recursively count this task and its subtasks, then add the result to count
        for (Task child : subtasks) count += child.countIncomplete();
        return count;
    }
    // Prints current task and its descendants; indentation indicates hierarchy level
    public void printTree(String indent) {
        System.out.println(indent + (completed ? "[x] " : "[ ] ") + id + ": " + title + (dueDate == null ? "" : " (due " + dueDate + ")"));
        for (Task child : subtasks) child.printTree(indent + "  ");
    }
}
