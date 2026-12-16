# LEHA Nova Browser

**by Le Ha**

A fast, private Android browser built around split-screen panes. Each pane can run its own proxy and its own isolated login session, so several accounts on the same site stay open side by side without leaking into each other.

## Features

### Split screen and proxy
- Split into 1, 2, 3 or 4 panes (horizontal, vertical or grid) with a draggable divider.
- Per-pane proxy (HTTP, HTTPS or SOCKS5, with username/password) and a per-pane IP check.
- Isolated login sessions per pane: separate cookies and site storage via WebView multi-profile.
- Bulk proxy import: `host:port`, `host:port:user:pass`, `socks5://user:pass@host:port`.
- Long-press a link to open it in the adjacent pane; in split mode links open in the opposite pane by default.
- Save a tab pair to the home screen and reopen it with the same left/right layout.

### Tabs
- Tab manager that scrolls to the current tab, with undo on close and reopen-closed-tab.
- Background tabs freeze after 3 minutes to save memory.
- Incognito tabs, swipe the address bar to switch tabs, long-press Back for history.

### Ad blocking (three layers)
- Domain rules, path rules and CSS element hiding, toggleable per site.
- EasyList, EasyPrivacy and ABPVN filter lists (plus extras), updated in-app.
- Shield view: inspect what was blocked (domain and rule), tap to allow and reload.
- Visual element picker to hide page elements, with multi-region selection.
- Custom blocklists in two tabs (link/frame and CSS), import/export as `.txt`.
- Skips YouTube ads and sponsor segments; blocks forced app opens and `.apk` downloads; upgrades HTTP to HTTPS.

### Media
- Detects MP4 and M3U8 streams, quality selection, HLS download; small-video filtering; mobile-data warnings.
- Full screen with 1.0x to 3.0x zoom and swipe controls for seek, volume and brightness; background playback and picture-in-picture.
- Playback speed, long-press sleep timer (15/30/60 minutes, shown in the notification), per-site speed memory.

### Tools
- Built-in AI assistant (Gemini): summarize, extract key points, translate, explain a selection, fact-check, summarize a link.
- Read-aloud with language-matched voice, highlight and auto-scroll; reader mode (Light/Sepia/Dark).
- Full-page screenshot up to 16,000 px, save as PDF, find in page, view source, translate page.
- Desktop/iPad/custom User-Agent per site; DNS over HTTPS (1.1.1.1 and others).

### Interface and data
- Address bar at top or bottom, three heights, configurable buttons; home screen with shortcuts, tab pairs and notes, collapsible to a bubble.
- Scheduled dark mode, per-site keep-screen-on, accent color, wallpaper; Vietnamese and English UI.
- Multi-level bookmarks with `.html` import from Chrome/Edge; PIN/fingerprint lock; auto-clear on exit; encrypted `.nova` backup and restore, plus JSON 1.0.0 import.

## Build

Requirements: JDK 17, Android SDK (platform 35, build-tools 35.0.0).

```bash
# debug build
./gradlew assembleDebug

# signed release build: create keystore.properties in the project root
#   storeFile=nova-leha-release.jks
#   storePassword=...
#   keyAlias=novaleha
#   keyPassword=...
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/`. `keystore.properties` and `.jks` files are covered by `.gitignore` and must never be committed.

## Notes for 1.3.0

Package `com.leha.nova`, versionCode 130, Android 8 and later. Install over an older build with the same signature to keep your data; avoid uninstalling if you want to preserve on-device login profiles.

### Multiple accounts

- Tap the round avatar on the address bar, or open **Menu, Profiles**. In split mode, tap a pane's color number and choose **Profile**. Four built-in groups map to the four quick positions on a fresh install. Use **Add profile** for more groups, with a name and color; long-press a card to edit. Profiles are stored on-device only.
- Selecting a profile applies it to the current pane. If that profile is already visible in another pane, focus moves there instead. Create one profile per account on the same website and sign in once in each. When WebView supports multi-profile, cookies and site storage stay separate per profile; extra profiles always require that support. For the four built-in groups, keep **Isolated login** enabled and reopen tabs in isolated mode if it was ever turned off. Without WebView multi-profile support, the four groups share cookies and the app shows a warning.
- Each profile carries its own tab group, bookmarks, history, extension permissions, proxy assignment, zoom level and User-Agent. Unlabeled bookmarks and history from 1.2 land in the first profile. With tab restore enabled, regular URLs of hidden groups are saved; incognito tabs are never saved. Restoring after the app closes can drop unsubmitted forms or playback state.
- **Authenticate on profile open** applies to added profiles, using the device screen lock or enrolled biometrics. When the app goes to background outside PiP, locked profiles return to a waiting list. This is a switch-time gate only: names and colors remain visible, files are not separately encrypted, and it does not replace the app lock. Enable the full app lock to protect the four built-in groups and shared data. Lock settings do not travel with backup files.
- At most four panes run at once. The number of extra profiles depends on memory, storage and WebView. Panes share the Android system, default IP, notes, collections library, home screen, downloads, proxy server list and general settings. Use Android autofill for passwords; the app never copies passwords or cookies to another device. Some sites restrict WebView sign-in or require re-authentication.

### Quick controls

- The **Menu** uses icons with short labels. Tap the two-line icon next to Settings to pick small list, large list, two-row, three-row or expanded grid; two- and three-row modes scroll horizontally. The choice is remembered.
- The **side panel** opens from the tab count or the home-screen side-panel button. A vertical icon rail switches between tab manager, layout, notes, collections, bookmarks, history and Gemini. On screens 760 dp and wider the panel can pin beside the page.
- **Split screen** runs one to four browser panes. Pick a layout and drag the divider to set a 15-85% ratio. Each pane has a fixed color number, its own address bar, tab group, WebView back history, per-domain zoom and device profile. Tap the color number for pane options; commands hidden in a narrow pane remain available there. The top-right button maximizes a pane and restores the previous layout; long-press hides the pane. Bottom controls act on the pane with the colored border.
- In the side panel, choosing a hidden pane's color number brings its whole tab group back to the current position; choosing a visible pane's number moves focus. Wide, tall panes also show a horizontally scrolling tab strip. **Close all** in the tab manager only closes the current group's tabs. Opening a page beside another copies the URL into the target profile.
- **Isolated login** is on by default for new tabs when Android System WebView supports multi-profile. If a shared-cookie warning appears, update WebView and restart; do not use panes for accounts that need isolation while the warning is shown. These are browser profiles inside one Android app: the OS, real device identifiers, default IP, downloads, notes, home data and app permissions are still shared.
- **Device** changes the User-Agent for a pane or for one site inside it: desktop, iPad, foldable phone, iPhone, Pixel 9, Galaxy S24 or a custom string. **Zoom** runs 50% to 250% in 5% steps; fixed-layout pages may not scale exactly.
- **Notes** support titles, rich text, links and file attachments. The image icon picks multiple images at once; the paperclip picks multiple files. Images sit below the content in a 2-5 column grid depending on width, up to three rows per page. Tap to view large, swipe to move between images, long-press to open externally; the x button removes an image when you press **Save**. Practical limits depend on memory, storage and the file picker.

### Downloads and video capture

- Open **Downloads** from the menu. **Images on page** shows thumbnails for individual or bulk selection; long-press opens an image in a new tab. Previews may use extra data. **Downloaded and downloading files** opens the task list.
- Tap **Capture video** or **Rescan video** after the page starts playing. Detection combines media elements, media URLs, metadata and WebView-observed requests. Specs come from the player, a 1 KB Range request for size, and the HLS playlist for duration. Filters hide short, light or small-frame clips; **Show short clips** overrides them. Two or more direct files can download as a group. HLS and DASH have their own stream selection and export flow.
- **Quick link download** accepts HTTP(S) file URLs and posts from Facebook, X, Instagram, VK and other sites; Android Share works too. Posts open in a tab and get scanned for media, sometimes requiring sign-in and pressing play first. The blocklist accepts exact URLs or domains, one per line; a domain also covers its subdomains.
- **Playback** uses Media3 ExoPlayer for compatible MP4, HLS and DASH, with full screen, pinch zoom, seek where the source allows it, and brightness/volume gestures. PiP and background playback depend on the device, system settings and app permissions. Set the sleep timer before playing to stop automatically.
- **Clip trimming** accepts seconds, minutes:seconds or hours:minutes:seconds and saves MP4 via Media3 Transformer. Keep the app open and leave room in temporary storage. Trimming and DASH export suit finite, non-DRM sources with compatible codecs; results vary by format and device.
- **HLS download** lets you pick a quality and saves the existing MPEG-TS segments; it does not record live streams continuously. **Wi-Fi only downloads** restricts connections: system downloads follow the condition set at creation time, while HLS and clip export re-check on each new request, so losing Wi-Fi can fail a task. With **HLS subtitles** enabled, the app looks for Vietnamese and English WebVTT tracks declared in the master playlist and saves them as separate `.vtt` files; multi-segment subtitles can drift.
- Only download content you have the right to keep. No site is guaranteed to work: DRM, internal blob URLs, expired access tokens, unsupported formats, separate sign-in requirements or server refusals can all break download or playback. Media3 playback and export use a direct connection and do not carry profile cookies or per-pane proxy settings.

### Home screen and library

- On the home screen, tap the signature to edit it. Create folders, add shortcuts, or long-press a shortcut to change its folder. **Arrange** enables drag and drop. **Add to home screen** from the menu pre-fills the current page title and URL.
- **Collections** saves URLs with title, folder, tags and notes. Type a folder name when saving; separate multiple tags with commas. Filter by folder or search with `#tag`. Tap an item to open, edit, move or delete it. Room stores page metadata and links; page content still needs a network connection.

### Gemini

Go to **Settings, Gemini AI**, get a personal key from [Google AI Studio](https://aistudio.google.com/apikey) and enter it in the app. The default model is `gemini-flash-latest`; you can enter any model code your account supports. The reasoning level applies to the Gemini 2.5 line. Do not reuse a key from an older build. Quotas and pricing depend on your Google account.

When you ask about a page, its text, address and title may be sent to Google Gemini. Avoid sending sensitive data. The conversation ends when the assistant panel closes.

### Backup and restore

1. Open **Backup and restore, Export backup**. Pick local storage or Google Drive in the Android file picker; Drive appears only when the Drive app with picker support is installed and signed in. Backup is on demand, not automatic sync.
2. Set a dedicated password for the `.nova` file, at least 8 characters, and store it somewhere safe. Wait for the completion notice and confirm the upload finished in Drive.
3. To restore, choose **Restore backup**, pick the file and enter the password. Restore overwrites the corresponding data, so back up the current state first. For original 1.0.0 JSON files, leave the password empty. Only import files you created and trust.
4. Leave enough space for temporary files and extracted attachments, and close running download tasks before restoring. Re-grant extension permissions afterwards.

`.nova` files use PBKDF2-HMAC-SHA256 with a random salt and chunked AES-256-GCM. A backup includes general preferences, history, bookmarks, home screen, tab pairs, regular tabs when tab restore is on, ratios, per-site data, collections, notes and attachments, filters, proxy profiles including credentials, extensions and the download list. It does not contain the downloaded files themselves. Legacy JSON backups may hold proxy credentials in plain text.

API keys, PINs, lock settings, incognito tabs, extension permissions, cookies, web passwords and per-site private storage are not transferred. Installing over the same signature keeps WebView profiles on the device. Use Android autofill to reduce re-entering passwords; individual sites may still require sign-in or multi-factor authentication.

### Extensions

Open **Extensions, Import extension ZIP**. The ZIP must contain `manifest.json` at its root, manifest version 2 or 3, with `content_scripts` declaring `matches` and CSS or JS files. After installing, open a compatible site, return to the extension panel and grant permission per origin. Revoke or remove extensions in the same panel. Reload other open tabs for changes to take effect.

Extensions run in the main page context after load and can read and modify sites they are granted. Only use code you trust. They do not run in incognito tabs. Limits are 4 MiB unpacked and 256 files per package. There is no direct Chrome Web Store install, CRX support, `chrome.*` API, background extension, service worker, or full desktop Chromium feature set.

A sample CSS extension ships in `examples/reading`: zip the two files in that folder directly, install it, and enable it on a page with paragraphs to try it.

## Checks

Encryption check on JDK 17:

```bash
mkdir -p build/checks
javac -d build/checks app/src/main/java/com/leha/nova/data/BackupCipher.java checks/BackupTest.java
java -cp build/checks BackupTest
```

Android UI tests: `./gradlew testDebugUnitTest` covers profiles, tabs, history, bookmarks, image grids, menu modes, video data handling and phone/tablet layouts under Robolectric on Android 15. Screenshots land in `app/build/snapshots/`; WebView content and the system keyboard do not render in that environment.

Home screen check: with Node.js, Playwright and Chromium available, run `node checks/home.cjs` from the project root. Set `CHROMIUM` if the executable is not at `/usr/bin/chromium`. The check uses sample data and a mocked Android bridge at five widths.

Video scan check: `node checks/media.cjs` runs against sample data, no external sites required.

## Technical Notes

- The first pane uses the WebView global proxy. Other panes load pages through their own proxy for GET requests; form submissions (POST) go through the first pane's proxy.
- Per-pane session isolation needs a recent Android System WebView with multi-profile support.

## Source Layout

```
app/src/main/java/com/leha/nova/
  BrowserActivity.kt   main screen
  browser/             tabs, WebView client, sessions
  ui/                  address bar, split screen, pickers
  proxy/               proxy and DNS over HTTPS
  adblock/             ad blocker
  media/               full screen, background playback, downloads
  ai/                  AI assistant
  tools/               find in page, reader mode, screenshot, read-aloud
  home/                home screen
  security/ settings/ data/ core/
app/src/main/assets/   home screen and page scripts
```

## License

Copyright (c) 2026 Le Ha. Released under the Apache License 2.0; see `LICENSE`.
