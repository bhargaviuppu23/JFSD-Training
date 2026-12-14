#!/usr/bin/env bash
set -euo pipefail

echo "=== Compiling ChennaiRideApp (Java 17) ==="
mkdir -p out
find src -name "*.java" > sources.txt
javac --release 17 -encoding UTF-8 -d out @sources.txt
rm -f sources.txt
echo "Compilation SUCCEEDED."

echo ""
echo "=== Running ChennaiRideApp (12 Simulated-Day Scenarios) ==="
java -Dfile.encoding=UTF-8 -cp out com.ridehailing.app.ChennaiRideApp

echo ""
echo "=== Running SelfCheck ==="
java -Dfile.encoding=UTF-8 -cp out com.ridehailing.check.SelfCheck
