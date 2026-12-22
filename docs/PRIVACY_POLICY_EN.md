# Privacy Policy – Dare World Radio (Android)

**Last Updated:** December 22, 2026  
**Application Name:** Dare World Radio (Android)  
**Package Name:** `com.dareworldradio.android`  
**Author & Developer:** Darko Tadić  
**Contact Email:** [dare.tadija@gmail.com](mailto:dare.tadija@gmail.com)  
**Source Code Repository:** [https://github.com/daretadija-code/dare-world-radio-android](https://github.com/daretadija-code/dare-world-radio-android)  
**License:** GNU General Public License v3.0 (`GPL-3.0-only`)

---

## 1. Overview

Dare World Radio is a free, open-source internet radio player for Android developed by **Darko Tadić**. Your privacy is important to us. This Privacy Policy explains what information the Dare World Radio Android application processes, how it is stored, which third-party services the application connects to, what permissions it requests, and what rights you have as a user.

**Key Summary:**
- **No personal data collection:** We do not collect, sell, rent, or trade your personal information.
- **No advertisements or trackers:** The application contains **no advertising SDKs**, **no analytics SDKs**, **no crash-reporting trackers**, and **no behavioral profiling**.
- **No account required:** You do not need to create an account or sign in to listen to radio stations, manage favorites, record streams, or use alarms.
- **Local-first design:** Your settings, favorites, custom stations, listening history, and audio recordings remain on your device.

---

## 2. Information We Collect and Process

### 2.1 Personal Information
Dare World Radio does **not** automatically collect any personally identifiable information (such as your name, phone number, contacts, precise or approximate GPS location, camera or microphone input, SMS messages, call logs, or advertising identifiers).

### 2.2 Locally Stored App Data
To provide its core functionality, Dare World Radio stores the following data **exclusively on your device** (in private application storage and, when you choose to save recordings externally, in the folder you select via Android's Storage Access Framework):
- **Application Preferences (`DataStore` / `SharedPreferences`):** Interface language, theme and high-contrast mode, text size, TalkBack accessibility preferences, visual animation toggle, 10-band equalizer and DSP audio profiles, playback behavior (auto-reconnect, auto-resume after phone calls, auto-play last station, Bluetooth disconnect behavior), recording format/quality/folder preferences, scheduled alarms/recordings, and catalog/update sync timestamps.
- **User Database (`user_data.db`):** Your favorite radio stations, custom favorite categories, a 30-day local archive of recently deleted favorites (so you can restore them), custom radio stations you manually add, and your listening history (up to 50 recent stations). Listening history can be disabled or cleared at any time in **Settings**.
- **Station Catalog (`catalog.db`):** A local offline database of public internet radio stations and metadata.
- **Audio Recordings:** Live radio streams that you explicitly choose to record are saved locally on your device. You control whether to rename, export, share (via Android Sharesheet), set as a ringtone, or delete your recordings.
- **Cached Public Statistics (`download_stats_cache.json`):** A temporary 6-hour local cache of public GitHub release download counts when you open the **Download Statistics** screen.

### 2.3 Optional User-Initiated Submissions & Communications
You may voluntarily choose to interact with the developer or submit catalog suggestions:
- **Suggesting a New Radio Station or Reporting a Station Problem:** If you use the built-in *Add Radio Station* or *Report Station Problem* dialogs, only the station details you enter (station name, country, city, stream URL, genre, description, and platform `"Android"`) are prepared for submission via a pre-filled GitHub Issue form in your browser, a pre-filled email in your email client addressed to `dare.tadija@gmail.com`, or a configured submission relay. The app does not attach personal device identifiers.
- **Direct Email Contact:** If you email `dare.tadija@gmail.com`, your email address and message content are used solely to respond to your inquiry or support request.
- **Optional Cross-Device Favorites Sync:** The application includes client support for optional cross-device favorites synchronization (`FavoritesCloudSyncClient`). If you ever explicitly configure a sync server and sign in with an email address and password, your credentials are sent over HTTPS to that server to obtain a session token. Passwords are **never** stored locally on your device; only the server URL, email address, session token, and last synchronization timestamp are stored in private app storage until you sign out.

### 2.4 Android System Backup
The application allows standard Android Auto Backup (`android:allowBackup="true"`). If you have enabled device backup in your Android system settings, Android may back up your local preferences and user database to your personal Google Drive backup according to Google's and Android's system backup policies. You can disable this at any time in your Android device settings.

---

## 3. Third-Party Services and Network Connections

Because Dare World Radio streams live internet radio and offers optional catalog and update checks, the application communicates with the following external services:

### 3.1 Third-Party Radio Broadcasters & Station Logos
When you play, test, or record a radio station, or load station logos/favicons, the app connects directly to the third-party radio broadcaster's server (over HTTPS or HTTP, as many public Icecast/Shoutcast radio streams worldwide still use HTTP). When you tap a station's website link, it opens in your default web browser.
- As with any standard internet connection, third-party streaming servers automatically receive your IP address and standard HTTP headers (such as `User-Agent: DareWorldRadioAndroid/<version>` and `Icy-MetaData: 1`).
- The developer of Dare World Radio does not control third-party radio stations, their servers, or their privacy practices.

### 3.2 GitHub (`github.com`, `api.github.com`, `raw.githubusercontent.com`)
The application connects to GitHub over HTTPS for the following purposes:
- **Catalog Updates:** Downloading verified station catalog updates (`curated_stations.json`, `catalog-manifest.json`, `catalog.db.gz`).
- **Application Update Checks:** Checking for newer stable versions of Dare World Radio (`update-manifest.json` and GitHub Releases). When installed via **Google Play**, app updates are routed through the Google Play Store. When installed outside Google Play (such as from GitHub or Uptodown), you can optionally download signed APK updates verified with SHA-256 checksums.
- **Public Download Statistics:** Fetching public release download counters from the official Dare World Radio GitHub repositories when you view the Download Statistics screen.
- **Optional Station Proposals & Problem Reports:** Opening pre-filled GitHub Issue forms or fetching public submission/report statuses.

GitHub's handling of standard HTTP request data (such as IP address) is governed by the [GitHub Privacy Statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement).

### 3.3 Radio Browser API (`*.api.radio-browser.info`)
The application may query public community mirrors of the [Radio Browser API](https://www.radio-browser.info/) (`de1`, `fi1`, `at1`, `nl1`) over HTTPS to fetch public radio station listings. No personal user data is sent in these requests—only standard HTTP headers (`User-Agent` and your IP address).

### 3.4 Google Connectivity Check (`connectivitycheck.gstatic.com/generate_204`)
During update checks, if Android reports an active network whose internet validation state is uncertain, the app may perform a lightweight `HEAD` request to `https://connectivitycheck.gstatic.com/generate_204` solely to distinguish an offline device from an unreachable update server. No personal data is transmitted.

### 3.5 Official Community Links (Telegram & WhatsApp)
The **Our Community** section contains optional links to the official Dare World Radio Telegram group, WhatsApp group, and the author's Telegram profile. The app declares package visibility (`<queries>`) for Telegram and WhatsApp solely to open these links in the native app if installed (otherwise opening them in your web browser). Joining these communities is completely optional and subject to Telegram's and WhatsApp's respective privacy policies.

---

## 4. Android Permissions Used

Dare World Radio requests only the permissions strictly necessary for its features:

| Permission | Purpose |
| :--- | :--- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Streaming live radio, loading station logos, checking internet connectivity, and fetching optional catalog or app updates. |
| `WAKE_LOCK`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Keeping audio playback, live recording, and radio alarms running reliably in the background and when the screen is off. |
| `POST_NOTIFICATIONS` | Showing persistent media playback controls, recording status notifications, alarm alerts, and update notices on Android 13+. |
| `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM` | Restoring and triggering your scheduled radio alarms and scheduled recordings accurately after a device restart. |
| `REQUEST_INSTALL_PACKAGES` | Used only when you install an in-app update downloaded from GitHub/non-Play sources (not used for Google Play installations). |
| `WRITE_SETTINGS` | Requested only if you explicitly choose to set one of your saved recordings as your device's default ringtone. |

---

## 5. Data Retention and Security

- **Retention:** All locally stored preferences, favorites, custom stations, listening history, and recordings remain on your device until you modify, clear, or delete them, or uninstall the application. Deleted favorites are retained locally in a recycle history for up to 30 days so you can restore them, after which they are automatically purged.
- **Security Measures:**
  - All connections to GitHub, the Radio Browser API, and update/catalog manifests use **HTTPS (TLS)** encryption.
  - Catalog updates and standalone APK updates are cryptographically verified using **SHA-256** checksums before installation.
  - The application contains **zero** embedded secrets, tracking keys, or hidden credentials.
  - Note: Because many public internet radio stations still broadcast over unencrypted HTTP, audio stream connections may use HTTP or HTTPS depending on the broadcaster.

---

## 6. Your Rights and Choices

Regardless of where you live (including under the EU General Data Protection Regulation — **GDPR**), you have full control over your data:
- **Disable or Clear History:** You can turn off listening history or clear it at any time in **Settings**.
- **Export, Edit, or Delete Local Data:** You can manage, export, or delete your favorites, custom stations, equalizer profiles, and audio recordings directly inside the app, or clear all application data via Android Settings / uninstalling the app.
- **Disable Automatic Checks:** You can disable automatic catalog updates and automatic app update checks in **Settings**.
- **Request Access or Deletion of Voluntary Communications:** If you have sent an email to the developer or submitted a public station proposal/problem report, you may contact [dare.tadija@gmail.com](mailto:dare.tadija@gmail.com) to request access to, correction of, or deletion of your correspondence or submission.

---

## 7. Children's Privacy

Dare World Radio does not knowingly collect personal information from children under the age of 13 (or the applicable age of digital consent in your country). Because the application does not collect personal data or require registration, no children's personal data is gathered by the developer. If you believe a child has voluntarily sent personal information via email, please contact us at [dare.tadija@gmail.com](mailto:dare.tadija@gmail.com) so we can promptly delete it.

---

## 8. Changes to This Privacy Policy

We may update this Privacy Policy from time to time to reflect improvements to the application or changes in legal requirements. Any updates will be published on this page with a revised **"Last Updated"** date. We encourage you to review this Privacy Policy periodically.

---

## 9. Contact Information

If you have any questions, concerns, or requests regarding this Privacy Policy or Dare World Radio, please contact the author:

- **Author:** Darko Tadić
- **Email:** [dare.tadija@gmail.com](mailto:dare.tadija@gmail.com)
- **GitHub Repository:** [https://github.com/daretadija-code/dare-world-radio-android](https://github.com/daretadija-code/dare-world-radio-android)
