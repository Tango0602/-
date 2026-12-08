# TaskTree

## What Problem Does TaskTree Solve?

TaskTree is a Java command-line application that helps university students organise coursework, personal projects, and revision plans. Users can break large goals into smaller tasks, assign optional due dates, track completion, and see how many tasks remain. Tasks can contain nested subtasks, and each task has an independent completion status: completing a parent task does not automatically complete its subtasks.

## Program Structure

- `Task` represents one task, including its ID, title, optional due date, completion status, and subtasks. Its recursive methods search, count, and display the task tree.
- `TaskManager` creates tasks, assigns IDs, connects subtasks to parent tasks, finds tasks, and counts incomplete work.
- `TaskFileHandler` saves and loads task data in a pipe-separated text file.
- `Client` provides the command-line menu and handles user interaction.

Task data is stored locally in plain text. Each record contains the task ID, parent ID, completion status, due date, and title. This preserves the task hierarchy and allows the file to be read in a text editor.



## How to Use

- Choose **1** to add a top-level task. Enter its title and, if needed, a due date in `YYYY-MM-DD` format. Leave the date blank if there is no due date.
- Choose **2** to add a subtask. Enter the parent task's ID, then the subtask's title and optional due date.
- Choose **3** to display all tasks and their subtasks.
- Choose **4** and enter a task ID to mark that task as complete.
- Choose **5** to view the number of incomplete tasks.
- Choose **6** to save the task list.
- Choose **0** to save and exit.

Tasks are saved in `tasks.txt` in the current working directory. When using the supplied scripts from the project directory, this is the `TaskTree` directory. The file is created when you save or exit and is loaded when the application starts.
## Requirements

- Java Development Kit (JDK) 11 or later. The application uses `Path.of`, which is available from Java 11.
- A terminal or command prompt.
- The JUnit test runner is included in `lib`; no separate test dependency download is needed.

Check Java installation with:

```text
java -version
javac -version
```

## Compile and Run

Run commands from the `TaskTree` project directory. On Windows, use:

```bat
run.bat
```

On macOS or Linux, use:

```sh
chmod +x run.sh
./run.sh
```

These scripts compile the source files into the `out` directory and start `tasktree.Client`. To compile and start the application manually on macOS or Linux:

```sh
mkdir -p out
javac -d out src/tasktree/*.java
java -cp out tasktree.Client
```

In Windows Command Prompt, the equivalent compile command is `javac -d out src\tasktree\*.java`, followed by `java -cp out tasktree.Client`.

## Run the Tests

JUnit Platform Console Standalone 1.7.2 is included at `lib/junit-platform-console-standalone-1.7.2.jar`. From the project directory, run `test.bat` on Windows or `./test.sh` on macOS/Linux. The test script compiles the application and test sources, then runs the discovered JUnit tests.

To run the tests manually on macOS or Linux:

```sh
mkdir -p out
javac -cp 'lib/junit-platform-console-standalone-1.7.2.jar' -d out src/tasktree/*.java test/tasktree/*.java
java -jar lib/junit-platform-console-standalone-1.7.2.jar execute --class-path out --scan-class-path
```
## Acknowledgements

The design of this project was informed by the task model, separation of business logic and file handling in *Task Tracker CLI Java*, and the menu-based command-line interaction in *TaskManagerCLI*. These projects were consulted as sources of design ideas only. No source code was copied; the TaskTree implementation was written independently to meet the assignment requirements.
