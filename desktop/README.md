# Kana Pairs — Linux desktop

The same Anki-style scheduler, seed collection and Wi-Fi sync engine as the
Android app. **Self-contained** — ships its own Java runtime, so it runs on
any Linux distribution (Fedora, Ubuntu/Debian, Arch, openSUSE, …) with
nothing to install first. Tested on Hyprland (Wayland/XWayland).

## Install

```sh
./install.sh          # copies the app, adds a launcher + app-menu entry
kana-pairs            # or find "Kana Pairs" in your app menu
```

Or run in place without installing:

```sh
_JAVA_AWT_WM_NONREPARENTING=1 ./kana-pairs/bin/kana-pairs
```

(The env var prevents blank windows on Hyprland/Sway; the installed launcher
sets it for you.)

## Sync with your phone / watch / TV

No accounts. On the same Wi-Fi network:

1. On the phone: open **Sync** (⟳ icon on the home screen) and flip
   "This device" **on** — it shows an address like `192.168.1.23:8765`.
2. On the desktop: type that address into the sync field and hit **SYNC**.

Or the other way round: flip the desktop switch on and connect from the phone
using the address the desktop shows.

Words (including your own), scheduling progress, review history, streak and
XP all converge — last change wins per card, deletions are remembered.

## Hyprland niceties

The window class is `MainKt`, so you can add rules like:

```
windowrulev2 = float, class:(MainKt)
windowrulev2 = size 440 780, class:(MainKt)
```

## Build from source

```sh
cd desktop && ../gradlew createDistributable
# → build/compose/binaries/main/app/kana-pairs/
```

`../gradlew packageDeb` / `packageRpm` also work if you want native packages.
