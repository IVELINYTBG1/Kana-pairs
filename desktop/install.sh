#!/usr/bin/env bash
# Installs Kana Pairs desktop for the current user on any Linux distribution.
# Fully self-contained (bundled Java runtime) — nothing to install first.
set -euo pipefail

SRC_DIR="$(cd "$(dirname "$0")" && pwd)/kana-pairs"
APP_DIR="$HOME/.local/share/kana-pairs/app"
BIN_DIR="$HOME/.local/bin"
DESKTOP_DIR="$HOME/.local/share/applications"

if [ ! -x "$SRC_DIR/bin/kana-pairs" ]; then
    echo "Can't find the kana-pairs app directory next to this script." >&2
    exit 1
fi

mkdir -p "$BIN_DIR" "$DESKTOP_DIR" "$(dirname "$APP_DIR")"
rm -rf "$APP_DIR"
cp -r "$SRC_DIR" "$APP_DIR"

cat > "$BIN_DIR/kana-pairs" <<EOF
#!/usr/bin/env bash
# AWT windows render blank on non-reparenting Wayland compositors
# (Hyprland, Sway, ...) without this. Harmless everywhere else.
export _JAVA_AWT_WM_NONREPARENTING=1
exec "$APP_DIR/bin/kana-pairs" "\$@"
EOF
chmod +x "$BIN_DIR/kana-pairs"

cat > "$DESKTOP_DIR/kana-pairs.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=Kana Pairs
Comment=Learn hiragana and katakana — syncs with your phone over Wi-Fi
Exec=$BIN_DIR/kana-pairs
Terminal=false
Categories=Education;Languages;
StartupWMClass=MainKt
EOF

echo "Installed. Launch with 'kana-pairs' or from your app menu."
echo "Your collection lives in ~/.local/share/kana-pairs/kana.db"
