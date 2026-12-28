#!/usr/bin/env bash
# Kopiert das CLI nach ~/.local, es läuft danach unabhängig von diesem Ordner.
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
app="$HOME/.local/share/mediasystem-cli/app"
install -D -m 755 "$root/bin/mediasys-test" "$app/bin/mediasys-test"
install -D -m 644 "$root/compose.test.yaml" "$app/compose.test.yaml"
mkdir -p "$HOME/.local/bin"
ln -sfn "$app/bin/mediasys-test" "$HOME/.local/bin/mediasys-test"
echo "Installiert: mediasys-test"
