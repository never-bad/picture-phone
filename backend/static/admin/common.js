/* 管理页公共脚本：token 管理、统一 API 封装、导航、toast。无外部依赖。 */

/** 统一请求封装：401 自动回登录页；非 200 抛错由调用方 toast。 */
const API = {
  token: localStorage.getItem("vtel_token") || "",

  /** 登录并持久化 token。 */
  async login(passcode) {
    const data = await this._raw("/api/admin/login", { passcode });
    this.token = data.token;
    localStorage.setItem("vtel_token", data.token);
    return data;
  },

  /** 退出登录。 */
  logout() {
    localStorage.removeItem("vtel_token");
    location.href = "index.html";
  },

  /** POST JSON 请求。 */
  async post(path, body) {
    return this._raw(path, body || {});
  },

  /** multipart 上传（kind 缺省 = avatar）。 */
  async uploadPhoto(file, kind, contactId) {
    const form = new FormData();
    form.append("file", file);
    if (kind) form.append("kind", kind);
    if (contactId != null) form.append("contactId", contactId);
    const resp = await fetch("/api/admin/upload_photo", {
      method: "POST",
      headers: { token: this.token || "" },
      body: form,
    });
    return this._unwrap(resp);
  },

  /** multipart 换图：只换图片内容，布局位置/关联保留。 */
  async replacePhoto(photoId, file) {
    const form = new FormData();
    form.append("file", file);
    form.append("photoId", photoId);
    const resp = await fetch("/api/admin/replace_photo", {
      method: "POST",
      headers: { token: this.token || "" },
      body: form,
    });
    return this._unwrap(resp);
  },

  async _raw(path, body) {
    const resp = await fetch(path, {
      method: "POST",
      headers: { "Content-Type": "application/json", token: this.token || "" },
      body: JSON.stringify(body),
    });
    return this._unwrap(resp, path);
  },

  async _unwrap(resp, path) {
    if (resp.status === 401) {
      // 登录接口的 401 = 口令错误，提示重输；其余 401 = token 失效，回登录页
      if (path && path.includes("/login")) {
        throw new Error("口令不正确，请重新输入");
      }
      this.token = "";
      localStorage.removeItem("vtel_token");
      if (!location.pathname.endsWith("index.html")) location.href = "index.html";
      throw new Error("登录已过期，请重新登录");
    }
    const json = await resp.json().catch(() => ({ code: 500, message: "网络异常" }));
    if (json.code !== 200) throw new Error(json.message || "操作失败");
    return json.data;
  },
};

/** 登录守卫：无 token 跳登录页（登录页自身跳过）。 */
function requireLogin() {
  if (!API.token) location.href = "index.html";
}

/** 渲染顶部导航，cur 为当前页标识。 */
function renderNav(cur) {
  const items = [
    ["photos.html", "照片", "photos"],
    ["contacts.html", "联系人", "contacts"],
    ["device.html", "设备", "device"],
    ["workflow.html", "工作流", "workflow"],
    ["settings.html", "设置", "settings"],
  ];
  const nav = document.querySelector("nav.admin-nav");
  nav.innerHTML = items
    .map(([href, text, key]) => `<a href="${href}" class="${key === cur ? "on" : ""}">${text}</a>`)
    .join("") + `<a href="#" id="navLogout">退出</a>`;
  document.getElementById("navLogout").onclick = (e) => { e.preventDefault(); API.logout(); };
}

/** toast 提示，3s 自动消失。 */
let toastTimer = null;
function toast(msg, ok = false) {
  const el = document.getElementById("toast");
  if (!el) return;
  el.textContent = msg;
  el.className = ok ? "ok" : "err";
  el.style.display = "block";
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { el.style.display = "none"; }, 3000);
}

/** 统一兜底：包装 async 操作，失败 toast。 */
async function tryToast(fn, okMsg) {
  try {
    const data = await fn();
    if (okMsg) toast(okMsg, true);
    return data;
  } catch (err) {
    toast(err.message || "操作失败");
    return undefined;
  }
}
