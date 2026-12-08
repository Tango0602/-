#!/bin/sh
mkdir -p out
javac -d out src/tasktree/*.java && java -cp out tasktree.Client
