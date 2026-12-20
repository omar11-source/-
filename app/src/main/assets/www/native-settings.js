(function () {
  if (!window.NibrasBridge) return;
  let timer;
  function sync() {
    try {
      const cfg = JSON.parse(localStorage.getItem('nibras_adhan_cfg') || '{}');
      const names = ['الفجر','الظهر','العصر','المغرب','العشاء'];
      const indexes = [1,3,4,5,6];
      const events = [];
      const now = new Date();
      for (let day = 0; day < 8; day++) {
        const date = new Date(now.getFullYear(), now.getMonth(), now.getDate() + day, 12);
        const key = date.getFullYear() + '-' + String(date.getMonth()+1).padStart(2,'0') + '-' + String(date.getDate()).padStart(2,'0');
        const row = rowForDate(key);
        names.forEach((name, i) => {
          const time = String(row[indexes[i]] || '').split(':').map(Number);
          if (time.length !== 2 || !time.every(Number.isFinite)) return;
          const at = Date.UTC(date.getFullYear(), date.getMonth(), date.getDate(), time[0], time[1]) - tzVal(date) * 3600000;
          events.push({at, name, play:cfg.on !== false && (!cfg.p || cfg.p[name] !== 0), notify:!!cfg.notif,
            volume:Number.isFinite(+cfg.vol) ? Math.max(0, Math.min(1, +cfg.vol)) : 0.8});
        });
      }
      window.NibrasBridge.syncSettings(JSON.stringify({events}));
    } catch (e) { console.warn('تعذر تحديث تذكيرات الصلاة', e); }
  }
  function queue() { clearTimeout(timer); timer = setTimeout(sync, 500); }
  window.onNibrasNotificationPermission = function (granted) {
    if (window.__setNibrasNotification) window.__setNibrasNotification(granted);
    const status = document.getElementById('permissionStatus');
    if (status) status.textContent = granted ? 'الإشعارات مفعلة' : 'الإشعارات غير مسموحة';
    const dialog = document.getElementById('permissionBox');
    if (granted) {
      try { localStorage.setItem('nibras_permission_prompted','1'); } catch (e) {}
      if (dialog && dialog.open) dialog.close();
      // Android completes the first-run permission flow in MainActivity.
    }
    queue();
  };
  document.addEventListener('change', queue, true);
  document.addEventListener('click', queue, true);
  document.addEventListener('visibilitychange', () => { if (!document.hidden) queue(); });
  window.addEventListener('load', sync);
  setInterval(sync, 300000);
  sync();
})();

(function () {
  const verseExplanation = document.getElementById('dedicationDialogAyahRu');
  if (!verseExplanation) return;
  verseExplanation.hidden = true;
  verseExplanation.style.display = 'none';
  function clearExplanation() {
    if (verseExplanation.textContent) verseExplanation.textContent = '';
  }
  clearExplanation();
  new MutationObserver(clearExplanation).observe(verseExplanation, {
    childList: true, characterData: true, subtree: true
  });
})();

// Format visible times without changing the 24-hour values used for calculations.
window.t12 = function (time) {
  if (!time) return '';
  const [hour, minute] = time.split(':').map(Number);
  if (!Number.isFinite(hour) || !Number.isFinite(minute)) return '';
  return (hour % 12 || 12) + ':' + String(minute).padStart(2, '0') + (hour < 12 ? ' ص' : ' م');
};
for (const render of [window.renderHome, window.renderPrayer, window.renderChecks]) {
  if (typeof render === 'function') { try { render(); } catch (_) {} }
}
(function () {
  const section = document.querySelector('#adhkar .grid');
  if (!section) return;
  const native = !!window.NibrasBridge;
  const key = 'nibras_dhikr_audio_enabled';
  const card = document.createElement('div');
  card.className = 'card span-12';
  card.innerHTML = '<h3>التذكير الصوتي للأذكار</h3>' +
    '<p class="muted">صوت الباقيات الصالحات للتذكير العام بذكر الله.</p>' +
    '<p>تذكير كل 3 ساعات حسب توقيت الجهاز</p>' +
    '<div class="actions"><button type="button" class="btn" id="dhikrAudioToggle"></button>' +
    '<button type="button" class="btn" id="dhikrAudioTest">تجربة الصوت</button></div>' +
    '<p class="muted" id="dhikrAudioNote" role="status"></p>';
  section.prepend(card);
  const toggle = card.querySelector('#dhikrAudioToggle');
  const test = card.querySelector('#dhikrAudioTest');
  const note = card.querySelector('#dhikrAudioNote');
  const audio = new Audio('./dhikr-baqiyat.m4a');
  let enabled = false;
  try { enabled = native ? NibrasBridge.isDhikrAudioEnabled() : localStorage.getItem(key) === '1'; } catch (_) {}
  function render() {
    toggle.textContent = enabled ? 'إيقاف التذكير الصوتي' : 'تفعيل التذكير الصوتي';
    toggle.setAttribute('aria-pressed', String(enabled));
    note.textContent = native ? 'قد تتأخر التذكيرات حسب إعدادات أندرويد.' : 'يعمل الصوت في المتصفح أثناء فتح الصفحة، وقد يتطلب السماح بتشغيل الصوت.';
  }
  function play() {
    audio.currentTime = 0;
    audio.play().catch(() => { note.textContent = 'تعذر تشغيل الصوت. اضغط تجربة الصوت للسماح به.'; });
  }
  toggle.onclick = () => {
    enabled = !enabled;
    try {
      if (native) NibrasBridge.setDhikrAudioEnabled(enabled);
      else localStorage.setItem(key, enabled ? '1' : '0');
    } catch (_) {}
    if (!enabled) audio.pause();
    render();
  };
  test.onclick = () => {
    if (!audio.paused) { audio.pause(); test.textContent = 'تجربة الصوت'; }
    else { play(); test.textContent = 'إيقاف التجربة'; }
  };
  audio.addEventListener('ended', () => { test.textContent = 'تجربة الصوت'; });
  if (!native) {
    const times = Array.from({length:8}, (_, i) => [i * 3, 0]);
    function check() {
      if (!enabled || document.hidden) return;
      const d = new Date();
      const day = [d.getFullYear(), d.getMonth()+1, d.getDate()].join('-');
      times.forEach(([h,m], i) => {
        const stamp = 'nibras_dhikr_audio_' + i;
        if (d.getHours() === h && d.getMinutes() === m) {
          try {
            if (localStorage.getItem(stamp) === day) return;
            localStorage.setItem(stamp, day);
          } catch (_) { return; }
          play();
        }
      });
    }
    setInterval(check, 15000);
    document.addEventListener('visibilitychange', check);
    check();
  }
  render();
})();
