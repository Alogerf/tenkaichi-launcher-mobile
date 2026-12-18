#!/bin/bash
# Compila o APK (debug). Requer: dmz-tools (JDK17/JDK8/SDK) em /home/alogerf/dmz-tools
export JAVA_HOME=/home/alogerf/dmz-tools/jdk-17.0.20.1+1
export ANDROID_HOME=/home/alogerf/dmz-tools/sdk
cd /home/alogerf/dmz-pojav
./gradlew "${1:-assembleDebug}" --no-daemon
