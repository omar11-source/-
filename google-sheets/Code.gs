/**
 * Nibras Al-Haq analytics receiver and dashboard.
 * Supports the current Android app JSON payload:
 *   { event, install_id, app_version, platform, sdk }
 * Also accepts the legacy form fields:
 *   id, event, version
 *
 * Existing Events rows are preserved. Column positions are detected by header name,
 * so older sheets with a different column order remain readable.
 */

const NIBRAS_EVENTS_SHEET = 'Events';
const NIBRAS_DASHBOARD_SHEET = 'Dashboard';
const NIBRAS_DOWNLOADS_SHEET = 'Downloads';
const NIBRAS_ALLOWED_EVENTS = ['first_open', 'app_open', 'open'];

function doPost(e) {
  try {
    const data = readRequestData_(e);
    const installId = String(data.install_id || data.id || '')
      .replace(/[^a-zA-Z0-9-]/g, '')
      .slice(0, 64);
    if (!installId) return json_({ ok: false, error: 'missing_install_id' });

    let eventName = String(data.event || 'app_open').slice(0, 30);
    if (eventName === 'open') eventName = 'app_open'; // normalize legacy event
    if (NIBRAS_ALLOWED_EVENTS.indexOf(eventName) === -1) {
      return json_({ ok: false, error: 'invalid_event' });
    }

    const lock = LockService.getScriptLock();
    lock.waitLock(10000);
    try {
      const sheet = getOrCreateEventsSheet_();
      const columns = getHeaderMap_(sheet);
      const row = new Array(sheet.getLastColumn()).fill('');
      setByHeader_(row, columns, 'Timestamp', new Date());
      setByHeader_(row, columns, 'Event', eventName);
      setByHeader_(row, columns, 'Install ID', installId);
      setByHeader_(row, columns, 'App Version', String(data.app_version || data.version || '').slice(0, 30));
      setByHeader_(row, columns, 'Platform', String(data.platform || 'Android').slice(0, 30));
      setByHeader_(row, columns, 'Android SDK', String(data.sdk || '').slice(0, 12));
      sheet.appendRow(row);
    } finally {
      lock.releaseLock();
    }
    return json_({ ok: true });
  } catch (err) {
    return json_({ ok: false, error: String(err && err.message ? err.message : err) });
  }
}

function doGet() {
  const stats = calculateStats_();
  return json_(Object.assign({ ok: true }, stats));
}

function readRequestData_(e) {
  if (e && e.postData && e.postData.contents) {
    try { return JSON.parse(e.postData.contents); } catch (_) {}
  }
  return (e && e.parameter) ? e.parameter : {};
}

function getOrCreateEventsSheet_() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  let sheet = ss.getSheetByName(NIBRAS_EVENTS_SHEET);
  if (!sheet) sheet = ss.insertSheet(NIBRAS_EVENTS_SHEET);
  if (sheet.getLastRow() === 0) {
    sheet.appendRow(['Timestamp', 'Event', 'Install ID', 'App Version', 'Platform', 'Android SDK']);
  } else {
    ensureHeaders_(sheet, ['Timestamp', 'Event', 'Install ID', 'App Version', 'Platform', 'Android SDK']);
  }
  return sheet;
}

function ensureHeaders_(sheet, requiredHeaders) {
  const width = Math.max(sheet.getLastColumn(), 1);
  const headers = sheet.getRange(1, 1, 1, width).getValues()[0].map(String);
  requiredHeaders.forEach(function (name) {
    if (headers.indexOf(name) === -1) {
      headers.push(name);
      sheet.getRange(1, headers.length).setValue(name);
    }
  });
}

function getHeaderMap_(sheet) {
  const headers = sheet.getRange(1, 1, 1, sheet.getLastColumn()).getValues()[0].map(String);
  const map = {};
  headers.forEach(function (name, index) { map[name] = index; });
  return map;
}

function setByHeader_(row, map, name, value) {
  if (Object.prototype.hasOwnProperty.call(map, name)) row[map[name]] = value;
}

function calculateStats_() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  const sheet = ss.getSheetByName(NIBRAS_EVENTS_SHEET);
  const result = {
    uniqueInstalls: 0,
    firstOpens: 0,
    totalOpens: 0,
    events: 0,
    dailyActivity: [],
    versions: [],
    devices: []
  };
  if (!sheet || sheet.getLastRow() < 2) return result;

  const values = sheet.getDataRange().getValues();
  const headers = values[0].map(String);
  const ix = {};
  headers.forEach(function (h, i) { ix[h] = i; });
  const idCol = ix['Install ID'];
  const eventCol = ix['Event'];
  const timeCol = ix['Timestamp'];
  const versionCol = ix['App Version'];
  const platformCol = ix['Platform'];
  const sdkCol = ix['Android SDK'];

  const firstSeen = {};
  const latest = {};
  const daily = {};
  const versions = {};
  let firstOpens = 0;
  let totalOpens = 0;
  let eventCount = 0;

  for (let r = 1; r < values.length; r++) {
    const row = values[r];
    const id = idCol == null ? '' : String(row[idCol] || '');
    const eventName = eventCol == null ? '' : String(row[eventCol] || '');
    const dateValue = timeCol == null ? null : row[timeCol];
    const date = dateValue instanceof Date ? dateValue : (dateValue ? new Date(dateValue) : null);
    if (!id && !eventName) continue;
    eventCount++;

    if (eventName === 'first_open') {
      firstOpens++;
      if (id) firstSeen[id] = true;
    }
    if (eventName === 'app_open' || eventName === 'open') totalOpens++;

    if (id && date && !isNaN(date.getTime())) {
      if (!latest[id] || date > latest[id].timestamp) {
        latest[id] = {
          timestamp: date,
          event: eventName,
          version: versionCol == null ? '' : String(row[versionCol] || ''),
          platform: platformCol == null ? '' : String(row[platformCol] || ''),
          sdk: sdkCol == null ? '' : String(row[sdkCol] || '')
        };
      }
      const day = Utilities.formatDate(date, Session.getScriptTimeZone(), 'yyyy-MM-dd');
      daily[day] = (daily[day] || 0) + 1;
    }
    if (versionCol != null) {
      const version = String(row[versionCol] || 'Unknown');
      versions[version] = (versions[version] || 0) + 1;
    }
  }

  const devices = Object.keys(latest).map(function (id) {
    return {
      installId: id,
      lastActivity: latest[id].timestamp,
      lastEvent: latest[id].event,
      version: latest[id].version,
      platform: latest[id].platform,
      sdk: latest[id].sdk
    };
  }).sort(function (a, b) { return b.lastActivity - a.lastActivity; });

  result.uniqueInstalls = Object.keys(firstSeen).length;
  result.firstOpens = firstOpens;
  result.totalOpens = totalOpens;
  result.events = eventCount;
  result.dailyActivity = Object.keys(daily).sort().map(function (day) {
    return { date: day, events: daily[day] };
  });
  result.versions = Object.keys(versions).sort().map(function (version) {
    return { version: version, events: versions[version] };
  });
  result.devices = devices.slice(0, 200);
  return result;
}

/** Run once to create/update the Google Sheets dashboard. Existing Events data is retained. */
function setupDashboard() {
  getOrCreateEventsSheet_();
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  const dash = ss.getSheetByName(NIBRAS_DASHBOARD_SHEET) || ss.insertSheet(NIBRAS_DASHBOARD_SHEET);
  const stats = calculateStats_();

  dash.clear();
  dash.getRange(1, 1, 1, 2).setValues([['NIBRAS AL-HAQ | ADMIN DASHBOARD', 'Value']]);
  dash.getRange(2, 1, 5, 2).setValues([
    ['Unique installations (first_open)', stats.uniqueInstalls],
    ['First opens recorded', stats.firstOpens],
    ['Total app opens', stats.totalOpens],
    ['Total events', stats.events],
    ['Latest GitHub release downloads', getLatestDownloadCount_()]
  ]);
  dash.getRange('A1:B1').setFontWeight('bold').setBackground('#173b35').setFontColor('#ffffff');
  dash.getRange('A2:A6').setFontWeight('bold');

  const dailyStart = 9;
  dash.getRange(dailyStart, 1, 1, 2).setValues([['Daily activity', 'Events']]).setFontWeight('bold');
  if (stats.dailyActivity.length) {
    dash.getRange(dailyStart + 1, 1, stats.dailyActivity.length, 2)
      .setValues(stats.dailyActivity.map(function (x) { return [x.date, x.events]; }));
  }

  const versionStart = dailyStart + Math.max(stats.dailyActivity.length, 1) + 3;
  dash.getRange(versionStart, 1, 1, 2).setValues([['App version', 'Events']]).setFontWeight('bold');
  if (stats.versions.length) {
    dash.getRange(versionStart + 1, 1, stats.versions.length, 2)
      .setValues(stats.versions.map(function (x) { return [x.version, x.events]; }));
  }

  const deviceStart = versionStart + Math.max(stats.versions.length, 1) + 3;
  dash.getRange(deviceStart, 1, 1, 6)
    .setValues([['Install ID', 'Last activity', 'Last event', 'App version', 'Platform', 'Android SDK']])
    .setFontWeight('bold');
  if (stats.devices.length) {
    dash.getRange(deviceStart + 1, 1, stats.devices.length, 6)
      .setValues(stats.devices.map(function (d) {
        return [d.installId, d.lastActivity, d.lastEvent, d.version, d.platform, d.sdk];
      }));
    dash.getRange(deviceStart + 1, 2, stats.devices.length, 1).setNumberFormat('yyyy-mm-dd hh:mm:ss');
  }
  dash.setFrozenRows(1);
  dash.autoResizeColumns(1, 6);
  return 'Dashboard updated';
}

function getLatestDownloadCount_() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  const sheet = ss.getSheetByName(NIBRAS_DOWNLOADS_SHEET);
  if (!sheet || sheet.getLastRow() < 2) return 0;
  return Number(sheet.getRange(sheet.getLastRow(), 2).getValue()) || 0;
}

/** Record cumulative downloads for APK assets attached to GitHub Releases. */
function recordGitHubDownloadSnapshot() {
  const props = PropertiesService.getScriptProperties();
  const owner = props.getProperty('GITHUB_OWNER');
  const repo = props.getProperty('GITHUB_REPO');
  if (!owner || !repo) throw new Error('Set GITHUB_OWNER and GITHUB_REPO in Script properties first.');

  let total = 0;
  let page = 1;
  while (true) {
    const url = 'https://api.github.com/repos/' + encodeURIComponent(owner) + '/' +
      encodeURIComponent(repo) + '/releases?per_page=100&page=' + page;
    const response = UrlFetchApp.fetch(url, {
      muteHttpExceptions: true,
      headers: { 'Accept': 'application/vnd.github+json', 'X-GitHub-Api-Version': '2022-11-28' }
    });
    if (response.getResponseCode() !== 200) {
      throw new Error('GitHub API error: ' + response.getResponseCode() + ' ' + response.getContentText());
    }
    const releases = JSON.parse(response.getContentText());
    releases.forEach(function (release) {
      (release.assets || []).forEach(function (asset) { total += Number(asset.download_count || 0); });
    });
    if (releases.length < 100) break;
    page++;
  }

  const ss = SpreadsheetApp.getActiveSpreadsheet();
  const sheet = ss.getSheetByName(NIBRAS_DOWNLOADS_SHEET) || ss.insertSheet(NIBRAS_DOWNLOADS_SHEET);
  if (sheet.getLastRow() === 0) sheet.appendRow(['Snapshot time', 'GitHub release asset downloads (cumulative)']);
  sheet.appendRow([new Date(), total]);
  setupDashboard();
}

/** Optional: run once to schedule daily GitHub download snapshots. */
function createDailyDownloadTrigger() {
  const exists = ScriptApp.getProjectTriggers().some(function (t) {
    return t.getHandlerFunction() === 'recordGitHubDownloadSnapshot';
  });
  if (!exists) {
    ScriptApp.newTrigger('recordGitHubDownloadSnapshot').timeBased().everyDays(1).atHour(3).create();
  }
}

function json_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
