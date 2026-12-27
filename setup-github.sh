#!/usr/bin/env bash
set -euo pipefail
repo=Hrideshsrivastava/QuietHome
[[ $(gh api user --jq .login) == Hrideshsrivastava ]]
if ! gh repo view "$repo" >/dev/null 2>&1; then gh repo create "$repo" --public; fi
[[ $(gh api "repos/$repo" --jq .visibility) == public ]]
dir=${SIGNING_DIR:-../private-signing}
if [[ ! -d .git ]]; then
  git init -b main
  git add .github/workflows/release.yml .gitignore *.java *.sh *.md AndroidManifest.xml res
  git commit -m "Build Quiet Home with signed Android updates"
fi
git push "https://github.com/$repo.git" main
base64 < "$dir/QuietHome.p12" | tr -d '\n' | gh secret set SIGNING_KEY -R "$repo"
gh secret set STORE_PASS -R "$repo" < "$dir/password"
git tag -l v0.11.0 | grep -qx v0.11.0 || git tag v0.11.0
git push "https://github.com/$repo.git" refs/tags/v0.11.0
