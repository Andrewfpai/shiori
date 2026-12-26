# Shiori

A calm Android library for your reports, research and notes. Files live in one real folder on the phone (`Documents/Shiori`), so the app never feels like a file manager.

Shiori (栞) means bookmark: the ribbon left between the pages.

## Install on your phone

You don't need a computer.

- **With Ottostore** (recommended): install Ottostore, your own app store, and tap **Install** next to Shiori. Ottostore keeps it updated.
- **By hand**: on your phone, open this repository's **Releases** page, tap the newest `Shiori-<version>.apk` to download it, then open the download. If Android asks, allow your browser to install apps ("Install unknown apps").

Then open Shiori and tap **Allow access**, and turn on "Allow access to manage all files". Shiori needs this to keep your library as real folders in `Documents/Shiori`.

Every push to `main` publishes a new numbered release (`v0.3.<commit count>`) with the APK and an `app.json` that Ottostore reads. Each one installs over the last and keeps your files, progress and highlights.

## What's in version 0.2

- **Library**: Recent (files you opened and haven't finished), Pinned, then your folders. Switch folders between **Shelves** (one row of books each, with "See more") and **Grid** (folder cards).
- **Pinning**: pin a file (press and hold it) or a folder (press and hold its name, or use its ⋯ menu). Pinned things wear Shiori's red ribbon and come first.
- **Default layout**: Settings → Reading layout picks Book or Scroll for every file you haven't set yourself under Aa.
- **Cover colors**: new files get a plain white cover with a small file-type chip. To color one, press and hold it and choose Color. The color stays when you move or rename it.
- **Drag and drop**: press and hold a file, then drag it onto a folder to move it there.
- **Select many**: press and hold a file and choose Select, then tap more files. The bar at the bottom moves or deletes them all at once.
- **Folders**: real folders you can create, nest, rename, color and delete.
- **Reader**: full screen and warm, with Warm, Paper and Night page colors and small controls that hide when you tap. Each file has its own layout, chosen in **Aa**:
  - **Book**: turn pages sideways, like a printed book (the default for every new file).
  - **Scroll**: read top to bottom in one long column, with every PDF page at its own size.
- **PDFs**: pinch or double-tap to zoom, bookmarks, contents, go to page. Press and hold a word, then drag, to highlight it; drag the round grips to adjust. Scanned pages have no words to select, so use **Save a quote** for those.
- **EPUB books**: text that flows to fit the screen, with chapters, pictures, contents and adjustable text size. In Book layout, swipe or tap the edges of the page to turn it. Books locked with DRM can't be opened.
- **Text and Markdown**: the same reflowing reader as EPUB.
- **Highlights**: select exact words in PDFs, EPUBs and text files, in four colors. Tap a highlight to change its color, add a note or remove it. The Highlights tab lists them all with file and page, filtered by folder, and shares them as text.
- **Open with**: Shiori appears when you open a PDF, EPUB or text file from a file manager. Files from elsewhere are copied into the library first.
- **Pictures**: zoom and pan. **Other files** (Word, Excel...): open in another app.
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

Kotlin and Jetpack Compose, minimum Android 8.0 (API 26). PDFs are drawn with [PdfiumAndroid](https://github.com/johngray1965/PdfiumAndroidKt) (pdfium, Apache 2.0) and EPUB chapters are read with [jsoup](https://jsoup.org) (MIT). With Android Studio, open the folder and run. From a terminal with the Android SDK installed:

```
./gradlew assembleRelease
```

The APK appears in `app/build/outputs/apk/release/`. This is the small phone build (about 11 MB): code is shrunk, and the PDF engine is included only for phone (ARM) processors. To try it on an Android emulator on a PC, add `-PwithEmulator`, or use `./gradlew assembleDebug`, which includes everything.

`app/shiori-debug.jks` is a shared key for test builds, so each new build installs over the last one. It is not a secret, and it must not be used for a Play Store release.

## Fonts

Literata and Zen Kaku Gothic New, both under the SIL Open Font License (see `licenses/`). Zen Kaku Gothic New is cut down to Latin characters to keep the app small.
