@echo off
if not exist out mkdir out
javac -d out src\tasktree\*.java
if errorlevel 1 exit /b 1
java -cp out tasktree.WebServer %1
