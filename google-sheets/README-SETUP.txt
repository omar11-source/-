NIBRAS — GOOGLE SHEETS ANALYTICS SETUP

PART A — Create the Google Sheet receiver
1. Create a new Google Sheet named: Nibras Statistics.
2. In the Sheet, open Extensions > Apps Script.
3. Replace the editor contents with the full contents of Code.gs from this folder.
4. Save the project.
5. Click Deploy > New deployment > select Web app.
6. Set Execute as: Me.
7. Set Who has access: Anyone.
8. Deploy, approve Google's authorization prompt, and copy the Web app URL ending in /exec.
9. In the Android project, open:
   app/src/main/java/com/nibras/app/AnalyticsConfig.kt
   Replace PASTE_YOUR_GOOGLE_APPS_SCRIPT_WEB_APP_URL_HERE with the copied URL.
10. Commit and push the change to GitHub. The GitHub Actions workflow will build a new APK.

PART B — Configure GitHub download counts
1. In Apps Script, open Project Settings > Script properties > Add script property.
2. Add GITHUB_OWNER = your GitHub username or organization.
3. Add GITHUB_REPO = your repository name.
4. Return to the script editor and run setupDashboard once to create the summary tab.
5. Run createDashboardRefreshTrigger once to refresh Dashboard every five minutes.
6. Run recordGitHubDownloadSnapshot once.
7. Optionally run createDailyDownloadTrigger once to record a daily snapshot automatically.
7. The Downloads tab records cumulative download counts for assets attached to GitHub Releases, and Dashboard summarizes the main numbers.

WHAT THE NUMBERS MEAN
- Events tab / first_open: first app launch recorded on that installation.
- Events tab / app_open: app launch events; the same installation can appear many times.
- Unique first_open count (distinct Install ID): approximate number of installations that opened the app.
- Downloads tab: GitHub Release asset downloads, NOT unique people and NOT all downloads of arbitrary repository files.

IMPORTANT
- GitHub's download_count is available for assets attached to GitHub Releases. Publish the APK as a Release asset for this counter to work.
- A download does not prove installation. first_open is recorded only when the installed app is opened and has internet access.
- The app sends a random installation ID and basic app event metadata only. It does not send names, email addresses, phone numbers, or location.
- If users clear app data or reinstall, a new installation ID may be created. Offline events are not queued for later delivery.
- Anyone with the Web App URL can technically submit events. Do not treat these counters as audited/security-grade metrics.
