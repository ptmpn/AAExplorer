# AAExplorer (parked-only browser)

A full-window Chrome-style browser with tabs and bookmarks, for a Pixel 9 Pro XL
with a Hyundai Ioniq 5 N Line. Personal use only.

- The browser fills its window. There is no map in the app; use the car's own map.
- Floating buttons at top left: back, forward, refresh, expand. Expand opens the full toolbar with
  bookmarks, address bar and settings, and below it each tab as its own card, one per line (up to
  8), with a round + button. The page behind is blurred.
- Toolbar layout: floating buttons (default), or a side bar on the left.
  Position, hide timer and swipe apply to floating only.
- Home and new tab page: a search box and big bookmark cards with a delete button each; the
  last card adds a bookmark. Home turns the open tab into this page.
- Settings, laid out like Chrome's (a list with pop-up choices): UI size, theme (auto, light, dark), style (flat or glassy), toolbar position (four
  corners), hide toolbar after (1s to 20s, or never), clear cache (keeps sign-ins).
- Expanding, collapsing, adding and closing tabs are animated. A hidden toolbar slides back on any
  touch or scroll in the browser. Swiping up or down on the floating buttons hides them at once.
- A video's full screen button fills the whole app window.
- Driving: Android Auto takes the app off the screen; sound continues, and Android Auto shows a media card over its own map.

## Build

```bash
sh ~/Projects/car-media/build.sh
```

Needs the Android SDK (build tools 36.0.0, platform 36) and JDK 17. Android Studio/Gradle also works.

## Test on the emulator

Start an emulator, then run:

```bash
sh ~/Projects/car-media/sim.sh install
```

The emulator cannot run Android Auto, so this checks the app only, not how the car lays it out.

## Test on Android Auto beta

### Prepare the phone

1. On the phone, join the Android Auto beta in the Play Store (Android Auto page, "Join the beta") and update.
   The new layout is switched on by Google per account, so it may not appear straight away.
2. Settings, About phone, tap "Build number" 7 times, then turn on **USB debugging**.
3. Plug the phone into the Mac, accept the prompt, and find its serial:

```bash
~/Library/Android/sdk/platform-tools/adb devices
```

4. Install:

```bash
~/Library/Android/sdk/platform-tools/adb -s <serial> install -r ~/Projects/car-media/app/build/outputs/apk/debug/app-debug.apk
```

5. Open **AAExplorer** on the phone once and close it again.
6. In Android Auto settings, tap **Version** 10 times, then three-dot menu, **Developer settings**,
   turn on **Unknown sources**.

**Installing so the car lists it:** what worked was opening the APK on the phone with the system
**Package installer** (the same record AABrowser has), with no media-app registration in the app.
Installing from the Mac, or through the Files app, did not give a working entry.

### A. In the car

Park, connect and open AAExplorer from the launcher.

### B. At the desk (Desktop Head Unit)

1. Android Studio, Settings, Android SDK, **SDK Tools**, install **Android Auto Desktop Head Unit Emulator**.
2. On the phone, Android Auto, three-dot menu, **Start head unit server**.
3. Then:

```bash
~/Library/Android/sdk/platform-tools/adb -s <serial> forward tcp:5277 tcp:5277
```

```bash
~/Library/Android/sdk/extras/google/auto/desktop-head-unit
```

The desk head unit may not show the new beta layout.

### What to check

- Is AAExplorer listed, and does it open full screen or in a smaller window?
- Play YouTube and Monomax, try full screen.
- Start driving, with a passenger watching the screen: the app must leave the screen. Check that
  sound continues and a media card appears over the map.
  **If the video stays visible, stop using the app and fix that first.**

## Driving

The app does no driving detection of its own (no GPS). It is declared as a parked app
(`appCategory="game"`), and Android Auto documents that it exits parked apps when the car moves:
https://developer.android.com/training/cars/platforms/android-auto
This has not yet been confirmed in the Ioniq 5 with this app.

## Tested and not tested

Tested on an Android emulator: floating toolbar, tabs, adding, editing and deleting bookmarks,
UI size, dark theme, YouTube playback, sound continuing from the home screen.
YouTube full screen was tested before the toolbar redesign, not since.
Also on the emulator: expand, add-tab and remove-tab animations, glassy style (light and dark),
toolbar at top right and bottom right, 5s auto-hide and return on tap, Never, Clear cache.
Not checked: collapse animation mid-way, bottom left, 10s/15s/20s, return on scroll.

In the car: the browser opens full screen and the media card appears over the Android Auto map.
The build with the in-app map removed was checked on the emulator, not yet in the car.

Not tested: driving behaviour, Monomax, Netflix, HBO Max, any sign-in.

- Google usually refuses Google sign-in inside an app's built-in browser.
- A site whose player sits in an embedded frame from another domain may get no media card.
- Android Auto shows the app full screen; it has no side pane beside the car's map.

## Phone and car together

While a car is connected, the phone app is a remote control: address bar, tabs, bookmarks
and settings, with the page shown only on the car. Settings, Page scale (0.6, 0.8, 1, 1.2, 1.5 or 2; 1 by default) sets how small pages are drawn.

## Steering wheel buttons

On a page: previous goes back, next goes forward, play/pause presses Enter. While sound is
playing, a video is full screen or you have paused one: previous and next seek 10 seconds
(hold to keep seeking) and play/pause pauses or resumes.

Settings, Style also has Crayon and Neon: glowing borders, multicolour or purple and pink, on the
toolbar, tabs, start page and bookmarks. Use the dark theme to have them on black.

Settings, Tabs position puts a bar of tabs on the top, left, right or bottom of the page (left by
default; it can be hidden). It is hidden during full-screen video.

Settings, Restart browser reloads the pages if one no longer fits the screen. Tabs, bookmarks
and sign-ins stay; playback stops.

Settings, User agent asks sites for their Desktop (default) or Mobile pages.

With a tab bar, neither layout has a panel button (floating buttons gain Home and Settings): the address bar and star are at the left of a
top or bottom bar, and in the open tab's popover on a left or right bar.
