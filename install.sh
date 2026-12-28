#!/usr/bin/env bash
# Verlinkt die Befehle nach ~/.local/bin
set -euo pipefail
script="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/bin/mediasys-test"
target="$HOME/.local/bin"
mkdir -p "$target"
ln -sfn "$script" "$target/mediasys-test"
for cmd in refresh status logs stop reset-db; do
  ln -sfn "$script" "$target/mediasys-test-$cmd"
done
echo "Befehle installiert in $target"
