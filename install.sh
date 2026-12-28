#!/usr/bin/env bash
# Builds and tests the CLI in a JDK container and installs it to ~/.local.
# Java does not have to be installed, the build runs in Docker.
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
app="$HOME/.local/share/testing/app"
cache="$HOME/.cache/testing-gradle"
mkdir -p "$cache" "$app" "$HOME/.local/bin"

docker run --rm --user "$(id -u):$(id -g)" -e GRADLE_USER_HOME=/gradle -e HOME=/tmp \
  -v "$cache:/gradle" -v "$root:/work" -w /work eclipse-temurin:25-jdk \
  ./gradlew --no-daemon --console=plain build installDist jlink

for part in bin lib repos; do
  rsync -a --delete "$root/build/install/testing/$part/" "$app/$part/"
done
rsync -a --delete "$root/build/runtime/" "$app/runtime/"

# Installed commit for "testing update" and "testing --version"
commit="$(git -C "$root" rev-parse HEAD)"
commit="${commit:0:12}"
[ -z "$(git -C "$root" status --porcelain)" ] || commit="$commit-dirty"
echo "$commit" > "$app/commit"

cat > "$HOME/.local/bin/testing" <<EOF
#!/bin/sh
JAVA_HOME="$app/runtime" TESTING_REPOS="$app/repos" exec "$app/bin/testing" "\$@"
EOF
chmod +x "$HOME/.local/bin/testing"
echo "Installed: testing"
