#!/bin/bash

export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ADB="/Applications/Meta Quest Developer Hub.app/Contents/Resources/bin/adb"
export PATH="$PATH:/Applications/Meta Quest Developer Hub.app/Contents/Resources/bin"

echo "=========================================="
echo "   Building & Installing Local App..."
echo "=========================================="

./gradlew assembleDebug

if [ $? -ne 0 ]; then
    echo "❌ Build failed!"
    exit 1
fi

echo "✅ Build Successful. Installing via ADB..."
$ADB install -r -d "app/build/outputs/apk/debug/app-debug.apk"

if [ $? -ne 0 ]; then
    echo "❌ ADB install failed. Make sure your Meta Quest is connected, turned on, and USB debugging is allowed."
    exit 1
fi

echo "✅ Installed successfully. Clearing old logs..."
$ADB logcat -c

echo "🚀 Starting app on headset..."
$ADB shell monkey -p com.example.spatial -c android.intent.category.LAUNCHER 1

echo ""
echo "=========================================================================="
echo " 🎧 Put on your headset and reproduce the crash!"
echo " 🛑 Once the app crashes, press Ctrl+C here in the terminal to stop logging."
echo "=========================================================================="

$ADB logcat -v time AndroidRuntime:E FATAL:E com.example.spatial:D *:S > crash_log.txt
