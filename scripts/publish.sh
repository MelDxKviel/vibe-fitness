#!/usr/bin/env bash
set -euo pipefail

tag="$GITHUB_REF_NAME"
[[ "$tag" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]
version=${tag#v}
api="repos/$GITHUB_REPOSITORY/releases"
draft=$(gh api "$api?per_page=100" | jq -er --arg tag "$tag" --arg sha "$GITHUB_SHA" \
  '.[] | select(.draft and .tag_name == $tag and .target_commitish == $sha) | .id') || {
  echo "::error::Prepare a signed draft for this commit with scripts/tag.ps1 before pushing the tag."
  exit 1
}
tools="$ANDROID_HOME/build-tools/35.0.0"
if [[ ! -x "$tools/apksigner" ]]; then
  "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "build-tools;35.0.0"
fi
dir=$(mktemp -d)
assets=$(gh api "$api/$draft/assets")
[[ $(jq length <<< "$assets") == 4 ]]
for file in Vibe-Fitness-{Phone,Watch}.apk SHA256SUMS.txt "Vibe-Fitness-$version.zip"; do
  id=$(jq -er --arg file "$file" '.[] | select(.name == $file) | .id' <<< "$assets")
  gh api -H 'Accept: application/octet-stream' "$api/assets/$id" > "$dir/$file"
done
for target in app wear; do
  label=Phone
  if [[ "$target" == wear ]]; then label=Watch; fi
  name="Vibe-Fitness-$label.apk"
  grep -Fq "versionName \"$version\"" "$target/build.gradle"
  code=$(awk '/versionCode / {print $2}' "$target/build.gradle")
  info=$("$tools/aapt" dump badging "$dir/$name")
  grep -Fq "package: name='fitness.vibe' versionCode='$code' versionName='$version'" <<< "$info"
  cert=$("$tools/apksigner" verify --print-certs "$dir/$name")
  grep -Fxq 'Signer #1 certificate SHA-256 digest: 6f007650b666576b90bc8849956d053e56bf1e08eea8af75667d916fe7140106' <<< "$cert"
  unzip -p "$dir/Vibe-Fitness-$version.zip" "$name" | cmp - "$dir/$name"
done
(
  cd "$dir"
  sha256sum Vibe-Fitness-{Phone,Watch}.apk | diff -i - <(tr -d '\r' < SHA256SUMS.txt)
)
gh api --method PATCH "$api/$draft" -F draft=false -f make_latest=true --jq .html_url
