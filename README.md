# FileManager

> A clean, lightweight Android file manager with trash support, rich previews, recent files, and bilingual UI.

[![Release](https://img.shields.io/github/v/release/fraugz/FileManager)](https://github.com/fraugz/FileManager/releases/latest)
[![Android](https://img.shields.io/badge/Android-11%2B-green)](https://github.com/fraugz/FileManager/releases/latest)
[![License](https://img.shields.io/github/license/fraugz/FileManager)](LICENSE)
[![Language](https://img.shields.io/badge/language-Java-orange)](https://github.com/fraugz/FileManager/search?l=java)

---

| Language | Document |
|----------|----------|
| English  | [README.md](README.md) |
| Español  | [README.es.md](README.es.md) |

---

## Screenshots

<p align="center">
  <img src="screenshots/1_storage_dark.jpg" width="160"/>
  <img src="screenshots/2_recents_dark.jpg" width="160"/>
  <img src="screenshots/3_multiselect_light.jpg" width="160"/>
  <img src="screenshots/4_trash_light.jpg" width="160"/>
  <img src="screenshots/6_breadcrumb_light.jpg" width="160"/>
</p>
<p align="center">
  <img src="screenshots/5_settings_dark_es.jpg" width="160"/>
  <img src="screenshots/5_settings_light_en.jpg" width="160"/>
</p>

---

## Features

- 📁 Folder navigation with breadcrumb and home shortcut
- 🕐 Recent files sorted by access date, with day separators and pin support
- ☑️ Multi-selection with copy, move, share (folders are sent as ZIP), delete, and info actions
- 🗜️ ZIP files: see what they hold, open the files inside and extract them, also when opened from another app
- 🗑️ Trash with restore and permanent delete
- 🖼️ Rich previews: image thumbnails, video frames, audio covers, APK icons
- 🔍 Search with cancellation, by plain text or regular expression, with the last searches at hand
- 🔌 USB drives and SD cards: browse them from Storage or from the system's "Explore" notification
- 📤 Share target: receive files from other apps and save to any folder
- 🎨 Appearance settings: dark/light theme, UI scale (4 sizes), language
- 🌐 Full bilingual support: English and Spanish
- 📱 Minimum Android 11 (API 30)

---

## Download

**[⬇️ Download latest APK](https://github.com/fraugz/FileManager/releases/latest)**

> F-Droid submission planned.

---

## Documentation

| Document | Description |
|----------|-------------|
| [Quick Guide](QUICK_GUIDE.md) | Common tasks and tips for end users |
| [Quick Guide (ES)](QUICK_GUIDE.es.md) | Tareas comunes y consejos (Spanish) |
| [Development Guide](DEVELOPMENT.md) | Architecture, behavior, changelog, testing, common issues |
| [Development Guide (ES)](DEVELOPMENT.es.md) | Same content in Spanish |

---

## Build from source

### Android Studio (recommended)

1. Clone the repository.
2. Open the project in Android Studio.
3. Wait for Gradle sync to complete.
4. Run on a device or emulator (API 30+).

### Command line

> **Note:** The repository includes the Gradle wrapper, so no local Gradle installation is needed. On Windows use `.\gradlew.bat` instead of `./gradlew`.

```bash
./gradlew :app:assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`

**Requirements:** Android Studio, JDK compatible with AGP, Android SDK 34.

---

## Feedback & Community

Found a bug or have an idea? There are three ways to reach out:

- 🐛 **Bug or crash** → [Open an Issue](https://github.com/fraugz/FileManager/issues) with steps to reproduce
- 💡 **Ideas or questions** → [Join the Discussions](https://github.com/fraugz/FileManager/discussions)
- 📬 **Direct contact** → [satin-speed-friday@duck.com](mailto:satin-speed-friday@duck.com)

All feedback is welcome — the project is actively maintained.

---

## Roadmap

- Migrate to Storage Access Framework for better Android 11+ compatibility
- Dual view mode: list and grid with persistent sorting
- Richer in-app previews (PDF, video, text)
- Favorites and smart collections (Downloads, Images, Documents)
- Instrumented UI tests for critical flows
- Improved accessibility: content descriptions, contrast, keyboard navigation

---

## Versions & changelog
**Installation notice for v1.5.0:** this release uses a new signing key. Android will not install it over an earlier version; uninstall the old app first. Uninstalling erases the app's local settings and history, so copy any files you need elsewhere before proceeding.

- **v1.5.0** — Tile view: a button next to the magnifier and sort button in Storage switches between the list and tiles with large thumbnails; thumbnails respect the photo orientation (also fixing the list view). Search is faster: matches appear while it runs and are sorted at the end. The delete confirmation shows three stacked options with icons (Cancel, Move to trash, Delete permanently) and the trash icon is a rectangular bin. On the first screen, Back asks to press it again to leave the app. Rename, "Save as" and ZIP naming use separate fields for name and extension, and the extension-change warning says whether only the extension or also the name changed. New setting "Show hidden files" (off by default) shows dot files and folders, also in search. From the unreleased v1.4.1: all text buttons share one look following Material's emphasis levels (filled for the main action, outlined for secondary ones, plain accent text in dialogs without capitals, red outline for destructive actions) and icon buttons are 48 dp; the selection bar order is Move, Copy, Rename, Delete; Info shows a folder's total size including its contents (or the combined size of several selected items); a Back arrow next to Select all in Storage gives mouse-friendly navigation; the updater downloads the APK but no longer opens the installer by itself, so install it from the download notification or the Download folder.
- **v1.4.0** — Search: regular expressions with the `.*` button and a short guide; the search runs on the magnifier or the keyboard's search key instead of while typing, and the last 10 searches are offered under the empty search field. Results keep the title "Results", and going back from a folder opened from them returns to them; going back to any folder restores its scroll position. Send works with folders: the selection is packed into one named ZIP, kept or deleted on return. ZIP files can be previewed, their files opened without extracting, and extracted into a new folder (the whole ZIP or only the folder in view), also when a ZIP arrives through "Open with…" from another app. USB drives and SD cards appear at the top of Storage and through the system's "Explore" notification; their files can be opened and shared, and deleting there is permanent. Updater: the installer opens when you return to the app if the download ended with the app closed or in the background. Recents no longer lists twice a file reached through two paths.
- **v1.3.10** — Pinned items in Recents always stay at the top, in their own "Pinned" section, and no longer count towards the limit of 50 recent items, so recent files keep appearing below however many items are pinned. Fast-scroll bubble: when many names share their first word (`La…`, `El…`) it no longer shows the letter of the second word; the label always starts with the beginning of the name (`LA C`, or `F…E` in long series).
- **v1.3.9** — New fast-scroll thumb on the right edge of Storage, Recents and Trash: a slim bar you can drag through long lists, with a bubble that shows the initial, date or size depending on the sort order; when many files start the same way (`IMG_`, `PXL_`, `Screenshot_`, `20261114-`) it shows the date written in the name or the first part that changes. Renaming no longer replaces another file with the same name. "Save as" keeps long names complete and cancelling it no longer discards the pending paste. Folder shortcuts work with the app already open. Updater: the installer opens again after the download, a failed check is reported instead of "up to date", and a dismissed version is offered again on a manual check. Cancelled copies leave no partial files; deleting a single item runs in the background.
- **v1.3.8** — Fix: in-app update auto-install now works correctly on Android 13+ devices (added `RECEIVER_EXPORTED` flag to the DownloadManager broadcast receiver).
- **v1.3.7** — When saving a single shared file or pasting a single file from the clipboard, a "Save as" dialog now lets you confirm or edit the destination filename before the operation runs. The base name is pre-selected so you can type a new name immediately. Multiple-file operations are unaffected.
- **v1.3.6** — App no longer appears in "Open with…" for arbitrary file types (only shares and file-picker intents remain). Selection count label above the action bar. "Select all" and "Select by day" buttons in the Recent tab; select-all toggles (second tap deselects, check icon when all selected). Folder context menu now has "Add shortcut to home screen". Update dialog has three choices: Download APK, Remind me later, Dismiss update. APK update download uses DownloadManager for a direct in-app download with automatic installer launch on completion.
- **v1.3.5** — Recents now auto-discovers files created or downloaded by other apps (WhatsApp, camera, browser, Telegram, etc.) via a single MediaStore query — no hardcoded paths. Pull-to-refresh in Recents forces an immediate scan. Returning to Recents after 30+ seconds also triggers a fresh scan. Fixed thumbnail cache (was 20 KB cap — smaller than one thumbnail). Fixed discovery loop that required multiple taps to open a file. Fixed pull-to-refresh on empty folders (SwipeRefreshLayout was hidden).
- **v1.3.4** — App now appears in "Open with…" from other apps; opened file is registered in Recents and the browser navigates to its parent folder. App now appears as a file picker when other apps request an attachment or upload. Recents no longer auto-discovers or MediaStore-scans files; only manually opened or pinned items appear. Re-opening a file already in Recents keeps its position stable without promoting it to the top.
- **v1.3.3** — System trash now detected via MediaStore query (same as Google Photos), fixing missing Trash items. Folder item counts include both system and app trash. Only pinned folders appear in Recents automatically. Trash icon visible in both Storage and Recents tabs. New once-a-day update checker dialog.- **v1.3.2** — Critical fix: files now move to app trash instead of being deleted directly. Multi-selection also fixed. Multi-selection support added to Trash screen. Trash thumbnails use original filename for media detection. Visited folders now appear in Recents.
- **v1.3.1** — Trash screen redesigned with rich thumbnails, tap to open, long-press action bar, always-visible sections, info badge, combined empty confirmation, auto-delete countdown, and delete order changed.
- **v1.3.0** — Recents redesigned with selection, Locate, Pin, day separators, clear-keeping-pinned, compacted Storage header, breadcrumb full-width, folder sharing, share-text name dialog, smooth swipe.
- **v1.2.9** — Localized app name, extended Open picker, Info action for single item (including folders), Rename hidden on multi-selection, quick guide and GitHub links in Settings.
- **v1.2.8** — Smarter playlist names, Save here from share sheet, moved files removed from Recents.
- **v1.2.7** — Open/default app UX refinements and selection bar adjustments.
- **v1.2.6** — Multi-play playlists, select-all, paste label, progress bar, cancel long ops, delete-forever confirmation.
- **v1.2.5** — Default app direct action, searchable app picker, rich previews (audio/video/APK), APK install warning.
- **v1.2.0–v1.2.4** — Bilingual UI, language selector, stability fixes and incremental UX improvements.
- **v1.1.0** — Branding and package rename.
- **v1.0.0** — Initial baseline.

---

## Contributing

- Open an issue with context and reproduction steps
- One branch per feature or fix
- Small, focused commits
- Include screenshots for visual changes
- Describe how you validated changes before opening a PR

For technical details and development information, see **[DEVELOPMENT.md](DEVELOPMENT.md)**.

---

## License

Distributed under the MIT License. See [LICENSE](LICENSE) for details.

