@echo off
if not exist out mkdir out
javac -cp "lib\junit-platform-console-standalone-1.7.2.jar" -d out src\tasktree\*.java test\tasktree\*.java
if errorlevel 1 exit /b 1
java -jar lib\junit-platform-console-standalone-1.7.2.jar execute --class-path out --scan-class-path
