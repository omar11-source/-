(function () {
  if (window.NibrasAndroid) return;
  const isIOS = /iPad|iPhone|iPod/.test(navigator.userAgent);
  const isIOSChromium =
    isIOS &&
    /CriOS|Chrome|FxiOS|EdgiOS|OPiOS|DuckDuckGo/.test(navigator.userAgent);
  const isMobileSafari =
    isIOS &&
    !isIOSChromium &&
    /Safari/.test(navigator.userAgent);
  const isStandalone =
    window.navigator.standalone === true ||
    window.matchMedia("(display-mode: standalone)").matches;
  let installPrompt = null;

  if ("serviceWorker" in navigator) {
    window.addEventListener("load", function () {
      navigator.serviceWorker.register("./sw.js").catch(function () {});
    });
  }

  window.addEventListener("beforeinstallprompt", function (event) {
    event.preventDefault();
    installPrompt = event;
  });

  function createBanner() {
    if (document.getElementById("nibrasPwaBanner")) return;
    const banner = document.createElement("aside");
    banner.id = "nibrasPwaBanner";
    banner.style.cssText = "position:fixed;z-index:100000;left:12px;right:12px;bottom:12px;padding:12px 14px;border-radius:16px;background:#102d28;color:#fff;box-shadow:0 10px 35px #0007;font-family:Tahoma,Arial,sans-serif";
    banner.innerHTML =
      '<div id="nibrasPwaText" style="font-size:14px;line-height:1.5"></div>' +
      '<div style="display:flex;gap:8px;margin-top:10px">' +
      '<button id="nibrasPwaAction" type="button" style="border:0;border-radius:10px;padding:9px 12px;font-weight:700">تثبيت</button>' +
      '<button id="nibrasPwaClose" type="button" style="border:1px solid #ffffff55;border-radius:10px;padding:9px 12px;background:transparent;color:#fff">إغلاق</button>' +
      '</div>';
    document.body.appendChild(banner);

    const text = document.getElementById("nibrasPwaText");
    const action = document.getElementById("nibrasPwaAction");

    if (isIOS && !isStandalone) {
      if (isIOSChromium) {
        text.textContent = "فتحت نبراس من Chrome. افتح الرابط في Safari ثم اختر «مشاركة» ← «إضافة إلى الشاشة الرئيسية».";
        action.textContent = "نسخ الرابط";
      } else if (isMobileSafari) {
        text.textContent = "للتثبيت اختر «مشاركة» في Safari ثم «إضافة إلى الشاشة الرئيسية».";
        action.textContent = "تثبيت";
      } else {
        text.textContent = "للتثبيت افتح هذا الرابط في Safari واختر «مشاركة» ← «إضافة إلى الشاشة الرئيسية».";
        action.textContent = "نسخ الرابط";
      }
    } else if (installPrompt) {
      text.textContent = "ثبّت نبراس الحق لتشغيله كتطبيق سريع يعمل دون إنترنت.";
    } else {
      text.textContent = "تحتاج الإشعارات إلى إذن المتصفح. يقيّد نظام iPhone التنبيهات الدقيقة في الخلفية.";
      action.textContent = "السماح بالإشعارات";
    }

    action.onclick = async function () {
      if (isIOS && !isStandalone) {
        if (isIOSChromium) {
          try {
            await navigator.clipboard.writeText(location.href);
            text.textContent = "نُسخ الرابط. افتح Safari وألصقه ثم اختر «مشاركة» ← «إضافة إلى الشاشة الرئيسية».";
          } catch (_) {
            text.textContent = "انسخ العنوان من شريط المتصفح وافتح Safari ثم اختر «مشاركة» ← «إضافة إلى الشاشة الرئيسية».";
          }
          return;
        }
        if (isMobileSafari && navigator.share) {
          try {
            await navigator.share({ title: "نبراس الحق", url: location.href });
          } catch (_) {}
          return;
        }
        try {
          await navigator.clipboard.writeText(location.href);
          text.textContent = "نُسخ الرابط. افتح Safari.";
        } catch (_) {
          text.textContent = "انسخ عنوان المتصفح وافتحه في Safari.";
        }
        return;
      }
      if (installPrompt) {
        installPrompt.prompt();
        await installPrompt.userChoice;
        installPrompt = null;
        banner.remove();
        return;
      }
      if ("Notification" in window) {
        const permission = await Notification.requestPermission();
        text.textContent = permission === "granted"
          ? "الإشعارات مسموحة. يعتمد عملها في الخلفية على المتصفح ووضع توفير الطاقة."
          : "الإشعارات غير مسموحة. فعّلها من إعدادات المتصفح.";
      }
    };

    document.getElementById("nibrasPwaClose").onclick = function () {
      banner.remove();
    };
  }

  window.addEventListener("load", function () {
    setTimeout(createBanner, 1000);
  });

  document.addEventListener("visibilitychange", function () {
    if (!document.hidden && "Notification" in window && Notification.permission === "granted") {
      return;
    }
  });
})();
