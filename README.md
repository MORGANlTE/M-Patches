<div align="center">

# 🩹 M-Patches

**Community patches for [Morphe](https://github.com/MorpheApp/morphe-manager) — currently targeting VTM GO.**

[![Release](https://img.shields.io/github/v/release/MORGANlTE/M-Patches)](../../releases/latest)
[![License](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)

</div>

&nbsp;

## ❓ About

M-Patches is a standalone third-party patch bundle for the
[Morphe](https://morphe.software) patcher. It is based on
[Morphe Patches](https://github.com/MorpheApp/morphe-patches) (GPLv3).

Currently patched app:

- **VTM GO** (`be.vmma.vtm.zenderapp`) — the Belgian streaming app by DPG Media

&nbsp;

## ⬇️ How to use

1. Get a VTM GO **`.apkm` bundle** (e.g. from APKMirror — take the one containing all splits).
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
> **[v1.0.0](https://github.com/MORGANlTE/M-Patches/releases/tag/v1.0.0)**&nbsp;&nbsp;•&nbsp;&nbsp;4 patches total
<details open>
<summary>📦 VTM GO&nbsp;&nbsp;•&nbsp;&nbsp;4 patches</summary>
<br>

| 💊&nbsp;Patch | 📜&nbsp;Description | ⚙️&nbsp;Options |
|----------|----------------|-----------|
| Remove ads | Disables the FreeWheel and MediaTailor ad providers so no pre-rolls, mid-rolls or pause ads are requested or rendered. |  |
| Remove tracking | Disables the DPG Snowplow tracking SDK, Mux video analytics and Gemius audience measurement. Playback heartbeat requests to the video backend are kept, because playback would otherwise break. |  |
| Standalone base install | Removes the requiredSplitTypes manifest attribute so a merged split-APK can be installed standalone. |  |
| Unlock downloads | Removes the client-side download gate so the download button is always available. Note: the VTM GO backend still enforces per-account download entitlement; accounts without download rights will get a server-side error. |  |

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
