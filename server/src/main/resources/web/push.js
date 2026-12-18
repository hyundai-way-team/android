// '도착 알림 받기'(웹 푸시) — 브라우저가 지원하고 서버가 키(/api/push/key)를 줄 때만 보인다.
// 페이지를 열 때 서비스 워커(/sw.js)를 /p/ 범위로 미리 등록해 두고, 버튼을 누르면 그 자리에서 바로 권한 → 구독 → 이 링크에 등록한다
// (Apple·Firefox 는 사용자가 누른 동작 안에서 구독해야 받는다). 알림은 곧 도착 · 도착 · 도착 시간 변경 때 서버가 보낸다.
// iPhone 은 홈 화면에 추가한 웹 앱에서만 웹 푸시가 돼서 보통은 버튼이 숨는다 — iPhone 동승자는 App Clip 이 맡는다.

let token = "";
let key = null; // 서버 공개 키(base64url)
let registration = null;
let status = "hidden"; // hidden · ready · busy · on · blocked · failed
const listeners = new Set();

const supported = () => "serviceWorker" in navigator && "PushManager" in window && "Notification" in window && window.isSecureContext;
const doneKey = () => `way:${token}:push`;

function set(next) {
  status = next;
  for (const listen of listeners) listen(status);
}

function keyBytes(text) {
  const b64 = (text + "=".repeat((4 - (text.length % 4)) % 4)).replace(/-/g, "+").replace(/_/g, "/");
  return Uint8Array.from(atob(b64), (c) => c.charCodeAt(0));
}

function sameKey(buffer, text) {
  if (!buffer) return false;
  const a = new Uint8Array(buffer);
  const b = keyBytes(text);
  return a.length === b.length && a.every((v, i) => v === b[i]);
}

async function register(subscription) {
  const res = await fetch(`/api/p/${encodeURIComponent(token)}/push`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(subscription.toJSON()),
  });
  if (!res.ok) {
    const error = new Error(`${res.status}`);
    error.status = res.status;
    throw error;
  }
}

function activated(reg) {
  if (reg.active) return Promise.resolve(reg);
  const worker = reg.installing ?? reg.waiting;
  return new Promise((resolve) => {
    worker?.addEventListener("statechange", () => {
      if (worker.state === "activated") resolve(reg);
    });
  });
}

/** 픽업 화면을 열 때 한 번. 이 링크로 이미 켜 두었으면(새로고침·서버 재시작) 묻지 않고 다시 등록한다. */
export async function initPush(linkToken) {
  token = linkToken;
  if (!supported() || Notification.permission === "denied") return;
  try {
    const res = await fetch("/api/push/key");
    if (!res.ok) return; // 알림을 끈 서버
    key = (await res.json()).publicKey;
    registration = await activated(await navigator.serviceWorker.register("/sw.js", { scope: "/p/" }));
    const existing = await registration.pushManager.getSubscription();
    if (existing && Notification.permission === "granted" && localStorage.getItem(doneKey()) === "1" && sameKey(existing.options.applicationServerKey, key)) {
      await register(existing);
      set("on");
    } else {
      set("ready");
    }
  } catch (e) {
    set(e.status === 410 || e.status === 404 ? "hidden" : "ready");
  }
}

async function enable() {
  if (!registration || status === "busy") return;
  set("busy");
  try {
    const permission = await Notification.requestPermission();
    if (permission !== "granted") {
      set(permission === "denied" ? "blocked" : "ready");
      return;
    }
    let subscription = await registration.pushManager.getSubscription();
    // 서버 키가 바뀌었으면 예전 구독은 버린다
    if (subscription && !sameKey(subscription.options.applicationServerKey, key)) {
      await subscription.unsubscribe();
      subscription = null;
    }
    subscription ??= await registration.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: keyBytes(key) });
    await register(subscription);
    localStorage.setItem(doneKey(), "1");
    set("on");
  } catch (e) {
    set(e.status === 410 || e.status === 404 ? "hidden" : "failed");
  }
}

/** 아래 시트 안 버튼(P-03 · P-04). 화면마다 새로 만들고 화면이 바뀌면 destroy. */
export function pushControl(h) {
  const button = h("button", { class: "btn outline-primary", type: "button" }, "도착 알림 받기");
  const note = h("p", { class: "push-note", role: "status", "aria-live": "polite" });
  const el = h("div", { class: "push-offer" }, button, note);
  button.addEventListener("click", enable);

  function paint(s) {
    el.hidden = s === "hidden";
    button.hidden = s === "on" || s === "blocked";
    button.disabled = s === "busy";
    const text = {
      on: "차량이 곧 도착할 때, 도착했을 때, 도착 시간이 바뀌었을 때 알려 드려요.",
      blocked: "브라우저에서 알림이 꺼져 있어요. 설정에서 켤 수 있어요.",
      failed: "알림을 켜지 못했어요. 다시 눌러 주세요.",
    }[s];
    note.textContent = text ?? "";
    note.hidden = !text;
  }

  paint(status);
  listeners.add(paint);
  return { el, destroy: () => listeners.delete(paint) };
}
