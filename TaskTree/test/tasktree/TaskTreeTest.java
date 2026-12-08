package tasktree;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class TaskTreeTest {
    @Test
    void recursivelyFindsDeepTaskAndReturnsNullWhenMissing() {
        TaskManager manager = new TaskManager();
        Task parentTask = manager.addTask("A", null, null);
        Task childTask = manager.addTask("B", null, parentTask.getId());
        Task deepTask = manager.addTask("C", null, childTask.getId());

        assertSame(deepTask, manager.findTask(deepTask.getId()));
        assertNull(manager.findTask(99));
    }

    @Test
    void recursivelyCountsIncompleteTasksAcrossMixedTree() {
        TaskManager manager = new TaskManager();
        Task parentTask = manager.addTask("A", null, null);
        Task childTask = manager.addTask("B", null, parentTask.getId());
        manager.addTask("C", null, parentTask.getId());

        manager.markComplete(parentTask.getId());
        assertEquals(2, manager.countIncomplete());
        manager.markComplete(childTask.getId());
        assertEquals(1, manager.countIncomplete());
    }

    @Test
    void rejectsBlankTitlesAndUnknownParents() {
        TaskManager manager = new TaskManager();

        assertThrows(IllegalArgumentException.class, () -> manager.addTask(" ", null, null));
        assertThrows(IllegalArgumentException.class, () -> manager.addTask("child", null, 45));
    }

    @Test
    void completionOfMissingTaskIsRejectedAndEmptyManagerCountsZero() {
        TaskManager manager = new TaskManager();

        assertEquals(0, manager.countIncomplete());
        assertThrows(IllegalArgumentException.class, () -> manager.markComplete(1));
    }

    @Test
    void roundTripPreservesHierarchyStatusAndEscapedTitle() throws IOException {
        TaskManager manager = new TaskManager();
        Task parentTask = manager.addTask("Parent | title", LocalDate.of(2026, 12, 1), null);
        Task childTask = manager.addTask("Child", null, parentTask.getId());
        manager.markComplete(childTask.getId());
        Path file = Files.createTempFile("tasktree", ".txt");

        try {
            TaskFileHandler fileHandler = new TaskFileHandler();
            fileHandler.save(manager, file);
            TaskManager restoredManager = fileHandler.load(file);

            assertEquals("Parent | title", restoredManager.findTask(parentTask.getId()).getTitle());
            assertTrue(restoredManager.findTask(childTask.getId()).isCompleted());
            assertEquals(1, restoredManager.countIncomplete());
            assertEquals(3, restoredManager.addTask("Next", null, null).getId());
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    void missingDataFileLoadsEmptyManager() throws IOException {
        Path folder = Files.createTempDirectory("tasktree");

        try {
            assertEquals(0, new TaskFileHandler().load(folder.resolve("missing.txt")).countIncomplete());
        } finally {
            Files.deleteIfExists(folder);
        }
    }
}
