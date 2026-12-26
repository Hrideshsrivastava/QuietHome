#!/usr/bin/env bash
set -euo pipefail
repo=Hrideshsrivastava/QuietHome
tag=$(cat tag.txt)
latest=$(gh release list --repo "$repo" --exclude-drafts --exclude-pre-releases --json tagName,isLatest --jq '.[] | select(.isLatest) | .tagName')
if [[ -n "$latest" ]]; then
  previous=$(mktemp -d)
  gh release download "$latest" --repo "$repo" -p version.txt -D "$previous"
  old=$(cat "$previous/version.txt")
  [[ "$old" =~ ^[1-9][0-9]*$ && $(cat version.txt) -gt "$old" ]] || { echo "Increase versionCode"; exit 1; }
fi
gh release create "$tag" QuietHome.apk QuietHome.apk.sha256 version.txt --repo "$repo" --target "${GITHUB_SHA:-main}" --latest --title "Quiet Home $tag" --notes-file RELEASE.md
