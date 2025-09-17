#!/bin/bash

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
# Set the POM file path
POM_FILE="$AGENT_APPLICATION/pom.xml"

# Check if the POM file exists
if [ ! -f "$POM_FILE" ]; then
    echo "ERROR: POM file not found at $POM_FILE"
    exit 1
fi

# Run Maven Spring Boot application
$SCRIPT_DIR/../../mvnw -U -f "$POM_FILE" -Dmaven.test.skip=true spring-boot:run