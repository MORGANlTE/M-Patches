<div align="center">

# 🩹 M-Patches

**Community patches for [Morphe](https://github.com/MorpheApp/morphe-manager) - currently focused on VTM GO.**

[![Release](https://img.shields.io/github/v/release/MORGANlTE/M-Patches)](../../releases/latest)
[![License](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)

</div>

&nbsp;

## ❓ About

M-Patches is a standalone third-party patch bundle for the
[Morphe](https://morphe.software) patcher. It is based on
[Morphe Patches](https://github.com/MorpheApp/morphe-patches) (GPLv3).

Currently patched app:

- **VTM GO** (`be.vmma.vtm.zenderapp`) - the Belgian streaming app

&nbsp;

## ⬇️ How to use

1. Get a VTM GO **`.apkm` bundle** (e.g. from APKMirror).
2. **Merge the splits into a single APK** with [APKEditor](https://github.com/REAndroid/APKEditor/releases):
   `java -jar APKEditor.jar m -i <folder-with-apks> -o merged.apk`
   (or use [SAI](https://github.com/Aefyr/SAI) on-device to merge).
3. In **Morphe**, add this repository as a **GitHub patch source** (`MORGANlTE/M-Patches`)
   or import the `.mpp` bundle from the [latest release](../../releases/latest) directly.
4. Select **VTM GO**, choose your patches, patch `merged.apk`, and **sign with your own key**.
5. Install the signed APK.

> **Note:** do not patch a base-only APK. The base APK's resource table is incomplete
> without the density/ABI config splits and will crash at startup.

&nbsp;

## 🩹 Patches list

<!-- PATCHES_START -->
> **[v1.1.1](https://github.com/MORGANlTE/M-Patches/releases/tag/v1.1.1)**&nbsp;&nbsp;•&nbsp;&nbsp;`main`&nbsp;&nbsp;•&nbsp;&nbsp;9 patches total
<details open>
<summary>📦 VTM GO&nbsp;&nbsp;•&nbsp;&nbsp;9 patches</summary>
<br>

**🎯 Supported versions:**

| 🧪&nbsp;28.261118 |
| :---: |

| 💊&nbsp;Patch | 📜&nbsp;Description | ⚙️&nbsp;Options |
|----------|----------------|-----------|
| [Auto-accept consent](#auto-accept-consent) | Skips the DPG PrivacyGate consent modal that blocks the app on first start (and re-opens whenever no valid consent is cached). Consent reads return 'no consent', which is equivalent to having dismissed everything. The Privacy settings screen still opens the consent modal normally, so consent can be changed there at any time. |  |
| [Background play](#background-play) | Lets playback continue when the app is backgrounded or the screen is turned off. Five independent pause/teardown mechanisms are neutralized: the player screen's 'pause when hidden' lifecycle effect, the onStop handlers of both player fragments, the popcorn player's pause-on-activity-pause, and the destroy-after-maxPlayerInBackgroundTimeMs self-destruct (which also closes the player screen). Combine with the Picture-in-picture patch to keep watching the video in a floating window. |  |
| [Bypass forced-update gate](#bypass-forced-update-gate) | The startup sequence asks the backend for the minimum required app version and shows a blocking 'update the app' screen when the backend version is not older than the installed one. This patch makes that check always answer 'no update needed', so the app starts normally even when DPG blocks older builds. Server-side feature breaks may still occur. |  |
| [Picture-in-picture](#picture-in-picture) | Adds real PiP: minimizing while a video plays on the player screen keeps it playing in a floating window. The app ships no PiP support at all, so this patch adds it: enables android:supportsPictureInPicture on the main activity, adds an onUserLeaveHint override that enters PiP when the player screen is visible AND playback is running (two static flags maintained from BasePlayer.play/pause and the player fragment's onResume/onPause, so preview players on other screens never trigger it), and leaves the background-play patches untouched so playback also continues when the PiP window is closed. Aspect ratio is fixed at 16:9. |  |
| [Remove Firebase/GTM tracking](#remove-firebase-gtm-tracking) | Extends 'Remove tracking' to Google's side: disables Google Analytics collection through the official firebase_analytics_collection_deactivated and google_analytics_adid_collection_enabled manifest switches, no-ops the app's Firebase Analytics event logger and the GTM tag that feeds events into the DPG tracking SDK. Firebase core (push messaging, remote config, crashlytics infrastructure) is deliberately left untouched, because startup and push depend on it. |  |
| [Remove ads](#remove-ads) | Disables the FreeWheel and MediaTailor ad providers so no pre-rolls, mid-rolls or pause ads are requested or rendered. |  |
| [Remove pop-ups](#remove-pop-ups) | Removes the push-notification onboarding screen shown at start-up ('Mis niks van je favoriete programma's' with the 'Dit doe ik later' option) and backend-configured marketing overlay pop-ups. Login persuasion dialogs are left alone, because they are part of the sign-in flow. |  |
| [Remove tracking](#remove-tracking) | Disables the DPG Snowplow tracking SDK, Mux video analytics and Gemius audience measurement. Playback heartbeat requests to the video backend are kept, because playback would otherwise break. |  |
| [Standalone base install](#standalone-base-install) | Removes the requiredSplitTypes/splitTypes manifest attributes so the patched base APK installs on its own, without ABI and density splits. The base APK contains no native libraries, so this is safe. |  |

</details>

<!-- PATCHES_END -->

&nbsp;

## 🛠️ Building

```bash
./gradlew :patches:generatePatchesList
# bundle: patches/build/libs/patches-<version>.mpp
```

&nbsp;

## 📄 License

M-Patches is licensed under [GPLv3](LICENSE), inherited from Morphe Patches / ReVanced.
Patches modify app behaviour locally; no app binaries are distributed in this repository.
