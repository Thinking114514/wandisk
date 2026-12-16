# Wandisk Privacy Policy

Effective date: December 16, 2026

Wandisk (Chinese name 「腕盘」, package name com.panwear.watch, the “App”) is developed and open-sourced by Thinking114514 (the “Developer”, “we” or “us”). We understand the importance of your personal information and follow the principles of “local-first, minimum necessity, no collection, no upload”. This Policy explains how your information is processed, stored and protected when you use the App.

The key point first: the App has no Developer-operated server, no account system, and integrates no analytics, advertising, push or crash-upload SDK. We do not collect, upload, sell or provide your personal information to any third party. Your login credentials, settings and logs are all stored on your own device.

## 1. What Information We Process

The Developer does not collect any personally identifiable information. To operate the App, the following information is processed only locally on your device:

- Baidu Netdisk credentials and session state: BDUSS and STOKEN that you enter or obtain via web login, plus display information returned by Baidu endpoints such as nickname and VIP level. Purpose: maintain your session and send requests directly to Baidu servers. Stored in the App's private directory on your device, encrypted by default with Android Keystore and EncryptedSharedPreferences (AES-256-GCM). If encryption fails on certain devices due to keystore errors, data falls back to ordinary SharedPreferences in the App's private directory. Deleted when you log out or uninstall the App.
- File lists and local index cache: directories you browsed, file names, sizes, modification times and thumbnail URLs, used for display and faster re-browsing. Stored in the App's private local database as cache only.
- Favorites, recents, home layout and transfer task records: used for local features such as favorites, recent history, custom home and resumable transfers. Stored in the App's private database or preferences.
- App settings: language, accent color, liquid glass and performance tier, custom background path and parameters, etc. Stored in local DataStore.
- Custom background images: copied to the App's private directory for display only after you choose them.
- Diagnostic logs and crash stacks: weblogin_log.txt (login process log), api_log.txt (API call log), crash.txt (uncaught exception stack). Stored only in the App's private directory and never uploaded automatically. Only when you explicitly tap “Share full log” will they be sent via the system share sheet to a recipient you choose.
- Downloaded/uploaded local files: saved to the device directory you select in the App and managed by you.

The App does not collect your name, phone number, email, contacts, SMS, location, device identifiers such as IMEI or MAC, installed app list, or clipboard contents (pasting credentials happens only when you actively do so).

## 2. Network Requests and Third-Party Services

The App does not send your information to the Developer. Only where necessary for features, your device connects directly to the following third-party services, without any Developer relay server:

- Baidu Netdisk services: openapi.baidu.com, pan.baidu.com, d.pcs.baidu.com, wappass.baidu.com, etc., used for login, account info, file browsing and preview, upload/download, share access and transfer, trash, etc. These requests carry your credentials and operation parameters and are processed by Baidu under its privacy policy and user agreement; the Developer cannot access or control them. Your relationship with Baidu is governed by Baidu's rules.
- GitHub: github.com and GitHub Releases download hosts, used for update checks (requesting the public update.json file), downloading new versions, and opening the open-source repository and legal pages. Update checks do not attach your account, device identifiers or Netdisk data and only generate ordinary HTTPS requests; GitHub may log standard access data such as IP address and User-Agent under its own rules, and GitHub's privacy statement applies.
- System components: in “web login”, the built-in WebView loads Baidu's login page; for local file management, the App may optionally invoke Shizuku that you installed yourself; sharing and opening files uses the system share sheet, browser or the app you choose. All of these are handled by the respective system or third party under their own rules.

The App integrates no third-party analytics, advertising, push, social login, map, payment or crash-reporting SDK.

## 3. Permissions and Purposes

The App requests permissions only when the corresponding feature is needed. You may deny or revoke them at any time in system settings:

- Network (INTERNET) and network state (ACCESS_NETWORK_STATE): access Baidu Netdisk and GitHub, and determine whether the network is available.
- Notifications (POST_NOTIFICATIONS): show notifications for transfer completion, upload/download progress and crash notices.
- Foreground service and wake lock (FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC, WAKE_LOCK): keep upload/download tasks running in the background.
- Read images (READ_MEDIA_IMAGES, READ_MEDIA_VISUAL_USER_SELECTED; READ_EXTERNAL_STORAGE on Android 12 and below): only to let you pick a custom background image from your gallery.
- Shizuku permission (moe.shizuku.manager.permission.API_V23): optional; used to browse and manage local device files with the permissions Shizuku provides. Not granting it does not affect core features such as browsing, uploading and downloading on Netdisk.
- File sharing (FileProvider): only when you actively share or open a downloaded file, temporarily grants the target app read access to that file.

## 4. Storage, Protection and Deletion

1. Location: all data above is stored locally on your device (the App's private directory /data/data/com.panwear.watch and the download directory you select). System backup is disabled (allowBackup=false).
2. Protection: credentials are encrypted by default using Android Keystore; cleartext HTTP is disabled (usesCleartextTraffic=false) and network requests use HTTPS.
3. Retention: data is kept locally only while you use the App, until you delete it or uninstall the App.
4. Your control: you can log out in the App to clear local credentials, clear logs, change or remove the custom background; you can clear app data or uninstall the App at any time in system settings. Since the Developer holds none of your data, there is no server-side copy to request deletion of.
5. Cross-border transfer: the App does not transmit your personal information to the Developer or any third party; when you directly access Baidu and GitHub services, their own cross-border rules apply.

## 5. Security Incidents

Because the App stores no data on Developer servers, there is no scenario in which your personal information is leaked through a Developer server breach. If your device is lost or your credentials are obtained by others, immediately change your Baidu account password, sign out of all devices and invalidate old credentials.

## 6. Protection of Minors

The App does not knowingly collect personal information from minors. Minors should use the App with the consent and guidance of their guardians and avoid storing or processing sensitive personal information. If a guardian discovers unauthorized use by a minor, they may help uninstall the App and clear local data.

## 7. Updates to This Policy

We may update this Policy in response to functional changes, laws, regulations or regulatory requirements. Updated versions will be published in the open-source repository and in the App under “Settings → About → Legal & Agreements” and released with new versions. If an update materially changes your rights, we will notify you prominently in the App. Your continued use of the App after an update takes effect constitutes acceptance of the updated Policy.

## 8. Contact Us

For any questions, comments or complaints about this Policy or personal information processing, please contact the Developer via:

- Repository Issues: https://github.com/Thinking114514/wandisk/issues
- The official feedback group listed on the “Settings → About” page in the App
- Repository homepage: https://github.com/Thinking114514/wandisk

We will verify and respond as soon as possible after receiving your message. This Policy forms part of the in-app agreements and applies together with the Terms of Service, Copyright Notice and Open Source Licenses.
