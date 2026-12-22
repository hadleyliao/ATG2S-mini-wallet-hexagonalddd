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
    return res.ok;
  } catch (err) {
    renderResponse(method, path, "ERR", {
      error: "無法連線至後端 API，請確認 Spring Boot 是否已啟動（預設 http://localhost:8080）",
      detail: err.message
    });
    return false;
  }
}

/**
 * 清空指定欄位。
 * 只在請求成功（2xx）後呼叫：欄位變空＝「已送出且成功」的明確信號，
 * 使用者不必猜自己有沒有按到按鈕，也就不會重複送出。
 * 失敗時刻意保留原本填的值，方便修正後重送。
 * 僅用於會改變資料的操作（建立、扣款、入帳、凍結）；唯讀的查詢不清。
 */
function clearFields(...ids) {
  ids.forEach((id) => {
    document.getElementById(id).value = "";
  });
}

/**
 * 請求進行中停用按鈕，結束後恢復。
 * 清空欄位只能避免「以為沒送出」，擋不住連點兩下——
 * 第二下會在第一個請求還在飛的時候就發出，那時欄位都還沒清。
 */
async function withBusy(button, task) {
  button.disabled = true;
  try {
    return await task();
  } finally {
    button.disabled = false;
  }
}

async function createWallet(button) {
  const payload = {
    walletId: document.getElementById("createWalletId").value.trim(),
    currency: document.getElementById("createCurrency").value.trim(),
    initialBalance: Number(document.getElementById("createBalance").value)
  };
  const ok = await withBusy(button, () => callApi("POST", "/api/wallets", payload));
  if (ok) {
    clearFields("createWalletId", "createCurrency", "createBalance");
  }
}

async function sendTx(button, action) {
  const walletId = encodeURIComponent(document.getElementById("txWalletId").value.trim());
  const payload = {
    currency: document.getElementById("txCurrency").value.trim(),
    amount: Number(document.getElementById("txAmount").value)
  };
  const ok = await withBusy(button, () => callApi("POST", `/api/wallets/${walletId}/${action}`, payload));
  if (ok) {
    clearFields("txWalletId", "txCurrency", "txAmount");
  }
}

/**
 * 查詢是唯讀的，**成功後刻意不清空欄位**：
 * 重複查詢無害，而且「查詢 → 看狀態 → 凍結」是常見流程，
 * 清掉編號會讓使用者得重打一次。清空只用在會改變資料的操作上。
 */
async function getWallet(button) {
  const walletId = encodeURIComponent(document.getElementById("actionWalletId").value.trim());
  await withBusy(button, () => callApi("GET", `/api/wallets/${walletId}`));
}

async function freezeWallet(button) {
  const walletId = encodeURIComponent(document.getElementById("actionWalletId").value.trim());
  const ok = await withBusy(button, () => callApi("POST", `/api/wallets/${walletId}/freeze`));
  if (ok) {
    clearFields("actionWalletId");
  }
}

function bindEvents() {
  const bind = (id, handler) => {
    const button = document.getElementById(id);
    button.addEventListener("click", () => handler(button));
  };

  bind("btnCreateWallet", createWallet);
  bind("btnDebit", (button) => sendTx(button, "debit"));
  bind("btnCredit", (button) => sendTx(button, "credit"));
  bind("btnGetWallet", getWallet);
  bind("btnFreezeWallet", freezeWallet);
}

document.addEventListener("DOMContentLoaded", bindEvents);
