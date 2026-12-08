#!/bin/sh
mkdir -p out
javac -cp 'lib/junit-platform-console-standalone-1.7.2.jar' -d out src/tasktree/*.java test/tasktree/*.java && java -jar lib/junit-platform-console-standalone-1.7.2.jar execute --class-path out --scan-class-path
