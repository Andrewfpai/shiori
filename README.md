# Shiori

A calm Android library for your reports, research and notes. Files live in one real folder on the phone (`Documents/Shiori`), so the app never feels like a file manager.

Shiori (栞) means bookmark: the ribbon left between the pages.

## Install on your phone

You don't need a computer.

1. On your phone, open this repository's **Releases** page and find **Shiori, latest build**.
2. Tap **Shiori.apk** to download it, then open the download.
3. If Android asks, allow your browser to install apps ("Install unknown apps").
4. Open Shiori and tap **Allow access**, then turn on "Allow access to manage all files". Shiori needs this to keep your library as real folders in `Documents/Shiori`.

A new build is made every time code is pushed to `main`. Installing a newer build over the old one keeps your files, progress and highlights.

## What's in version 0.1

- **Library**: bookshelves for each folder, Continue reading, and a Recent section (Reading and Last opened). Pinned files get their own shelf.
- **Folders**: real folders you can create, nest, rename, color and delete.
- **Reader**: full screen and warm, with Warm, Paper and Night page colors and small controls that hide when you tap.
  - PDFs: swipe to turn pages, pinch or double-tap to zoom, bookmarks, go to page.
  - Text and Markdown: adjustable text size; press and hold a paragraph to highlight it.
  - Pictures: zoom and pan.
  - Other files (Word, Excel...): open in another app.
- **Highlights**: every highlight with its quote, file and page, filtered by folder; add notes; share them all as text.
- **Mark as finished**, from the reader or by pressing and holding a file.
- **Add from laptop**: the phone shows an address and a PIN; open it in a laptop browser on the same Wi-Fi and drag files in. The same page has **Download everything** for a .zip backup.
- **Recently deleted**: deleted files and folders are kept for 30 days.
- **Dark mode**: follows the phone, or choose Light or Dark in Settings.

Phone only: no account and no cloud.

## How the library is stored

```
Documents/Shiori/
  Research/
    Interviews/
    thesis-proposal.pdf
  Reports/
  .library/
    library.json   progress, pins, bookmarks, highlights, folder colors
    trash/         recently deleted files
```

You can add or remove files with a USB cable or any file app; Shiori picks up the changes when you come back to it.

## Building it yourself

Kotlin and Jetpack Compose, minimum Android 8.0 (API 26). With Android Studio, open the folder and run. From a terminal with the Android SDK installed:

```
./gradlew assembleDebug
```

The APK appears in `app/build/outputs/apk/debug/`.

`app/shiori-debug.jks` is a shared key for test builds, so each new build installs over the last one. It is not a secret, and it must not be used for a Play Store release.

## Fonts

Literata and Zen Kaku Gothic New, both under the SIL Open Font License (see `licenses/`). Zen Kaku Gothic New is cut down to Latin characters to keep the app small.
