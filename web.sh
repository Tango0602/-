#!/usr/bin/env sh
set -eu
mkdir -p out
javac -d out src/tasktree/*.java
exec java -cp out tasktree.WebServer "$@"
