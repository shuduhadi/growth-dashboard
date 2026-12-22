#!/usr/bin/env bash
# Builds the app, copies it to ~/growth-app and restarts it.
set -euo pipefail

cd "$(dirname "$0")/.."
app="$HOME/growth-app"

mvn -q clean package dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory=target/lib

# Build the new copy next to the old one, then swap them
rm -rf "$app.new"
mkdir -p "$app.new"
cp -r target/classes target/lib "$app.new/"
rm -rf "$app.old"
if [ -d "$app" ]; then mv "$app" "$app.old"; fi
mv "$app.new" "$app"

systemctl --user restart growth.service
echo "Growth is updated"
