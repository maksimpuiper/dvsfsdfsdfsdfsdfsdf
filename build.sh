#!/usr/bin/env bash
set -e
java -version
gradle build
echo "Finished. The mod JAR is in build/libs/"
