# نبراس — Android wrapper

This Android Studio project packages the supplied `Nibras al Haqq.html` page inside a WebView. The HTML file is copied byte-for-byte to `app/src/main/assets/www/index.html`; its content and design are not edited. The launcher label is **نبراس**, and the launcher icon is cropped from the icon image supplied by the user.

## Build APK on GitHub
1. Create a GitHub repository and upload the contents of this folder to its root.
2. Open **Actions** and run **Build Nibras APK**, or push to `main` / `master`.
3. Download the `Nibras-debug-apk` artifact from the completed workflow.

You can also open this folder in Android Studio and build `app`.

## Unified download page
The deployment includes `download.html` with separate Android and iPhone options:
- Android: download the APK release asset.
- iPhone/iPad: open the PWA and add it to the Home Screen.

## iPhone PWA
- Open `https://omar11-source.github.io/-/` in Safari.
- Tap Share, then Add to Home Screen.
- The PWA works offline after its service worker caches the app.
- iPhone notifications require iOS 16.4 or newer and permission inside the installed PWA. iOS limits background alarms and notifications compared with Android; exact independent alarm scheduling is not guaranteed when Safari or the PWA is fully closed.

## Fixed reminder defaults
- Morning adhkar: 07:00.
- Evening adhkar: 17:00.
- Friday reminder: read Surah Al-Kahf and follow the Sunnah of Friday at 09:00.
- Athkar audio "الباقيات الصالحات": 08:00, 11:00, 14:00, 17:00, 20:00, and 22:00.
- Adhan: a separate exact Android alarm is scheduled for Fajr, Dhuhr, Asr, Maghrib, and Isha. It opens a full-screen Adhan screen and plays the Adhan while the app is closed or in the background.
- Automatic updates: the app checks GitHub Releases at startup and daily, and sends a notification when a newer APK is available.
- Google Sheets analytics: the app sends installation/open events to the configured receiver, with no name or location data.
- Friday reminder: 09:00.
- Prayer reminders: the app reads the prayer times calculated by the supplied HTML page when it is open and schedules the remaining prayers for that day.

## Important Android limitations
- The in-app About screen shares the installed APK file through Android's native share sheet.
- The app checks GitHub Releases at startup and shows an update dialog when a newer APK is available. Updating requires opening the release download because Android blocks silent APK installation outside Play Store.
- On first launch, the app requests notification and location permissions together, then guides the user to exact-alarm and full-screen-intent settings when Android requires separate approvals.
- Allow notifications when Android asks. Some manufacturers' battery controls may delay background alarms.
- Athkar audio uses an Android foreground media service; if the device closes the app or restricts battery usage, allow the app to run in the background and grant exact-alarm permission.
- Prayer notifications are scheduled from the existing page's calculation when the app is opened; this starter project does not independently refresh location or recalculate prayer times all day in the background.
- A full-screen prayer takeover is not enabled because Android restricts full-screen intents and requires additional user-granted eligibility/permissions.
- A debug APK is for testing. A Play Store release needs a separately configured signing key and release build.

## Google Sheets statistics (GitHub distribution)
The previous Google Sheets endpoint has been removed. The project is ready to connect to a new privacy-conscious Google Sheets receiver.

1. Follow `google-sheets/README-SETUP.txt` to create the Sheet and deploy the Apps Script Web App.
2. Paste the Web App `/exec` URL into `app/src/main/java/com/nibras/app/AnalyticsConfig.kt`.
3. For GitHub download totals, publish the APK as a GitHub Release asset and set the Apps Script properties `GITHUB_OWNER` and `GITHUB_REPO`.
4. Run `setupDashboard`, `recordGitHubDownloadSnapshot`, and optionally `createDailyDownloadTrigger` in Apps Script.
5. Commit and push the URL change to GitHub to build a new APK.

The app records `first_open` once per local installation and `app_open` on each launch. It sends a random installation ID and basic technical metadata only; no name, email, phone number, or location is collected. GitHub download totals count Release asset downloads, not unique people. First-open totals count installations that actually opened the app with internet access.
