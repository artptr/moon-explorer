#!/usr/bin/env bash
# Record the moon CLI output for the test workspace.
# The tests use the recorded files. They do not start the moon CLI.
# Refer to docs/development.md.
#
# Usage:
#   scripts/record-test-data.sh            Record the output of the moon version in workspace/package.json in moon/.
#   scripts/record-test-data.sh --minimum  Record the output of the minimum moon version in moon-minimum/.
#                                          The file moon-minimum/moon-version.txt gives the minimum version.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
workspace="$root/src/test/testData/workspace"
out="$root/src/test/testData/moon"
minimum=false

case "${1:-}" in
  "") ;;
  --minimum)
    minimum=true
    out="$root/src/test/testData/moon-minimum"
    ;;
  *)
    echo "usage: $0 [--minimum]" >&2
    exit 2
    ;;
esac

# Write each file to a temporary directory first. If a moon command fails, the script stops, and the recorded files do not change.
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

cd "$workspace"

if [[ "$minimum" == true ]]; then
  # The file contains the output of 'moon --version', for example 'moon 2.0.0'.
  version="$(sed -n 's/^moon //p' "$out/moon-version.txt")"
  if [[ -z "$version" ]]; then
    echo "error: $out/moon-version.txt does not contain a moon version" >&2
    exit 1
  fi
  # Install the minimum version in a temporary directory. Thus package.json and node_modules of the workspace do not change.
  npm install --prefix "$tmp/npm" --no-audit --no-fund --silent --save-exact "@moonrepo/cli@$version"
  moon="$tmp/npm/node_modules/.bin/moon"
else
  # Install the moon version that package.json gives.
  npm ci --no-audit --no-fund --silent
  moon="$workspace/node_modules/.bin/moon"
fi

# A different moon version cannot always read the cache of the previous version. Thus remove the cache.
rm -rf "$workspace/.moon/cache"

mkdir -p "$tmp/out"
"$moon" --version > "$tmp/out/moon-version.txt"
# The output of moon query projects contains the absolute path of each project root.
# Replace the path of the workspace with /workspace. Thus the file does not contain paths of this computer.
"$moon" query projects | sed "s|$workspace|/workspace|g" > "$tmp/out/query-projects.json"

# The output of moon task-graph contains all tasks and their dependencies. This includes the internal tasks.
"$moon" task-graph --json | sed "s|$workspace|/workspace|g" > "$tmp/out/task-graph.json"

# Record one inherited task, one inherited task that a project changes, and one local task.
for target in api:audit web:lint web:build; do
  "$moon" task "$target" --json > "$tmp/out/task-${target/:/-}.json"
done

# The output of moon templates contains the absolute path of each template root.
"$moon" templates --json | sed "s|$workspace|/workspace|g" > "$tmp/out/templates.json"

# moon writes the JSON schemas of the configuration files to .moon/cache/schemas. The script removed the cache. Thus use --force.
"$moon" sync config-schemas --force
mkdir -p "$tmp/out/schemas"
cp "$workspace/.moon/cache/schemas/"*.json "$tmp/out/schemas/"

# moon writes the Windows shell "pwsh" only if PowerShell 7 is on the computer. If PowerShell 7 is not on the computer, moon writes "powershell".
# Replace "powershell" with "pwsh". Thus the recorded files are the same on all computers.
for file in "$tmp/out"/*.json; do
  sed 's/"windowsShell": *"powershell"/"windowsShell": "pwsh"/g' "$file" > "$file.tmp"
  mv "$file.tmp" "$file"
done

# The recorded files must not contain paths of this computer.
if grep -rqF "$root" "$tmp/out"; then
  echo "error: the recorded files contain the path $root" >&2
  exit 1
fi

mkdir -p "$out"
rm -rf "$out/schemas"
cp -R "$tmp/out"/* "$out/"

# The cache now contains the schemas of the minimum version, but node_modules contains the newest moon.
# The plugin writes the schemas only when a file is missing. Thus remove the cache.
if [[ "$minimum" == true ]]; then
  rm -rf "$workspace/.moon/cache"
fi

echo "Recorded the output of $(cat "$out/moon-version.txt") in $out"
