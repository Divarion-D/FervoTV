#!/bin/bash
set -euo pipefail
export GRADLE_USER_HOME="$PWD/.gradle/user-home"
export JAVA_TOOL_OPTIONS="-Duser.home=$PWD/.gradle/java-home"
export JAVA_HOME=/home/divarion_d/.local/share/jdk-17
export ANDROID_HOME=/home/divarion_d/Android/Sdk
exec ./gradlew --offline --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process --console=plain -I /tmp/fervo-robolectric-offline.init.gradle "$@"
