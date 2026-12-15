# نبراس — Android wrapper

This Android Studio project packages the supplied `Nibras al Haqq.html` page inside a WebView. The HTML file is copied byte-for-byte to `app/src/main/assets/www/index.html`; its content and design are not edited. The launcher label is **نبراس**, and the launcher icon is cropped from the icon image supplied by the user.

## Build APK on GitHub
1. Create a GitHub repository and upload the contents of this folder to its root.
2. Open **Actions** and run **Build Nibras APK**, or push to `main` / `master`.
3. Download the `Nibras-debug-apk` artifact from the completed workflow.

You can also open this folder in Android Studio and build `app`.

## Fixed reminder defaults
- Morning adhkar: 07:00.
- Evening adhkar: 17:00.
- Dhikr voice reminder: every 3 hours.
- Friday reminder: 09:00.
- Prayer reminders: the app reads the prayer times calculated by the supplied HTML page when it is open and schedules the remaining prayers for that day.

## Important Android limitations
- Allow notifications when Android asks. Some manufacturers' battery controls may delay background alarms.
- Android may restrict exact alarms or background text-to-speech depending on OS version and device settings.
- Prayer notifications are scheduled from the existing page's calculation when the app is opened; this starter project does not independently refresh location or recalculate prayer times all day in the background.
- A full-screen prayer takeover is not enabled because Android restricts full-screen intents and requires additional user-granted eligibility/permissions.
- A debug APK is for testing. A Play Store release needs a separately configured signing key and release build.

## Google Sheets statistics (GitHub distribution)
The project includes optional privacy-conscious usage counters and a Google Apps Script receiver in `google-sheets/`.

1. Follow `google-sheets/README-SETUP.txt` to create the Sheet and deploy the Apps Script Web App.
2. Paste the Web App `/exec` URL into `app/src/main/java/com/nibras/app/AnalyticsConfig.kt`.
3. For GitHub download totals, publish the APK as a GitHub Release asset and set the Apps Script properties `GITHUB_OWNER` and `GITHUB_REPO`.
4. Run `setupDashboard`, `recordGitHubDownloadSnapshot`, and optionally `createDailyDownloadTrigger` in Apps Script.
5. Commit and push the URL change to GitHub to build a new APK.

The app records `first_open` once per local installation and `app_open` on each launch. It sends a random installation ID and basic technical metadata only; no name, email, phone number, or location is collected. GitHub download totals count Release asset downloads, not unique people. First-open totals count installations that actually opened the app with internet access.
