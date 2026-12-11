# Day Folder

An Android app for temporary "today" folders.

- Make a folder for the day (it lives in `Download/Day Folder/`, so every file picker and file manager can see it).
- New downloads from Chrome or any app are moved into the open folder automatically.
- When a website asks you to choose a file, pick **Day Folder** from the list, or find it in the system picker's sidebar and under Recent.
- Every evening (time is up to you) it asks, folder by folder, whether to delete or keep. Nothing is deleted unless you say so, and there's no question if you have no folders.
- Deleted folders stay in **Recently deleted** for 7 days. Starred files are never deleted: they move to `Download/Day Folder Starred/`.
- Share any file to Day Folder to drop it into a folder.

## Build

GitHub Actions builds a debug APK on every push to `main` (see the **Actions** tab, artifact `dayfolder-debug-apk`).
Locally: `./gradlew assembleDebug`.

Kotlin + Jetpack Compose, minSdk 24, targetSdk 36. No secrets in this repo.
