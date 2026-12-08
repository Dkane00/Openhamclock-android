# OpenHamClock for Android (TV, phone and tablet)

One small app that shows an [OpenHamClock](https://github.com/accius/openhamclock) server full
screen on **Android TV / Google TV / Fire TV**, and on **Android phones and tablets**. Use your own
server (for example over Tailscale) or the public openhamclock.com.

The app is only a window: the dashboard itself runs on the server, so updating the server
updates the app's dashboard too.

Based on the Android TV wrapper in the OpenHamClock project (MIT licence, see `LICENSE`).

## What it does

- **One APK for TVs, phones and tablets** (Android 5.0 and newer). It shows up in the TV home
  screen row and in the phone/tablet app drawer.
- **Settings screen** (shown on first start), usable with a TV remote or touch:
  - Server address (starts as `https://openhamclock.com/`; type your own server's address to
    use it), with a button to go back to openhamclock.com
  - Keep the screen on
  - Full screen (hide the status and navigation bars)
  - Open when the device starts (on by default on TVs, off on phones/tablets)
  - Page size 50–200% (TVs default to 75%, because a 1080p TV gives web pages only 960 px of width)
- **Remote / buttons:** BACK steps back in the page; at the start it opens a small menu
  (Reload / Settings / Exit). MENU opens the same menu. Arrows and OK go to the page.
- **TV remote helper** (`app/src/main/assets/tv-remote.js`, added to the page on TVs only):
  - The map counts as one item: arrows go from the map to the nearest button on it (zoom, lock,
    Flat/Azimuthal/3D, map style, Gray Line panel, Legend…), and from the edge buttons on to
    the next panel, instead of getting stuck or stepping through every spot marker.
    A gold frame and "Press OK to move the map" show when the remote is on the map itself.
  - OK presses buttons and ticks/unticks tick boxes.
  - **OK on the map** enters map mode (blue frame): arrows move the map, **BACK** leaves.
  - **OK again in map mode** starts DX mode: a red crosshair appears on the DX marker and the
    arrows move it (hold an arrow to move faster; near the edge the map scrolls). **OK or BACK**
    sets DX there and returns to map mode. If DX is locked in OpenHamClock, nothing changes.
  - **BACK closes OpenHamClock's own windows**, such as its Settings (opened from your callsign
    at the top left), before it opens the app's Reload/Settings/Exit menu.
  - Sliders work the same way (OK to change, OK/BACK to leave).
  - Every item the remote is on gets a gold outline.
- **"Can't reach" screen** with Retry and Settings when the server doesn't answer.
- **Old web engine warning:** OpenHamClock needs Android System WebView (Chrome) 87 or newer.
  Older devices get a clear message instead of a blank screen.
- Survives the web engine crashing (common on low-memory TV boxes) by starting it again.

## Open at start-up

Android 10 and newer only let an app open itself at boot if it may **"Display over other apps"**.
Saving Settings with start-up on opens that permission screen. If a TV has no such screen, allow it
over adb:

```bash
adb shell appops set io.github.dkane00.openhamclock SYSTEM_ALERT_WINDOW allow
```

## Build

Needs JDK 17 and the Android SDK (platform 35).

```bash
export JAVA_HOME=$HOME/tools/jdk17 ANDROID_HOME=$HOME/Android/Sdk
./gradlew assembleDebug
# -> app/build/outputs/apk/debug/app-debug.apk
```

## Install

```bash
adb install -r deliverables/OpenHamClock-1.0.0.apk
```

For a TV over the network: `adb connect <tv-ip>:5555` first.

## Tested

| Device | Android | Result |
|---|---|---|
| NVIDIA Shield TV | 11 | Dashboard, remote menu, Settings, page size, opens at boot (with Tailscale always-on) |
| Samsung Galaxy Tab S6 Lite (SM-P620) | 16 | Dashboard, touch, Settings, can't-reach screen, BACK menu |

Not yet tested: a phone, portrait orientation, Fire TV, Google TV.
