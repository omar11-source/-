(function () {
  if (!("serviceWorker" in navigator)) return;
  window.addEventListener("load", function () {
    navigator.serviceWorker.register("./sw.js").catch(function () {});
  });
  const standalone = window.navigator.standalone === true ||
    window.matchMedia("(display-mode: standalone)").matches;
  if (standalone) return;
  let promptEvent = null;
  let button;
  function showButton() {
    if (button || !document.body) return;
    button = document.createElement("button");
    button.type = "button";
    button.textContent = "تثبيت نبراس";
    button.style.cssText = "position:fixed;bottom:16px;inset-inline-start:12px;z-index:9999;background:#102d28;color:white;border:1px solid #d7b875;border-radius:12px;padding:10px 14px;font:inherit;cursor:pointer";
    button.onclick = async function () {
      if (promptEvent) {
        const event = promptEvent;
        promptEvent = null;
        await event.prompt();
        await event.userChoice;
        button.remove();
      } else {
        alert("لتثبيت نبراس على iPhone، افتح الصفحة في Safari ثم اختر مشاركة ← إضافة إلى الشاشة الرئيسية.");
      }
    };
    document.body.appendChild(button);
  }
  window.addEventListener("beforeinstallprompt", function (event) {
    event.preventDefault();
    promptEvent = event;
    showButton();
  });
  window.addEventListener("appinstalled", function () {
    if (button) button.remove();
  });
  const ios = /iPad|iPhone|iPod/.test(navigator.userAgent) ||
    (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
  if (ios) window.addEventListener("load", showButton);
})();
