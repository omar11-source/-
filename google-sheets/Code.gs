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

function dateFromCell_(value) {
  if (value instanceof Date && !isNaN(value.getTime())) return value;
  if (value === '' || value == null) return null;
  const d = new Date(value);
  return isNaN(d.getTime()) ? null : d;
}

function bucketFor_(map, key) {
  if (!map[key]) map[key] = { events: 0, opens: 0, firstOpens: 0, ids: {} };
  return map[key];
}

function calculateStats_() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  const sheet = ss.getSheetByName(NIBRAS_EVENTS_SHEET);
  const tz = Session.getScriptTimeZone();
  const now = new Date();
  const todayKey = Utilities.formatDate(now, tz, 'yyyy-MM-dd');
  const start7 = new Date(now.getTime() - 7 * 24 * 60 * 60 * 1000);
  const start30 = new Date(now.getTime() - 30 * 24 * 60 * 60 * 1000);
  const result = {
    uniqueInstalls: 0, uniqueDevices: 0, activeToday: 0, active7Days: 0,
    active30Days: 0, installs7Days: 0, installs30Days: 0,
    firstOpens: 0, totalOpens: 0, events: 0,
    dailyActivity: [], weeklyActivity: [], monthlyActivity: [],
    versions: [], devices: []
  };
  if (!sheet || sheet.getLastRow() < 2) return result;

  const values = sheet.getDataRange().getValues();
  const headers = values[0].map(String);
  const ix = {};
  headers.forEach(function (h, i) { ix[h] = i; });
  const idCol = ix['Install ID'], eventCol = ix['Event'], timeCol = ix['Timestamp'];
  const versionCol = ix['App Version'], platformCol = ix['Platform'], sdkCol = ix['Android SDK'];

  const firstSeen = {}, latest = {}, daily = {}, weekly = {}, monthly = {}, versions = {};
  const activeToday = {}, active7 = {}, active30 = {};
  let firstOpens = 0, totalOpens = 0, eventCount = 0;

  for (let r = 1; r < values.length; r++) {
    const row = values[r];
    const id = idCol == null ? '' : String(row[idCol] || '');
    const eventName = eventCol == null ? '' : String(row[eventCol] || '');
    const date = timeCol == null ? null : dateFromCell_(row[timeCol]);
    if (!id && !eventName) continue;
    eventCount++;

    if (eventName === 'first_open') {
      firstOpens++;
      if (id) {
        if (!firstSeen[id] || (date && date < firstSeen[id])) firstSeen[id] = date || firstSeen[id] || null;
      }
    }
    if (eventName === 'app_open' || eventName === 'open') totalOpens++;

    if (id && date) {
      if (!latest[id] || date > latest[id].timestamp) {
        latest[id] = {
          timestamp: date, event: eventName,
          version: versionCol == null ? '' : String(row[versionCol] || ''),
          platform: platformCol == null ? '' : String(row[platformCol] || ''),
          sdk: sdkCol == null ? '' : String(row[sdkCol] || '')
        };
      }
      const dayKey = Utilities.formatDate(date, tz, 'yyyy-MM-dd');
      const dayBucket = bucketFor_(daily, dayKey);
      dayBucket.events++;
      dayBucket.ids[id] = true;
      if (eventName === 'first_open') dayBucket.firstOpens++;
      if (eventName === 'app_open' || eventName === 'open') dayBucket.opens++;

      const weekDate = new Date(date);
      weekDate.setHours(0, 0, 0, 0);
      const weekday = (weekDate.getDay() + 6) % 7;
      weekDate.setDate(weekDate.getDate() - weekday);
      const weekKey = Utilities.formatDate(weekDate, tz, 'yyyy-MM-dd');
      const weekBucket = bucketFor_(weekly, weekKey);
      weekBucket.events++;
      weekBucket.ids[id] = true;
      if (eventName === 'first_open') weekBucket.firstOpens++;
      if (eventName === 'app_open' || eventName === 'open') weekBucket.opens++;

      const monthKey = Utilities.formatDate(date, tz, 'yyyy-MM');
      const monthBucket = bucketFor_(monthly, monthKey);
      monthBucket.events++;
      monthBucket.ids[id] = true;
      if (eventName === 'first_open') monthBucket.firstOpens++;
      if (eventName === 'app_open' || eventName === 'open') monthBucket.opens++;

      if (dayKey === todayKey) activeToday[id] = true;
      if (date >= start7) active7[id] = true;
      if (date >= start30) active30[id] = true;
    }

    if (versionCol != null) {
      const version = String(row[versionCol] || 'Unknown');
      versions[version] = (versions[version] || 0) + 1;
    }
  }

  Object.keys(firstSeen).forEach(function (id) {
    const d = firstSeen[id];
    if (d && d >= start7) result.installs7Days++;
    if (d && d >= start30) result.installs30Days++;
  });

  result.uniqueInstalls = Object.keys(firstSeen).length;
  result.uniqueDevices = Object.keys(latest).length;
  result.activeToday = Object.keys(activeToday).length;
  result.active7Days = Object.keys(active7).length;
  result.active30Days = Object.keys(active30).length;
  result.firstOpens = firstOpens;
  result.totalOpens = totalOpens;
  result.events = eventCount;

  result.dailyActivity = Object.keys(daily).sort().map(function (key) {
    const b = daily[key];
    return { date: key, events: b.events, activeDevices: Object.keys(b.ids).length, firstOpens: b.firstOpens, opens: b.opens };
  });
  result.weeklyActivity = Object.keys(weekly).sort().map(function (key) {
    const b = weekly[key];
    return { weekStarting: key, events: b.events, activeDevices: Object.keys(b.ids).length, firstOpens: b.firstOpens, opens: b.opens };
  });
  result.monthlyActivity = Object.keys(monthly).sort().map(function (key) {
    const b = monthly[key];
    return { month: key, events: b.events, activeDevices: Object.keys(b.ids).length, firstOpens: b.firstOpens, opens: b.opens };
  });
  result.versions = Object.keys(versions).sort().map(function (version) {
    return { version: version, events: versions[version] };
  });
  result.devices = Object.keys(latest).map(function (id) {
    return {
      installId: id, lastActivity: latest[id].timestamp, lastEvent: latest[id].event,
      version: latest[id].version, platform: latest[id].platform, sdk: latest[id].sdk
    };
  }).sort(function (a, b) { return b.lastActivity - a.lastActivity; }).slice(0, 200);
  return result;
}

/** Run to create/update the dashboard. Existing Events and Downloads data are retained. */
function setupDashboard() {
  getOrCreateEventsSheet_();
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  const dash = ss.getSheetByName(NIBRAS_DASHBOARD_SHEET) || ss.insertSheet(NIBRAS_DASHBOARD_SHEET);
  const stats = calculateStats_();

  // Only the Dashboard sheet is rebuilt. Events and Downloads are never cleared.
  dash.getCharts().forEach(function (chart) { dash.removeChart(chart); });
  dash.clear();

  const summary = [
    ['التثبيتات الفريدة (first_open)', stats.uniqueInstalls],
    ['الأجهزة الفريدة التي استخدمت التطبيق', stats.uniqueDevices],
    ['الأجهزة النشطة اليوم', stats.activeToday],
    ['الأجهزة النشطة خلال آخر 7 أيام', stats.active7Days],
    ['الأجهزة النشطة خلال آخر 30 يومًا', stats.active30Days],
    ['تثبيتات جديدة خلال آخر 7 أيام', stats.installs7Days],
    ['تثبيتات جديدة خلال آخر 30 يومًا', stats.installs30Days],
    ['إجمالي مرات الفتح', stats.totalOpens],
    ['إجمالي مرات الفتح الأول', stats.firstOpens],
    ['إجمالي الأحداث المسجلة', stats.events],
    ['تنزيلات ملفات APK من إصدارات GitHub', getLatestDownloadCount_()]
  ];
  dash.getRange(1, 1, 1, 2).setValues([['إحصائيات نبراس الحق | لوحة تحكم المسؤول', 'القيمة']]);
  dash.getRange(2, 1, summary.length, 2).setValues(summary);
  dash.getRange(1, 1, 1, 2).setFontWeight('bold').setBackground('#173b35').setFontColor('#ffffff').setFontSize(13);
  dash.getRange(2, 1, summary.length, 1).setFontWeight('bold');
  dash.getRange(2, 2, summary.length, 1).setHorizontalAlignment('center').setNumberFormat('#,##0');

  const dailyStart = 16;
  dash.getRange(dailyStart, 1, 1, 5)
    .setValues([['النشاط اليومي', 'إجمالي الأحداث', 'الأجهزة النشطة الفريدة', 'التثبيتات الجديدة', 'مرات فتح التطبيق']])
    .setFontWeight('bold').setBackground('#dcebe6');
  if (stats.dailyActivity.length) {
    dash.getRange(dailyStart + 1, 1, stats.dailyActivity.length, 5).setValues(
      stats.dailyActivity.map(function (x) { return [x.date, x.events, x.activeDevices, x.firstOpens, x.opens]; })
    );
    dash.getRange(dailyStart + 1, 1, stats.dailyActivity.length, 1).setNumberFormat('yyyy-mm-dd');
  }

  const weeklyStart = dailyStart;
  dash.getRange(weeklyStart, 8, 1, 5)
    .setValues([['النشاط الأسبوعي (بداية الأسبوع)', 'الأحداث', 'الأجهزة النشطة', 'التثبيتات الجديدة', 'مرات الفتح']])
    .setFontWeight('bold').setBackground('#dcebe6');
  if (stats.weeklyActivity.length) {
    dash.getRange(weeklyStart + 1, 8, stats.weeklyActivity.length, 5).setValues(
      stats.weeklyActivity.map(function (x) { return [x.weekStarting, x.events, x.activeDevices, x.firstOpens, x.opens]; })
    );
    dash.getRange(weeklyStart + 1, 8, stats.weeklyActivity.length, 1).setNumberFormat('yyyy-mm-dd');
  }

  const monthlyStart = dailyStart;
  dash.getRange(monthlyStart, 15, 1, 5)
    .setValues([['النشاط الشهري', 'الأحداث', 'الأجهزة النشطة', 'التثبيتات الجديدة', 'مرات الفتح']])
    .setFontWeight('bold').setBackground('#dcebe6');
  if (stats.monthlyActivity.length) {
    dash.getRange(monthlyStart + 1, 15, stats.monthlyActivity.length, 5).setValues(
      stats.monthlyActivity.map(function (x) { return [x.month, x.events, x.activeDevices, x.firstOpens, x.opens]; })
    );
  }

  const versionStart = dailyStart + Math.max(stats.dailyActivity.length, stats.weeklyActivity.length, stats.monthlyActivity.length, 1) + 3;
  dash.getRange(versionStart, 1, 1, 2).setValues([['إصدار التطبيق', 'عدد الأحداث']])
    .setFontWeight('bold').setBackground('#dcebe6');
  if (stats.versions.length) {
    dash.getRange(versionStart + 1, 1, stats.versions.length, 2)
      .setValues(stats.versions.map(function (x) { return [x.version, x.events]; }));
  }

  const chartStart = versionStart + Math.max(stats.versions.length, 1) + 3;
  if (stats.dailyActivity.length) {
    const dailyRange = dash.getRange(dailyStart, 1, stats.dailyActivity.length + 1, 3);
    dash.insertChart(dash.newChart().setChartType(Charts.ChartType.LINE).addRange(dailyRange)
      .setNumHeaders(1).setPosition(chartStart, 1, 0, 0)
      .setOption('title', 'النشاط اليومي والأجهزة النشطة')
      .setOption('legend', { position: 'bottom' }).build());
  }
  if (stats.monthlyActivity.length) {
    const monthlyRange = dash.getRange(monthlyStart, 15, stats.monthlyActivity.length + 1, 3);
    dash.insertChart(dash.newChart().setChartType(Charts.ChartType.COLUMN).addRange(monthlyRange)
      .setNumHeaders(1).setPosition(chartStart, 9, 0, 0)
      .setOption('title', 'نمو النشاط الشهري')
      .setOption('legend', { position: 'bottom' }).build());
  }

  const deviceStart = chartStart + 20;
  dash.getRange(deviceStart, 1, 1, 6)
    .setValues([['معرّف التثبيت', 'آخر نشاط', 'آخر حدث', 'إصدار التطبيق', 'المنصة', 'Android SDK']])
    .setFontWeight('bold').setBackground('#dcebe6');
  if (stats.devices.length) {
    dash.getRange(deviceStart + 1, 1, stats.devices.length, 6).setValues(
      stats.devices.map(function (d) { return [d.installId, d.lastActivity, d.lastEvent, d.version, d.platform, d.sdk]; })
    );
    dash.getRange(deviceStart + 1, 2, stats.devices.length, 1).setNumberFormat('yyyy-mm-dd hh:mm:ss');
  }

  dash.setFrozenRows(1);
  dash.autoResizeColumns(1, 20);
  dash.setRightToLeft(true);
  return 'تم تحديث لوحة تحكم نبراس الحق';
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

/** Optional: run once to refresh the Dashboard automatically every five minutes. */
function createDashboardRefreshTrigger() {
  const exists = ScriptApp.getProjectTriggers().some(function (t) {
    return t.getHandlerFunction() === 'setupDashboard';
  });
  if (!exists) {
    ScriptApp.newTrigger('setupDashboard').timeBased().everyMinutes(5).create();
  }
}

function json_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
