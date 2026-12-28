# <img src="assets/logo.svg" alt="" width="40" align="top"> Grafema

**English** · [Русский](README.ru.md)

<img src="assets/en/hero.png" alt="Grafema: every app under your thumb. A thumb on the letter P shows Podcasts and Погода side by side">

An Android home screen with one alphabet for all your apps. Slide a thumb along the letters and open any app with one hand, whatever language it is named in.

**[Download the APK](https://github.com/monosans/grafema/releases/latest)** · Android 10 or later · free and open source, no ads

## One alphabet for every language

<img src="assets/en/alphabets.png" alt="The same apps under the letters of the English and the Russian alphabet">

Most phones have apps named in more than one language, and an A–Z list splits them in two. In Grafema you choose the alphabet, and every app goes under the letter its name sounds like. With the English alphabet both "Podcasts" and "Погода" (Russian for weather) are under P. With the Russian one both are under П.

## Features

- **Any alphabet.** Latin, Cyrillic, Greek, Arabic, Hebrew, Thai, Korean, Japanese, Chinese and others.
- **Made for one hand.** The letters are where your thumb is, and the apps come to it. Folders open right under the finger, and a swipe down anywhere on the home screen opens the notifications.
- **Letters your way.** An app is listed under each of its words: "City Maps" is under C and M. You can rename it or choose the letters yourself.
- **Search by any name.** "camera" finds "Камера", and "pogoda" finds "Погода".
- **A home screen of your own.** Apps in a list or a grid, folders, widgets and a clock.
- **Your phone's look.** Your wallpaper and its colors, a light, dark or pure black theme, icon packs.
- **Private.** No access to the internet, no ads and no analytics.
- **Any screen.** Phones, tablets and foldables. The interface comes in 26 languages.

<img src="assets/en/screens.png" alt="A folder, the app list, the letters of an app and the search">

<details>
<summary>Everything else</summary>

- **Two alphabets at once.** The letters stand on the right, on the left or on both sides, each side with its own alphabet. You can change their height and position too.
- **Many apps under one letter.** They show as a grid. You can also have a list or a grid under every letter, choose how many apps are in a row and keep them next to your thumb.
- **Numbers.** "2 Players" is under # and under P.
- **Folders.** Each one goes on the home screen, in the app list or both. The list can leave out the apps that are in a folder.
- **Hidden apps.** They stay on the phone and open from the settings.
- **Shortcuts.** Web pages, chats and anything else your apps add to the home screen get their own letters. Each one goes on the home screen, in the list or both.
- **Moving things.** Hold an app or a widget and drag it, also from the list to the home screen. Plain buttons do the same.
- **Widgets.** Side by side or one below the other, with or without apps. Hold one to pull it to the size you like.
- **A page for widgets.** Swipe the home screen left or right to see it. It appears once you put a widget there and holds as many as you like.
- **Clock.** In the size and weight you like, on the left, in the middle or on the right.
- **Icons.** In the shape and size you like and, if you want, in the colors of the theme. Any single app can have another one, from an icon pack or a picture of yours. What one icon pack lacks comes from the next.
- **Your phone's habits.** Gestures, navigation buttons, font size, the 12 or 24 hour clock and TalkBack work as set in the system. The one exception is [gestures on Xiaomi](#gestures-on-xiaomi-redmi-and-poco).
- **Wide screens.** The list gets several columns, and on a tablet the clock and widgets can stand beside the apps. Tablets rotate, phones do if you allow it.
- **Private space.** The one Android has had since 15. Optional.
- **Notification dots.** Optional as well.
- **A settings file.** Save your names, letters and favorites and load them on another phone.
- **Permissions.** Only a few. One opens the notifications with a swipe, one uninstalls an app after the system asks you, the others do nothing until you turn them on. What each one is for is in the [privacy policy](PRIVACY.md).

</details>

## Installation

Grafema needs Android 10 or later.

1. Download the APK from the [latest release](https://github.com/monosans/grafema/releases/latest) and open it on the phone.
2. Open Grafema and look around. Your home screen stays as it is.
3. Like it? Tap "Set as home screen".

**Updates.** Grafema has no access to the internet, so it can't look for them itself. Add `https://github.com/monosans/grafema` to [Obtainium](https://obtainium.imranr.dev), or tap "Check for updates" under "About" in the settings now and then: the page opens in your browser.

<details>
<summary>Check that the APK is genuine (optional)</summary>

GitHub builds every APK from the code in this repository and signs a record of it. Check yours with the [GitHub CLI](https://cli.github.com), with the path to your file in place of `grafema.apk`:

```sh
gh attestation verify grafema.apk --repo monosans/grafema
```

SHA-256 of the signing certificate, for apksigner or AppVerifier:

```text
E4:59:D5:6B:66:F3:14:C7:3B:C1:21:4D:BD:E1:B7:6A:91:F9:1B:72:08:ED:3F:54:4F:33:A4:18:B4:E1:97:61
```

</details>

## Gestures on Xiaomi, Redmi and POCO

These phones turn the gestures of the system off with any home screen but their own. Grafema has its own instead: back, home and recent apps. They need Android 11 or later.

To turn them on, open "How to get gestures back" in the settings of Grafema. The page leads step by step and names every menu item as your phone does.

What to know beforehand:

- **What the gestures see.** They work as an accessibility service, as the system leaves no other way. The service feels touches at the edges, but sees neither the screen nor what you type. Which app opens it learns only if you turn on switching between apps or choose some to open without the gestures, and while the phone is locked, so that you can leave the camera. The [privacy policy](PRIVACY.md) says more.
- **Navigation buttons.** The gestures work with them too. You can hide the buttons, but on Android 17 that takes [Shizuku or adb](#shizuku-and-adb).
- **Banking apps.** Some don't work while the gestures are on. With [Shizuku or adb](#shizuku-and-adb) set up, Grafema turns the gestures off by itself in the apps you choose. Without them you have to do it by hand.
- **Animation.** The app doesn't move along with the finger, as only the system can do that.
- **Advanced Protection.** If it is on, Android 17 turns the gestures off.

### Shizuku and adb

These are two ways to let Grafema change the settings behind the buttons and the gestures. They are for advanced users, and either one is enough:

- **Shizuku.** A free app, no computer needed.
- **adb.** One command from a computer.

The page in the app leads step by step. You do it only once and can then turn debugging off and uninstall Shizuku.

<details>
<summary>The command for the computer</summary>

Run it in the `platform-tools` folder from the [SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) archive:

```bash
./adb shell pm grant io.github.monosans.grafema android.permission.WRITE_SECURE_SETTINGS
```

- **The command isn't found.** In the Command Prompt of Windows, or if adb was already installed, leave out `./`.
- **Windows doesn't see the phone.** Install the [driver](https://developer.android.com/studio/run/oem-usb).

</details>

## Questions

<details>
<summary>I want my old home screen back</summary>

In the settings of Grafema, at the bottom, tap "Go back to another home screen" and choose it. There is no need to uninstall anything: Grafema keeps what you set up, in case you return.

</details>

<details>
<summary>An app is under the wrong letter</summary>

Hold the app, tap "Icon, name and letters" and pick the right ones. If the name is a common one, [report it](https://github.com/monosans/grafema/issues/new/choose) or [write to me](mailto:hsyqixco@protonmail.com), so that it gets the right letter for everyone.

</details>

<details>
<summary>A translation is wrong or missing</summary>

If something reads oddly in your language, [say so](https://github.com/monosans/grafema/issues/new/choose) or fix it in `app/src/main/res/values-<language>/strings.xml`.

To add a language, copy [`strings.xml`](app/src/main/res/values/strings.xml) to `values-<language>`, translate it, add the language to `localeFilters` in [`build.gradle.kts`](app/build.gradle.kts) and open a pull request. The alphabets already work in every language Android knows.

</details>

<details>
<summary>Apps from the private space are missing</summary>

Turn on "Private space" in the settings of Grafema, under "App list".

No such switch? Check that:

- Grafema is your home screen;
- the phone has Android 15 or later, and you have set up a private space;
- the space isn't hidden. If it is, unlock it in the settings of the system first.

</details>

## Development

Grafema is written in Kotlin with Jetpack Compose. To build it, you need JDK 21 and the Android SDK:

```bash
./gradlew :app:installGithubDebug
```

`./gradlew :demo:installDebug` installs a set of made-up apps to try it on, the ones in the screenshots.

Contributions come under the same license, and by opening a pull request you also let me release them under other terms.

## License

Grafema is free software under the [GNU General Public License](LICENSE), version 3 or, at your option, any later version. The icons in the interface and in the demo apps are [Material Symbols](https://github.com/google/material-design-icons), licensed under Apache 2.0.

The letters along the edge are inspired by [Niagara Launcher](https://niagaralauncher.com). Grafema is an independent project with its own code, not affiliated with Niagara Launcher or its authors.
