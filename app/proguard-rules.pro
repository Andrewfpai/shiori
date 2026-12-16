# NanoHTTPD uses reflection-free code; keep it intact to be safe.
-keep class fi.iki.elonen.** { *; }
-dontwarn fi.iki.elonen.**

# pdfium is called from native code by name.
-keep class io.legere.pdfiumandroid.** { *; }

# jsoup refers to optional classes that aren't on Android.
-dontwarn org.jspecify.**
-dontwarn javax.annotation.**
