#!/usr/bin/env bash
# ==============================================================================
# Automated Test Runner: SMS History Import & Database Verification
#
# This script:
# 1. Connects to an attached Android device or running emulator via adb.
# 2. Builds the debug app APK and androidTest APK.
# 3. Installs both APKs to the target device.
# 4. Grants runtime permissions (READ_SMS, POST_NOTIFICATIONS).
# 5. Pushes sms-history.txt samples to the device.
# 6. Runs SmsHistoryImportDeviceTest to parse the SMS export, commit to the
#    encrypted SQLCipher database, and assert that financial entries exist
#    with valid amounts, directions, currencies, and payment sources.
# 7. Outputs the financial database verification report and exits with 0 on success.
# ==============================================================================
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_DIR="$ROOT/android-app"
SAMPLE="${1:-$ROOT/sms-history.txt}"
DEVICE_DEST_DIR="/sdcard/Android/data/in.txnsense.app/files"
DEVICE_DEST_PATH="$DEVICE_DEST_DIR/sms-history.txt"
DEVICE_TMP_PATH="/data/local/tmp/sms-history.txt"

echo "=================================================================="
echo "          TXNSENSE AUTOMATED SMS IMPORT & DB TEST RUNNER         "
echo "=================================================================="

# 1. Verify sample file
if [[ ! -f "$SAMPLE" ]]; then
  echo "Error: Sample SMS file not found at: $SAMPLE" >&2
  echo "Usage: $0 [path/to/sms-history.txt]" >&2
  exit 2
fi

SAMPLE_SIZE=$(stat -c%s "$SAMPLE" 2>/dev/null || stat -f%z "$SAMPLE" 2>/dev/null || echo "0")
echo "[1/6] Sample file: $SAMPLE ($SAMPLE_SIZE bytes)"

# 2. Determine ADB target device
if [[ -n "${ANDROID_SERIAL:-}" ]]; then
  ADB=(adb -s "$ANDROID_SERIAL")
  echo "[2/6] Using device specified in ANDROID_SERIAL: $ANDROID_SERIAL"
else
  mapfile -t devices < <(adb devices | awk 'NR > 1 && $2 == "device" { print $1 }')
  if [[ ${#devices[@]} -eq 0 ]]; then
    echo "Error: No attached adb device or emulator found." >&2
    echo "Please connect a device with USB debugging enabled or start an emulator." >&2
    exit 1
  elif [[ ${#devices[@]} -gt 1 ]]; then
    echo "Error: Multiple devices attached (${devices[*]}). Set ANDROID_SERIAL to choose one." >&2
    exit 1
  fi
  ADB=(adb -s "${devices[0]}")
  DEVICE_MODEL=$("${ADB[@]}" shell getprop ro.product.model 2>/dev/null | tr -d '\r' || echo "Unknown")
  ANDROID_VER=$("${ADB[@]}" shell getprop ro.build.version.release 2>/dev/null | tr -d '\r' || echo "Unknown")
  echo "[2/6] Found connected device: ${devices[0]} ($DEVICE_MODEL, Android $ANDROID_VER)"
fi

# 3. Build APKs
echo "[3/6] Building debug app and androidTest APKs..."
(cd "$APP_DIR" && ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest --console=plain --quiet)

DEBUG_APK="$APP_DIR/app/build/outputs/apk/debug/app-debug.apk"
TEST_APK="$APP_DIR/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"

if [[ ! -f "$DEBUG_APK" || ! -f "$TEST_APK" ]]; then
  echo "Error: Built APKs not found. Build may have failed." >&2
  exit 1
fi

# 4. Install APKs & Grant permissions
echo "[4/6] Installing APKs to device..."
"${ADB[@]}" install -r -d "$DEBUG_APK" >/dev/null
"${ADB[@]}" install -r -d -t "$TEST_APK" >/dev/null

echo "Granting permissions and preparing device..."
"${ADB[@]}" shell pm grant in.txnsense.app android.permission.READ_SMS >/dev/null 2>&1 || true
"${ADB[@]}" shell pm grant in.txnsense.app android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
"${ADB[@]}" shell 'input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard' >/dev/null 2>&1 || true

# 5. Push SMS history samples to device
echo "[5/6] Pushing $SAMPLE to device..."
"${ADB[@]}" shell "mkdir -p '$DEVICE_DEST_DIR'" >/dev/null 2>&1 || true
"${ADB[@]}" push "$SAMPLE" "$DEVICE_DEST_PATH" >/dev/null
# Also push to /data/local/tmp as fallback
"${ADB[@]}" push "$SAMPLE" "$DEVICE_TMP_PATH" >/dev/null 2>&1 || true
"${ADB[@]}" shell "chmod 666 '$DEVICE_TMP_PATH'" >/dev/null 2>&1 || true

# 6. Execute automated instrumentation test
echo "[6/6] Running SmsHistoryImportDeviceTest on device..."
echo "------------------------------------------------------------------"

# Run test and capture output
TEST_OUTPUT=$("${ADB[@]}" shell am instrument -w -r \
  -e class in.txnsense.app.SmsHistoryImportDeviceTest \
  in.txnsense.app.test/androidx.test.runner.AndroidJUnitRunner 2>&1)

echo "$TEST_OUTPUT"

# Fetch detailed report from logcat
echo ""
"${ADB[@]}" logcat -d -s SmsHistoryImportTest | grep -A 20 "SMS IMPORT FINANCIAL DATABASE VERIFICATION REPORT" || true

echo "------------------------------------------------------------------"
if echo "$TEST_OUTPUT" | grep -q "OK (1 test)"; then
  echo ">>> SUCCESS: SMS history import and database verification PASSED!"
  echo ">>> Financial entries confirmed in SQLCipher database."
  exit 0
else
  echo ">>> FAILURE: Test did not pass or financial entries verification failed." >&2
  exit 1
fi
