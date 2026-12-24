#!/bin/sh
# Copies the server code from the phone app's repository, so the Quality page sees the same links as the app.
# Run after the phone app's server code changes: core/tools/sync.sh /path/to/Cinedor
set -e
from="$1/core/src/main/java/com/example/data"
to="$(dirname "$0")/../src/main/java/com/example/data"
[ -d "$from/remote" ] || { echo "No server code in $from"; exit 1; }
rm -rf "$to/model" "$to/remote"
cp -r "$from/model" "$from/remote" "$to/"
