# GDRetro Launcher

A retro Android home screen with pixel icons, custom layouts and shortcuts you can draw. Keep your favourite apps on one page, or turn off the drawer and organise everything into folders on the right.

**[Download GDRetro 3.1.4 for Android](https://raw.githubusercontent.com/debarun-67/Retro-launcher/main/docs/Retro-Launcher-3.1.4.apk)** · 32.6 MiB · Android 14 or newer · ARM64 and x86-64

<p>
  <img src="docs/home.png" width="23%" alt="Home screen">
  <img src="docs/palette.png" width="23%" alt="Colour palette">
  <img src="docs/drawing.png" width="23%" alt="Drawing shortcuts">
  <img src="docs/settings.png" width="23%" alt="Launcher settings">
</p>

## Get started

1. Open the download link on your phone and tap the APK when it finishes downloading.
2. If Android asks, allow your browser or file manager to install apps from this source. You can turn that permission off again after installation.
3. Open GDRetro and tap the gear. In **Quick setup**, choose your Home apps and set GDRetro as your default launcher.

To switch back, open Android Settings, search for **Home app** and select your previous launcher.

## Make it yours

| Feature | Try this |
| --- | --- |
| Themes and layouts | Preview a theme and choose **Keep mine** for your layout, wallpaper or both. Use **Colour lab** to save your own palette. |
| Pages and folders | Set up two to five Home pages with up to 32 apps each. Swipe up for the drawer or switch it off to use the folder library. |
| Widgets | Add weather, music, battery, calendars, clocks, notes or a focus timer. Enable **Home edit** to drag a widget. Outside edit mode, hold it to remove it. |
| Drawing shortcuts | Assign a letter or shape to an app or action. Save up to eight examples and try them in **Test & practice drawing**. |
| Hand gestures | Enable **Show HAND on Home**, tap **HAND** and hold an open palm until **READY** appears. Try a V sign for search, or assign your own actions. |
| QR shortcuts | Choose a payment app under **Hand gestures → QR shortcut**. With HAND running, face the front camera towards a UPI code. Check the recipient and amount in your payment app before confirming. |
| Pager | With Do Not Disturb enabled, use a simpler screen for the clock, battery and notifications. Hold **Leave** to return Home. |

The [feature guide](FEATURES.md) covers the full design catalogue, widget controls, gesture sequences, permissions and backup limits.

## Permissions and privacy

Hand gestures and QR scanning start off disabled. They use the front camera during a HAND session and process frames on the device. Drawing shortcuts work without camera access.

Weather needs a network connection. Depending on the features you enable, Android may also ask for location, notification access for media and Pager, usage access for Insights, Bluetooth access for accessory batteries or broad file access for local file search.

## Updates and backups

Download the newer APK and choose **Update**. Android requires a matching signing certificate for an in-place update. This build uses the original Android debug certificate. A build from a different machine or GitHub Actions may have a different signature.

If Android refuses the update, save your setup under **Backup & restore** before uninstalling anything. Uninstalling clears local data. Keep the exported file private because it is unencrypted. Restore it after reinstalling and grant any required permissions again.

## Build from source

Install a full JDK 17 with `jlink` and Android SDK Platform 36.1. Set `ANDROID_HOME` to your SDK directory, then run the Gradle wrapper from the project root.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Local builds use your own signing key.

## APK details

- Package `com.retro.launcher`
- Version `3.1.4` (build 25)
- File SHA-256 `e7948ebd277cb278825e35b1b33686b5743b5d6fd124a02556c9d571fd7f4467`
