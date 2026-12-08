package tasktree;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Scanner;

public class Client {
    public static void main(String[] args) {
        Path file = Path.of("tasks.txt");
        TaskFileHandler storage = new TaskFileHandler();
        TaskManager manager;

        // Restore saved tasks at startup; use an empty manager if the file cannot be read.
        try {
            manager = storage.load(file);
        } catch (IOException ex) {
            System.out.println("Could not load tasks: " + ex.getMessage());
            manager = new TaskManager();
        }

        // Keep showing the menu until the user chooses to save and exit.
        try (Scanner input = new Scanner(System.in)) {
            boolean running = true;
            while (running) {
                System.out.println("\nTaskTree | 1 Add  2 Add subtask  3 List  4 Complete  5 Count open  6 Save  0 Exit");
                System.out.print("Choice: ");
                String choice = input.nextLine().trim();

                try {
                    switch (choice) {
                        case "1":
                            Task addedTask = manager.addTask(readTitle(input), readDate(input), null);
                            System.out.println("Task added. Task ID: " + addedTask.getId());
                            break;
                        case "2":
                            System.out.print("Parent ID: ");
                            int parentId = Integer.parseInt(input.nextLine());
                            Task subtask = manager.addTask(readTitle(input), readDate(input), parentId);
                            System.out.println("Subtask added. Task ID: " + subtask.getId());
                            break;
                        case "3":
                            if (manager.getRoots().isEmpty()) {
                                System.out.println("No tasks yet.");
                            } else {
                                for (Task task : manager.getRoots()) {
                                    task.printTree("");
                                }
                            }
                            break;
                        case "4":
                            System.out.print("Task ID: ");
                            manager.markComplete(Integer.parseInt(input.nextLine()));
                            System.out.println("Marked complete.");
                            break;
                        case "5":
                            System.out.println("Incomplete tasks: " + manager.countIncomplete());
                            break;
                        case "6":
                            storage.save(manager, file);
                            System.out.println("Saved to " + file.toAbsolutePath());
                            break;
                        case "0":
                            storage.save(manager, file);
                            running = false;
                            break;
                        default:
                            System.out.println("Choose one of the listed options.");
                    }
                } catch (IllegalArgumentException | IOException ex) {
                    System.out.println("Unable to complete action: " + ex.getMessage());
                }
            }
        }
    }

    private static String readTitle(Scanner input) {
        System.out.print("Title: ");
        return input.nextLine();
    }

    private static LocalDate readDate(Scanner input) {
        while (true) {
            System.out.print("Due date (YYYY-MM-DD, blank for none): ");
            String value = input.nextLine().trim();
            if (value.isEmpty()) {
                return null;
            }
            try {
                return LocalDate.parse(value);
            } catch (java.time.format.DateTimeParseException ex) {
                System.out.println("Invalid date. Please enter a valid date in YYYY-MM-DD format, or leave it blank.");
            }
        }
    }
}
