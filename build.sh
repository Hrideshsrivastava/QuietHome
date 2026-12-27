#!/bin/bash
set -eu
b=${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}
a=${ANDROID_JAR:-$ANDROID_HOME/platforms/android-35/android.jar}
out=$(mktemp -d)
mkdir "$out/classes"
"$b/aapt2" compile --dir res -o "$out/res.zip"
"$b/aapt2" link --java "$out" -I "$a" --manifest AndroidManifest.xml -o "$out/app.apk" "$out/res.zip"
if [ -n "${ECJ:-}" ]; then
 java -jar "$ECJ" -1.8 -nowarn -bootclasspath "$a:$b/core-lambda-stubs.jar" -d "$out/classes" Home.java Compatibility.java Habits.java Dashboard.java Practice.java HabitBanner.java Analytics.java Reminder.java Focus.java Schedule.java Updates.java SessionAlarm.java Sky.java Scene.java Weather.java "$out/app/quiethome/launcher/R.java"
else
 javac --release 17 -cp "$a" -d "$out/classes" Home.java Compatibility.java Habits.java Dashboard.java Practice.java HabitBanner.java Analytics.java Reminder.java Focus.java Schedule.java Updates.java SessionAlarm.java Sky.java Scene.java Weather.java "$out/app/quiethome/launcher/R.java"
fi
"$b/d8" --min-api 34 --lib "$a" --output "$out" "$out"/classes/app/quiethome/launcher/*.class
zip -jq "$out/app.apk" "$out/classes.dex"
"$b/zipalign" -f 4 "$out/app.apk" "$out/aligned.apk"
if [[ ${UNSIGNED_ONLY:-} == 1 ]]; then cp "$out/aligned.apk" QuietHome-unsigned.apk; exit 0; fi
args=()
if [[ -n "${STORE_PASS:-}" ]]; then args=(--ks-pass env:STORE_PASS); fi
"$b/apksigner" sign "${args[@]}" --ks "$KEYSTORE" --out QuietHome.apk "$out/aligned.apk"
"$b/apksigner" verify --verbose QuietHome.apk
