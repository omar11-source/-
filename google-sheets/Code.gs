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

function onOpen() {
  SpreadsheetApp.getUi()
    .createMenu('نبراس الحق')
    .addItem('تحديث لوحة التحكم', 'setupDashboard')
    .addItem('تسجيل تنزيلات APK', 'recordGitHubDownloadSnapshot')
    .addToUi();
}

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
    try { setupDashboard(); } catch (_) {}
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

  const firstSeen = {}, latest = {}, perInstall = {}, daily = {}, weekly = {}, monthly = {}, versions = {};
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
    if (eventName === 'app_open' || eventName === 'open') {
      totalOpens++;
      if (id) perInstall[id] = (perInstall[id] || 0) + 1;
    }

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
      version: latest[id].version, platform: latest[id].platform, sdk: latest[id].sdk,
      firstActivity: firstSeen[id] || null,
      openCount: perInstall[id] || 0
    };
  }).sort(function (a, b) { return b.lastActivity - a.lastActivity; }).slice(0, 200);
  return result;
}

/** Run once to create/update the Google Sheets dashboard. Existing Events and Downloads data are retained. */
function setupDashboard() {
  getOrCreateEventsSheet_();
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  const dash = ss.getSheetByName(NIBRAS_DASHBOARD_SHEET) || ss.insertSheet(NIBRAS_DASHBOARD_SHEET);
  const stats = calculateStats_();

  dash.getCharts().forEach(function (chart) { dash.removeChart(chart); });
  dash.clear();
  dash.setRightToLeft(true);
  dash.setFrozenRows(7);

  dash.getRange(1, 1, 1, 12).merge()
    .setValue('لوحة تحكم نبراس الحق')
    .setBackground('#173B35')
    .setFontColor('#FFFFFF')
    .setFontSize(20).setFontWeight('bold')
    .setHorizontalAlignment('right').setVerticalAlignment('middle');
  dash.setRowHeight(1, 42);

  dash.getRange(2, 1, 1, 12).merge()
    .setValue('تحديث مباشر — إحصاءات التثبيت والاستخدام')
    .setBackground('#EAF3F0').setFontColor('#173B35')
    .setFontSize(11).setHorizontalAlignment('right');

  const kpis = [
    ['التثبيتات الفريدة', stats.uniqueInstalls],
    ['الفتحات الكلية', stats.totalOpens],
    ['نشط اليوم', stats.activeToday],
    ['نشط آخر 7 أيام', stats.active7Days],
    ['نشط آخر 30 يومًا', stats.active30Days],
    ['تنزيلات APK', getLatestDownloadCount_()]
  ];

  kpis.forEach(function (kpi, i) {
    const col = i * 2 + 1;
    dash.getRange(4, col, 1, 2).merge()
      .setValue(kpi[0])
      .setBackground('#C9A95B')
      .setFontColor('#173B35')
      .setFontWeight('bold').setHorizontalAlignment('center');
    dash.getRange(5, col, 1, 2).merge()
      .setValue(kpi[1])
      .setBackground('#F7F5EE')
      .setFontColor('#173B35')
      .setFontSize(18).setFontWeight('bold')
      .setHorizontalAlignment('center').setNumberFormat('#,##0');
  });

  dash.getRange(7, 1, 1, 8)
    .setValues([['جدول المثبتين الفرديين']])
    .merge()
    .setBackground('#173B35')
    .setFontColor('#FFFFFF')
    .setFontSize(13)
    .setFontWeight('bold')
    .setHorizontalAlignment('right');

  const headers = ['معرّف التثبيت الفردي', 'تاريخ التثبيت', 'آخر نشاط', 'عدد مرات الفتح', 'آخر حدث', 'إصدار التطبيق', 'المنصة', 'Android SDK'];
  dash.getRange(8, 1, 1, headers.length)
    .setValues([headers])
    .setBackground('#E4EFEA')
    .setFontColor('#173B35')
    .setFontWeight('bold')
    .setHorizontalAlignment('center');

  if (stats.devices.length) {
    const eventSheet = getOrCreateEventsSheet_();
    const rows = stats.devices.map(function (d) {
      let firstActivity = d.firstActivity;
      if (!firstActivity) {
        const found = eventSheet.createTextFinder(d.installId).findAll();
        for (let i = 0; i < found.length; i++) {
          const row = found[i].getRow();
          const eventName = eventSheet.getRange(row, 2).getValue();
          if (eventName === 'first_open') {
            firstActivity = eventSheet.getRange(row, 1).getValue();
            break;
          }
        }
      }
      return [d.installId, firstActivity || '', d.lastActivity, d.openCount, d.lastEvent, d.version, d.platform, d.sdk];
    });

    dash.getRange(9, 1, rows.length, headers.length).setValues(rows);
    dash.getRange(9, 2, rows.length, 2).setNumberFormat('yyyy-mm-dd hh:mm:ss');
    dash.getRange(9, 4, rows.length, 1).setNumberFormat('#,##0');
  } else {
    dash.getRange(9, 1, 1, headers.length).merge()
      .setValue('لا توجد بيانات تثبيت بعد')
      .setFontColor('#777777')
      .setHorizontalAlignment('center');
  }

  dash.setColumnWidth(1, 220);
  for (let col = 2; col <= 8; col++) dash.setColumnWidth(col, 150);
  for (let col = 9; col <= 12; col++) dash.setColumnWidth(col, 20);
  dash.setRowHeight(7, 28);
  dash.setRowHeight(8, 30);
  dash.autoResizeRows(1, dash.getMaxRows());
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

function json_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
