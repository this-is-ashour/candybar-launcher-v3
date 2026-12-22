# Candybar Launcher

A keypad-first home screen for the **Xiaomi ZMI Z1**, a rooted Android 4.4 phone with a T9 keypad and no touch screen.
It replaces the stock launcher with three classic phone interfaces: **Nokia Symbian (S60)**, **Sony Ericsson (W810i Walkman)**
and **Maemo (N900)**. Everything works with the keys.

| Nokia Symbian | Sony Ericsson | Maemo |
|:-:|:-:|:-:|
| ![](docs/img/s60/standby.png) | ![](docs/img/se/standby.png) | ![](docs/img/maemo/standby.png) |
| ![](docs/img/s60/menu.png) | ![](docs/img/se/menu.png) | ![](docs/img/maemo/menu.png) |

The phone's own apps were built for a touch screen, so the launcher brings its own keypad versions:

- Contacts, Messages (SMS) and the dialler
- Notes, Calendar, Clock, Calculator
- Camera, Gallery, Videos (with a keypad video player), Music, Sound recorder, File manager
- A web browser, Wi-Fi and hotspot screens, Settings
- Quick settings on a long press of the centre key
- A power menu in the same style on a long press of the red key: switch off, restart, screenshot, sound profile, airplane mode
- Keypad lock
- Nokia look and feel: over 40 themes, S60 menu views, plain S60 and Series 40 standby screens, own wallpaper, theme effects,
  key sounds and ringing tones

Text input is [TT9](https://github.com/sspanak/tt9) (T9 with predictive text).

## Install

You need a computer with `adb` and `fastboot` ([Android platform tools](https://developer.android.com/tools/releases/platform-tools)), `curl`, `unzip` and `shasum`, and a USB cable.

```sh
git clone https://github.com/yemrearslan/candybar-launcher
cd candybar-launcher
install/install.sh          # factory phone: roots it, then installs everything
install/install.sh adb      # or: phone already rooted with SuperSU and USB debugging on
```

The script walks you through it: it puts the phone in fastboot mode, roots it with a recovery image that is only booted, not
flashed, and installs the launcher and TT9. Then it disables the stock apps the launcher replaces and reboots the phone a few
times. The stock launcher is backed up to `/sdcard/stock-backup`.

> This changes the phone's system partition. It works on the ZMI Z1 only. Use it at your own risk.

## How to use it

- [User guide (English)](docs/USER_GUIDE.md)
- [Kullanım kılavuzu (Türkçe)](docs/KULLANIM_KILAVUZU.md)

The launcher is in English, Turkish and Arabic (mirrored, right to left).

## Building

You only need Docker:

```sh
./build.sh      # -> dist/CandybarLauncher.apk, dist/CandybarStub.apk
```

`install/install.sh` uses your own build from `dist/` when it is there. To update a phone that is already installed, run
`./deploy.sh`.

### Fonts

The interface uses "Candybar Sans", built from Fira Sans and Vazirmatn (both SIL Open Font License) by
`scripts/build-fonts.py`. The result is committed in `app/src/main/assets-bundled/fonts`, so a build doesn't need the script.

### Icons and themes

The original Nokia and Sony Ericsson icons and themes are third-party art, so they are **not in this repository**. The
release APK has them. Anyone who installs with `install/install.sh` gets them.

If you build without them, the build still works:

- The menus show the apps' own Android icons.
- On Sony Ericsson only our own themes, W810i and K750, are available.
- The main menu shows the category names instead of icons.

To build with them, unpack the two icon packs into `samples/` (next to `build.sh`, ignored by git). Keep the folder names
exactly as below:

```
samples/
├── nokia_ovi_2009_icons/                                   Nokia Ovi 2009 icon set
│   ├── Camera.svg, Contacts.svg, Messaging.svg, …          the SVG files directly in this folder
│   └── …
└── sony_ericsson_2004_2009_iconpack_by_jankeza121_dkws9kx/  Sony Ericsson 2004–2009 icon pack by jankeza121 (DeviantArt)
    ├── Sony Ericsson 2004/   (K500 resources, themes/582_Floroflow, themes/852_Floom, …)
    ├── Sony Ericsson 2005/   (K750 resources, W900 resources, …)
    ├── Sony Ericsson 2006/   (W890 resources, themes/Walkman, themes/Spinnin, …)
    ├── Sony Ericsson 2008/
    └── Sony Ericsson 2009/
```

Then run `./build.sh` again. The exact files it uses are listed in `scripts/`:

- `s60-icons.map`: Nokia SVG name for each app
- `se-icons.map`: Sony Ericsson file-name prefix for each menu category and app
- `se-themes.map`: theme folders

If a Sony Ericsson file is missing, the build stops and names it. The pack folder must be there for this check to run.

## License

[GPL-3.0](LICENSE). The files in [`install/root/`](install/root/README.md) are third-party.
