# GTAG INFO PULLER (Android)

A small Android app that scans an APK selected through Android's document picker and looks for public Photon / PlayFab configuration identifiers in readable text-like archive entries.

## Build with GitHub Actions

1. Create a new GitHub repository.
2. Upload the contents of this folder to the repository (the `.github` folder must be included).
3. Open the repository's **Actions** tab.
4. Select **Build Android APK** and press **Run workflow**, or push a commit to `main`.
5. When the run finishes, open it and download the `GTAG-INFO-PULLER-APK` artifact.
6. Extract the downloaded ZIP. The APK is `app-debug.apk`.

## Install

Transfer the APK to your Android device and install it. Android may ask you to allow installation from the app you used to open the APK.

## Scope and limitations

- Scans readable JSON, XML, TXT, properties, config, and bytes entries in the selected APK.
- Reports candidate Photon App IDs, Photon regions, PlayFab Title IDs, and PlayFab endpoints.
- Does not decompile native libraries, unpack encrypted content, bypass protections, or extract passwords, session tickets, private keys, or authentication tokens.
- A missing match does not prove the game does not use those services.
- Use only with games/APKs you own or have permission to inspect.

This first version creates a debug-signed APK for testing. It is not a Play Store release build.
