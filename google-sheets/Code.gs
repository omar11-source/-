/**
 * Nibras analytics receiver + optional GitHub release download snapshots.
 * Deploy as a Web App: Execute as Me; Who has access: Anyone.
 * Configure GITHUB_OWNER and GITHUB_REPO in Project Settings > Script properties.
 */
function doPost(e) {
  try {
    var data = JSON.parse((e && e.postData && e.postData.contents) || '{}');
    var allowed = ['first_open', 'app_open'];
    if (allowed.indexOf(data.event) === -1 || !data.install_id) {
      return json_({ ok: false, error: 'invalid_event' });
    }
    var ss = SpreadsheetApp.getActiveSpreadsheet();
    var sheet = ss.getSheetByName('Events') || ss.insertSheet('Events');
    if (sheet.getLastRow() === 0) {
      sheet.appendRow(['Timestamp', 'Event', 'Install ID', 'App Version', 'Platform', 'Android SDK']);
    }
    sheet.appendRow([new Date(), data.event, String(data.install_id), data.app_version || '', data.platform || '', data.sdk || '']);
    return json_({ ok: true });
  } catch (err) {
    return json_({ ok: false, error: String(err) });
  }
}

function json_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}

/** Run manually once, then add a time-driven trigger (e.g. daily) for automatic snapshots. */
function recordGitHubDownloadSnapshot() {
  var props = PropertiesService.getScriptProperties();
  var owner = props.getProperty('GITHUB_OWNER');
  var repo = props.getProperty('GITHUB_REPO');
  if (!owner || !repo) throw new Error('Set GITHUB_OWNER and GITHUB_REPO in Script properties first.');

  var total = 0;
  var page = 1;
  while (true) {
    var url = 'https://api.github.com/repos/' + encodeURIComponent(owner) + '/' + encodeURIComponent(repo) + '/releases?per_page=100&page=' + page;
    var response = UrlFetchApp.fetch(url, {
      muteHttpExceptions: true,
      headers: { 'Accept': 'application/vnd.github+json', 'X-GitHub-Api-Version': '2022-11-28' }
    });
    if (response.getResponseCode() !== 200) throw new Error('GitHub API error: ' + response.getResponseCode() + ' ' + response.getContentText());
    var releases = JSON.parse(response.getContentText());
    releases.forEach(function (release) {
      (release.assets || []).forEach(function (asset) { total += Number(asset.download_count || 0); });
    });
    if (releases.length < 100) break;
    page++;
  }
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  var sheet = ss.getSheetByName('Downloads') || ss.insertSheet('Downloads');
  if (sheet.getLastRow() === 0) sheet.appendRow(['Snapshot time', 'GitHub release asset downloads (cumulative)']);
  sheet.appendRow([new Date(), total]);
}

/** Optional helper: run once to create a daily download-count snapshot trigger. */
function createDailyDownloadTrigger() {
  ScriptApp.newTrigger('recordGitHubDownloadSnapshot').timeBased().everyDays(1).atHour(3).create();
}

/** Optional: run once to create a simple live summary tab in the spreadsheet. */
function setupDashboard() {
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  var dash = ss.getSheetByName('Dashboard') || ss.insertSheet('Dashboard');
  dash.clear();
  dash.getRange('A1:B5').setValues([
    ['Nibras — Statistics', 'Value'],
    ['First opens (events)', '=COUNTIF(Events!B:B,"first_open")'],
    ['Unique installations opened', '=IFERROR(COUNTUNIQUE(FILTER(Events!C2:C,Events!B2:B="first_open")),0)'],
    ['Total app opens', '=COUNTIF(Events!B:B,"app_open")'],
    ['Latest GitHub release downloads', '=IFERROR(LOOKUP(2,1/(Downloads!B:B<>""),Downloads!B:B),0)']
  ]);
  dash.getRange('A1:B1').setFontWeight('bold');
  dash.autoResizeColumns(1, 2);
}
