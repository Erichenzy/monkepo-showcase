"use strict";

const $ = id => document.getElementById(id);
const canvas = document.querySelector("canvas");
const offsets = { UP: [0, -1], LEFT: [-1, 0], DOWN: [0, 1], RIGHT: [1, 0] };
const keys = {
  ArrowUp: "UP", ArrowLeft: "LEFT", ArrowDown: "DOWN", ArrowRight: "RIGHT",
  KeyW: "UP", KeyA: "LEFT", KeyS: "DOWN", KeyD: "RIGHT"
};
const sessionKey = "monkepo-demo";
let session = JSON.parse(sessionStorage.getItem(sessionKey));
let world, saved, preview;
let busy = true, registering = true, syncing = false, requests = 0, offline = false;
const pending = [];

async function api(path, method = "GET", data) {
  const headers = {};
  if (session) headers.Authorization = "Bearer " + session.token;
  if (data) headers["Content-Type"] = "application/json";
  const reply = await fetch("/api/" + path, {
    method, headers, body: JSON.stringify(data), signal: AbortSignal.timeout(10000)
  });
  if (reply.status === 204) return;
  const result = await reply.json();
  if (!reply.ok) {
    const error = new Error(result.error || "服务器暂时不可用");
    error.status = reply.status;
    throw error;
  }
  return result;
}

function render() {
  const playing = Boolean(session && saved);
  $("account").hidden = playing;
  $("game").hidden = !playing;
  $("logout").hidden = !session;
  $("user").textContent = session?.username || "";
  const locked = busy || syncing;
  for (const id of ["read", "logout", "submit", "switch"]) $(id).disabled = locked;
  $("reset").disabled = locked || offline;
  const position = preview || world?.start;
  const arrived = position && position.x === world.goal.x && position.y === world.goal.y;
  const status = busy ? "连接中…" : offline ? "等待重连" : !playing ? "地图预览"
    : syncing ? "正在保存…" : saved.finished ? "已到达终点" : "已保存";
  $("status").textContent = status;
  $("status").classList.toggle("busy", locked || offline);
  $("hint").textContent = playing && saved.finished ? "成功穿过树林！可以重新出发。"
    : syncing ? "可以继续移动，系统会自动合并后续按键。" : "带小狐狸穿过树林，到达右上角。";
  $("steps").textContent = saved?.steps || 0;
  $("version").textContent = saved ? "v" + saved.version : "–";
  $("writes").textContent = requests;
  for (const button of document.querySelectorAll("[data-dir]")) {
    button.disabled = busy || offline || !playing || arrived;
  }
  if (world) {
    $("coords").textContent = "(" + position.x + ", " + position.y + ")";
    window.drawMap(canvas, world, position, arrived);
  }
}

function loginMode(create) {
  registering = create;
  $("submit").textContent = create ? "注册并出发" : "登录并继续";
  $("switch").textContent = create ? "已有账号，去登录" : "新玩家，去注册";
  $("password").autocomplete = create ? "new-password" : "current-password";
  $("notice").textContent = "";
}

function clearSession() {
  sessionStorage.removeItem(sessionKey);
  session = saved = preview = null;
  requests = 0;
  offline = false;
  loginMode(false);
}

async function loadSave() {
  try {
    saved = await api("save");
  } catch (error) {
    if (error.status !== 404) throw error;
    saved = await api("save", "PUT", { version: 0 });
  }
  preview = saved.position;
  offline = false;
}

// A lost response can mean the transaction committed. Read back before accepting more input.
async function recover(error) {
  pending.length = 0;
  preview = saved?.position;
  if (error.status !== 401 && saved) {
    try {
      await loadSave();
      $("notice").textContent = "已重新读取服务器进度，请从当前位置继续。";
      return;
    } catch (reloadError) {
      error = reloadError;
    }
  }
  if (error.status === 401 || !saved) {
    clearSession();
    $("notice").textContent = error.status === 401 ? "登录已失效，请重新登录。" : "读取失败，请重新登录。";
  } else {
    offline = true;
    $("notice").textContent = "连接中断，请联网后读取最新存档。";
  }
}

async function flush() {
  if (syncing) return;
  syncing = true;
  try {
    while (pending.length) {
      const directions = pending.splice(0, world.maxBatch);
      requests++;
      render();
      const reply = await api("moves", "POST", { version: saved.version, directions });
      if ($("delay").checked) await new Promise(resolve => setTimeout(resolve, 600));
      saved = reply;
      // The preview already includes the inputs queued during this round trip.
      if (!pending.length) preview = saved.position;
    }
  } catch (error) {
    busy = true;
    await recover(error);
  } finally {
    busy = syncing = false;
    render();
  }
}

function move(direction) {
  if (busy || offline || !saved || preview.x === world.goal.x && preview.y === world.goal.y) return;
  if (pending.length >= 4 * world.maxBatch) {
    $("notice").textContent = "等待服务器确认后再移动。";
    return;
  }
  const [dx, dy] = offsets[direction];
  const next = { x: preview.x + dx, y: preview.y + dy };
  const cell = world.rows[next.y]?.[next.x];
  if (!cell || cell === "#") {
    $("notice").textContent = "这边走不通，试试其他方向。";
    return;
  }
  $("notice").textContent = "";
  preview = next;
  pending.push(direction);
  render();
  flush();
}

document.addEventListener("keydown", event => {
  if (!saved || event.altKey || event.ctrlKey || event.metaKey || !Object.hasOwn(keys, event.code)) return;
  event.preventDefault();
  move(keys[event.code]);
});
for (const button of document.querySelectorAll("[data-dir]")) {
  button.onclick = () => move(button.dataset.dir);
}

$("switch").onclick = () => loginMode(!registering);
document.querySelector("form").onsubmit = async event => {
  event.preventDefault();
  if (busy) return;
  busy = true;
  render();
  $("notice").textContent = "";
  try {
    const body = { username: $("name").value, password: $("password").value };
    if (registering) {
      await api("auth/register", "POST", body);
      loginMode(false);
    }
    session = await api("auth/login", "POST", body);
    $("password").value = "";
    sessionStorage.setItem(sessionKey, JSON.stringify(session));
    await loadSave();
  } catch (error) {
    if (session) await recover(error);
    else $("notice").textContent = error.status ? error.message : "无法连接，请稍后重试。";
  } finally {
    busy = false;
    render();
  }
};

$("logout").onclick = async () => {
  busy = true;
  render();
  try {
    await api("auth/logout", "POST");
    clearSession();
  } catch (error) {
    clearSession();
    $("notice").textContent = "本地会话已清除，服务端退出未确认。";
  } finally {
    busy = false;
    render();
  }
};

async function refresh(reset) {
  if (busy || syncing) return;
  if (reset && !confirm("回到起点并清零步数？")) return;
  busy = true;
  $("notice").textContent = "";
  render();
  try {
    if (reset) {
      saved = await api("save", "PUT", {version: saved.version});
      preview = saved.position;
      requests = 0;
    } else {
      await loadSave();
    }
  } catch (error) {
    await recover(error);
  } finally {
    busy = false;
    render();
  }
}
$("reset").onclick = () => refresh(true);
$("read").onclick = () => refresh(false);

async function start() {
  render();
  try {
    world = await api("world");
    if (session) await loadSave();
  } catch (error) {
    if (!world) {
      $("status").textContent = "地图未加载";
      $("notice").textContent = "服务连接失败，请刷新页面。";
      return;
    }
    await recover(error);
  }
  busy = false;
  render();
}
start();
