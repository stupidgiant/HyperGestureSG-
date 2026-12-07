# HyperGesture SG (stupidgiant fork)

A personal fork of [h3nc4/HyperGesture](https://github.com/h3nc4/HyperGesture) with a few extra gestures. It installs as `com.stupidgiant.hypergesture`, named **HyperGesture SG**, so it sits next to the upstream app; turn only one of them on under Accessibility.

| Gesture | Does |
| --- | --- |
| Swipe up along the left or right edge (48 dp) | Screenshot |
| Swipe up from the right half of the pill, hold until the buzz, let go | Toggle split screen |
| Swipe up from the right half, hold until the buzz, keep pushing up | Recent apps |
| Swipe up from the left half of the pill and hold | Recent apps, at once like upstream |
| Swipe down along the left or right edge (48 dp) | Pop the app out into a floating window (experimental, needs usage access) |

Swipes along a side edge draw a trail that widens with an arrow once armed and shoots off when it fires. Everything else works as upstream. The APK is built by `.github/workflows/fork-apk.yaml` and published as the `sg-latest` release. It is signed with `fork-debug.keystore` (password `android`), a throwaway key committed on purpose so every build installs over the last one.

---

# HyperGesture

> Edge gestures for Xiaomi HyperOS, so you can keep the launcher you actually like.

HyperOS ties its gesture navigation to the stock launcher. Switch to Nova, Niagara or Lawnchair and the phone drops you back to three buttons. HyperGesture brings the gestures back with one app, without root, ADB, Shizuku or a computer. It works on any phone with Android 11 or newer.

If you do have ADB or Shizuku, one optional permission lets HyperGesture also keep the navigation bar hidden after HyperOS brings it back. Grant it with `pm grant com.h3nc4.hypergesture android.permission.WRITE_SECURE_SETTINGS` from `adb shell` or from a Shizuku shell such as `rish`.

**[Download the latest release](https://github.com/h3nc4/HyperGesture/releases/latest)** · [hypergesture.h3nc4.com](https://hypergesture.h3nc4.com), the install guide in English and Português

⚠️ If Play Protect blocks the install, the site's [install steps](https://hypergesture.h3nc4.com/#install) explain it. If the gestures stop, a notification leads back to the Accessibility switch, and the app's Troubleshooting screen has the fixes.

## Gestures

| Gesture | Does |
| --- | --- |
| Swipe in from the left or right edge | Back |
| Swipe up from the bottom edge | Home |
| Swipe up from the bottom and hold | Recent apps |
| Swipe right or left along the bottom edge | Previous or next app, once app switching is on |
| Touch and hold the middle of the bottom edge | Circle to Search, once it is on |

In landscape the first bottom swipe only shows a pill, and a second one within 2 seconds goes Home, as HyperOS does in games. Every distance and delay is adjustable in the app's Gesture settings.

## Install

1. Install `hypergesture.apk` from [the latest release](https://github.com/h3nc4/HyperGesture/releases/latest).
2. Allow restricted settings under Settings › Apps › HyperGesture › ⋮ › **Allow restricted settings**.
3. Turn it on under Settings › Accessibility › **HyperGesture**, then open the app. Its setup checklist covers the rest.

## Privacy

Gestures need an accessibility service. This one watches thin strips along the screen edges and turns a swipe into Back, Home, Recents or an app switch. Its configuration withholds window content and accessibility events, so it never reads the screen or what you type. The app goes online only for an update check that stays off until you turn it on, and then asks GitHub for the latest release. It has no ads, analytics or account.

## What it can't do

It can't switch on HyperOS's own gesture navigation, since only the system is allowed to do that. It can open the navigation settings so you can hide the three-button bar. HyperOS brings the bar back after a reboot or a launcher change, and the optional **Keep the bar hidden** switch hides it again once the permission above is granted. [docs/hyperos-navigation.md](docs/hyperos-navigation.md) has the details, and [docs/development.md](docs/development.md) covers working on the code.

## Language support

HyperGesture follows your system language, or the per-app language setting, in English and Brazilian Portuguese.

It also has Arabic, Bengali, Chinese (Simplified), Czech, Dutch, French, German, Hindi, Indonesian, Italian, Japanese, Polish, Romanian, Russian, Spanish, Thai, Turkish, Ukrainian, Urdu and Vietnamese, translated with DeepL. Native speakers are welcome to review them and contribute fixes to `app/src/main/res/values-<language>/strings.xml`.

## Contributors

- Henrique Almeida ([@h3nc4](https://github.com/h3nc4)), author and maintainer
- Victor Eduardo ([@victoresidoro](https://github.com/victoresidoro)), Circle to Search, the Control Center tile, edge to edge and wrapping labels

Circle to Search starts the way [MiCTS](https://github.com/parallelcc/MiCTS) and [CTSLauncher](https://github.com/chenxiaolong/CTSLauncher) do. Everyone who has sent code is on [the contributors page](https://github.com/h3nc4/HyperGesture/graphs/contributors).

## License

GPL-3.0-or-later, see [LICENSE](LICENSE). Copyright (C) 2026 Henrique Almeida and the contributors above.
