#!/usr/bin/env bash
set -euo pipefail
b=${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}
cert=$("$b/apksigner" verify --print-certs QuietHome.apk | awk '/certificate SHA-256 digest:/ {print $NF}')
[[ "$cert" == 8504eac1a2bcea42436bea7a96cefb025ac77bdf5848efc6359ee74edb7f573a ]] || { echo "Unexpected signing key"; exit 1; }
"$b/aapt" dump badging QuietHome.apk | python3 -c '
import re,sys,pathlib
line=sys.stdin.readline()
match=re.match(r"package: name=\x27app\.quiethome\.launcher\x27 versionCode=\x27([1-9][0-9]*)\x27 versionName=\x27([0-9]+\.[0-9]+\.[0-9]+)\x27", line)
if not match: sys.exit("Package or version mismatch")
pathlib.Path("version.txt").write_text(match[1]+"\n")
pathlib.Path("tag.txt").write_text("v"+match[2]+"\n")'
if [[ ${GITHUB_REF_TYPE:-} == tag ]]; then [[ "$GITHUB_REF_NAME" == "$(cat tag.txt)" ]]; fi
sha256sum QuietHome.apk > QuietHome.apk.sha256
