// WAY 동승자 '도착 알림'(웹 푸시) 서비스 워커. /sw.js 로 받아 /p/ 범위로 등록한다(web/push.js).
// 받은 알림은 늘 보여 준다 — 보이지 않는 푸시는 브라우저가 막는다(Chrome userVisibleOnly, Safari 는 권한을 거둔다).
self.addEventListener("install", () => self.skipWaiting());
self.addEventListener("activate", (event) => event.waitUntil(self.clients.claim()));

self.addEventListener("push", (event) => {
  let data = {};
  try {
    data = event.data ? event.data.json() : {};
  } catch {
    data = {};
  }
  event.waitUntil(
    self.registration.showNotification(data.title || "WAY", {
      body: data.body || "",
      // 같은 tag 라 새 알림이 앞 알림을 바꿔 쓰고, renotify 로 다시 울린다
      tag: data.tag || "way-pickup",
      renotify: true,
      lang: "ko",
      data: { url: data.url || "/" },
    }),
  );
});

// 알림을 누르면 열려 있는 픽업 화면을 앞으로, 없으면 새로 연다. 이 서버 주소만 연다.
self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const url = new URL(event.notification.data?.url || "/", self.location.origin);
  if (url.origin !== self.location.origin) return;
  event.waitUntil(
    (async () => {
      const windows = await self.clients.matchAll({ type: "window", includeUncontrolled: true });
      const open = windows.find((w) => new URL(w.url).pathname === url.pathname);
      if (open) return open.focus();
      return self.clients.openWindow(url.href);
    })(),
  );
});
