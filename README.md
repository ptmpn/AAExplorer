<p align="center">
  <img src="docs/icon.png" width="140" alt="AAExplorer icon">
</p>

<h1 align="center">AAExplorer</h1>

<p align="center"><b>Your web, on your car's big screen, while you're parked.</b></p>

<p align="center">
  <a href="https://github.com/ptmpn/AAExplorer/releases/latest"><img src="https://img.shields.io/badge/Download-Latest%20release-306FC7?style=for-the-badge" alt="Download the latest release"></a>
  <a href="https://ko-fi.com/ptmpn"><img src="https://img.shields.io/badge/Back%20me%20on-Ko--fi-DA3832?style=for-the-badge&logo=ko-fi&logoColor=white" alt="Back me on Ko-fi"></a>
</p>

Charging, waiting or taking a break? AAExplorer turns your Android Auto display into a
comfortable web browser, so the wait becomes your show time.

## Why you'll like it

### 🌐 A real browser in your car
- **Tabs and bookmarks**, just like the browser you already know, with up to 8 tabs.
- **A home page of big bookmark cards**: one tap to your favourite sites.
- **Desktop or mobile sites**, your choice, with page scale from 0.6 to 2.

### 🎬 Made for watching
- **True full screen** when you press a video's full screen button.
- **Sound keeps playing** when you switch back to your map, with a media card on Android Auto.
- **Steering wheel control**: seek, skip and pause without reaching for the screen.

### 🎨 Yours to style
- **Four styles**: Glass, Flat, Crayon and Neon.
- **Light, dark or automatic** theme, and adjustable button size.
- **Floating bar or sidebar** controls, with tabs on the left, top, right, bottom or hidden.

### 📱 Your phone is the remote
- While the car is connected, type addresses, switch tabs and manage bookmarks from your phone.

## Steering wheel buttons

| Button | On a web page | While watching |
|---|---|---|
| Previous | Back | Rewind 10 seconds (hold to keep going) |
| Next | Forward | Skip 10 seconds (hold to keep going) |
| Previous / Next twice quickly | | Previous / next video |
| Play / Pause | Enter | Play or pause |

Previous and next video use the website's own buttons, so they depend on the site.

## Installation

**You need:** a phone with **Android 15 or newer** and a car with Android Auto.

1. On your phone, open the [latest release](https://github.com/ptmpn/AAExplorer/releases/latest)
   and download the `.apk` file.
2. Open the downloaded file with **Package installer** and tap **Install**. If Android asks, allow
   your browser to install apps. Opening it this way matters: other install methods may not make
   the app appear in your car.
3. Open **AAExplorer** once on the phone, then close it.
4. Open Android Auto settings, tap **Version** 10 times, then choose the three-dot menu,
   **Developer settings**, and turn on **Unknown sources**.
5. Park, connect to your car and open **AAExplorer** from the Android Auto launcher.

**Tip:** for Android Auto's newer side-by-side layout, join the Android Auto beta in the Play
Store. Google switches the layout on per account, so it may not appear straight away.

**Good to know:** this is a personal project shared outside the Play Store, signed with a debug
key, so your phone may warn you before installing. To update, download the newest release and
install it over the old one.

## Driving

AAExplorer is made for use **while parked**. It does no driving detection of its own (no GPS). It
is declared as a parked app (`appCategory="game"`), and Android Auto documents that it exits parked
apps when the car moves:
https://developer.android.com/training/cars/platforms/android-auto

### How to allow side-seat browsing while driving

> [!CAUTION]
> **Not recommended. This is dangerous.** A screen playing video can distract the driver, even when
> a passenger is the one browsing, and may be illegal where you live. It can cause serious injury
> or death to you and others. If you do it anyway, it is entirely **at your own risk**.

Check this out https://github.com/AndreyPavlenko/aa-proxy-wireless

## For developers

```bash
sh build.sh
```

Needs the Android SDK (build tools 36.0.0, platform 36) and JDK 17. To try it on a running
emulator: `sh sim.sh install`. The emulator cannot run Android Auto.

## Support

If AAExplorer made your charging stop more fun, you can
[**back me on Ko-fi**](https://ko-fi.com/ptmpn). ☕
