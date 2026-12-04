# OPSPLIT_M

Android anti-split, bundle cleaner, and Google Pairip scanner (`com.op.splitmerger`), built with an HTML/CSS/JS WebView interface and a native Java `AndroidBridge` for **AIDE+ Pro**.

## Features
- **Installed Apps & Split Bundles:** Scan installed packages natively or inspect `.apks`, `.apkm`, `.xapk`, and `.apk` files.
- **Google Pairip Detection:** Checks archives and APKs for Pairip signatures and native libraries (`libpairipcore.so`).
- **Bundle & Attribute Cleanup:** Strip split attributes, remove unwanted bundle files and old `META-INF` signatures, and choose output extensions (`.apk`, `.apks`, `.apkm`, `.xapk`) and suffixes.
- **Themeable UI:** Light, dark, AMOLED, and system theme support with live logs.

## Project Structure
- `AndroidManifest.xml` — Package `com.op.splitmerger` and required permissions.
- `res/values/strings.xml` — App name (`OPSPLIT_M`).
- `src/com/op/splitmerger/MainActivity.java` — WebView + `AndroidBridge` for installed apps, Pairip checks, and file/bundle extraction.
- `assets/index.html` — Frontend UI, split selector, settings modal, and archive builder.

## Setup in AIDE+ Pro
1. Clone this repository into `/storage/emulated/0/AppProjects` using **Clone Git repository...**
2. Add your launcher icon (`ic_launcher`) in `res/mipmap-*` or `res/drawable*`.
3. Build and run the project in AIDE+ Pro.

> **Note:** Merged `.apk` files should be signed before installation.
