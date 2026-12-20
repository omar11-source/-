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
      window.NibrasAndroid.requestExactAlarmPermission();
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
