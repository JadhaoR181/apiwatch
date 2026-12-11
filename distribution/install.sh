#!/bin/sh
# Run from an extracted, checksum-verified archive. No sudo, network, or shell profile changes.
set -eu
SRC=$(CDPATH= cd -P "$(dirname "$0")" && pwd)
VERSION=$(cat "$SRC/VERSION")
printf '%s\n' "$VERSION" | grep -Eq '^[0-9]+\.[0-9]+\.[0-9]+$' || { echo 'Invalid package version' >&2; exit 2; }
ROOT="$HOME/.local/share/apiwatch"
BIN="$HOME/.local/bin"
DEST="$ROOT/versions/$VERSION"
SHIM="$BIN/apiwatch"
[ -x "$SRC/bin/apiwatch" ] && [ -x "$SRC/runtime/bin/java" ] && [ -f "$SRC/lib/apiwatch.jar" ] || { echo 'Incomplete package' >&2; exit 2; }
mkdir -p "$ROOT/versions" "$BIN"
# Never overwrite a non-APIWatch executable or a symlink.
if [ -e "$SHIM" ] || [ -L "$SHIM" ]; then
  if [ -L "$SHIM" ] || ! grep -qx '# APIWatch managed launcher' "$SHIM"; then
    echo "Refusing to overwrite $SHIM" >&2; exit 2
  fi
fi
if [ -e "$DEST" ] || [ -L "$DEST" ]; then
  echo "Version already installed at $DEST; use the existing copy or remove it after stopping APIWatch." >&2; exit 2
fi
STAGE=$(mktemp -d "$ROOT/versions/.install.XXXXXXXX")
TEMP_SHIM=$(mktemp "$BIN/.apiwatch.XXXXXXXX")
trap 'rm -rf "$STAGE"; rm -f "$TEMP_SHIM"' EXIT HUP INT TERM
cp -pR "$SRC/." "$STAGE/"
"$STAGE/bin/apiwatch" --version
mv "$STAGE" "$DEST"
printf '%s\n' '#!/bin/sh' '# APIWatch managed launcher' "exec \"\$HOME/.local/share/apiwatch/versions/$VERSION/bin/apiwatch\" \"\$@\"" > "$TEMP_SHIM"
chmod 755 "$TEMP_SHIM"
mv -f "$TEMP_SHIM" "$SHIM"
printf 'Installed APIWatch %s at %s\n' "$VERSION" "$DEST"
printf '%s\n' 'Add $HOME/.local/bin to PATH if needed: export PATH="$HOME/.local/bin:$PATH"'
