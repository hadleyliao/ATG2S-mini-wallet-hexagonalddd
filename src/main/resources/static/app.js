function getBaseUrl() {
  return document.getElementById("baseUrl").value.trim().replace(/\/+$/, "");
}

function renderResponse(method, path, status, data) {
  const meta = document.getElementById("requestMeta");
  const badge = document.getElementById("statusBadge");
  const box = document.getElementById("responseBox");

  meta.textContent = `${method} ${path}`;
  badge.textContent = `HTTP ${status}`;
  badge.className = "status-pill " + (status >= 200 && status < 300 ? "status-2xx" : "status-4xx");
  box.textContent = typeof data === "string" ? data : JSON.stringify(data, null, 2);
}

async function callApi(method, path, body = null) {
  const url = getBaseUrl() + path;
  try {
    const options = {
      method,
      headers: { "Content-Type": "application/json" }
    };
    if (body !== null) {
      options.body = JSON.stringify(body);
    }
    const res = await fetch(url, options);
    const text = await res.text();
    let parsed = text;
    try {
      parsed = text ? JSON.parse(text) : {};
    } catch (_) {
      // 保留純文字
    }
    renderResponse(method, path, res.status, parsed);
  } catch (err) {
    renderResponse(method, path, "ERR", {
      error: "無法連線至後端 API，請確認 Spring Boot 是否已啟動（預設 http://localhost:8080）",
      detail: err.message
    });
  }
}

function createWallet() {
  const payload = {
    walletId: document.getElementById("createWalletId").value.trim(),
    currency: document.getElementById("createCurrency").value.trim(),
    initialBalance: Number(document.getElementById("createBalance").value)
  };
  callApi("POST", "/api/wallets", payload);
}

function sendTx(action) {
  const walletId = encodeURIComponent(document.getElementById("txWalletId").value.trim());
  const payload = {
    currency: document.getElementById("txCurrency").value.trim(),
    amount: Number(document.getElementById("txAmount").value)
  };
  callApi("POST", `/api/wallets/${walletId}/${action}`, payload);
}

function getWallet() {
  const walletId = encodeURIComponent(document.getElementById("actionWalletId").value.trim());
  callApi("GET", `/api/wallets/${walletId}`);
}

function freezeWallet() {
  const walletId = encodeURIComponent(document.getElementById("actionWalletId").value.trim());
  callApi("POST", `/api/wallets/${walletId}/freeze`);
}

function bindEvents() {
  document.getElementById("btnCreateWallet").addEventListener("click", createWallet);
  document.getElementById("btnDebit").addEventListener("click", () => sendTx("debit"));
  document.getElementById("btnCredit").addEventListener("click", () => sendTx("credit"));
  document.getElementById("btnGetWallet").addEventListener("click", getWallet);
  document.getElementById("btnFreezeWallet").addEventListener("click", freezeWallet);
}

document.addEventListener("DOMContentLoaded", bindEvents);