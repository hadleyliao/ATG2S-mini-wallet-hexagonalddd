# 功能規格書（Requirements）

> 本專案定位：**與三層式 MVC 版（`ATGSS-mini-wallet-mvc`）做架構對照的教學／展示專案**。
> 功能範圍刻意維持最小，一切設計以「能清楚呈現六角架構與 MVC 的差異」為上限，**不做超出此目的的設計**。
> 需求以「使用者故事（User Story）＋ 驗收標準（Acceptance Criteria）」撰寫。

---

## 1. 帳務與領域核心原則
- 核心業務規則（Invariants）由領域模型（Domain Model）守護，**不依賴資料庫或 Web 框架**。
- **不提供硬刪除（Hard Delete）**：不刪除錢包，狀態變更一律透過明確業務動作（如凍結為 `FROZEN`）。
  - **這條規則的範圍是「對外的業務能力」**：服務不提供 DELETE 端點、刪除錢包不是一種可呼叫的業務動作。**不包含**測試夾具清理自己建的資料列，也不包含 DBA 層級的維運操作（例如展示前清掉驗證資料）——兩者是不同層次的事。
- **本版範圍澄清**：「Append-Only」僅指「不硬刪除錢包」。本版**不建立交易流水表（ledger）**，餘額採就地更新；交易明細若未來需要，另開新 US 與資料表設計。

---

## 2. 共通契約約定（所有 US 適用）

| 項目 | 約定 |
|---|---|
| 金額型別 | 後端一律使用精確十進位型別 `BigDecimal`；**禁止** `double` / `float` |
| 金額小數位 | 最多 **2 位**，以去除尾端零後的「有效小數位」計算（`100.500` 視為 2 位可接受，`100.005` 拒絕）；超過一律拒絕、**不**自動四捨五入，避免靜默改動帳務數字 |
| 餘額欄位 | DB 對應 `DECIMAL(19, 2)` |
| 回應的 `balance` | **一律以 2 位小數輸出**（`1000` → `1000.00`、`1099.500` → `1099.50`）。聚合根的 `BigDecimal` 運算會保留較大的 scale（`1200.00 - 100.500 = 1099.500`），故由 `web/dto/WalletResponse.from()` 以 `setScale(2, UNNECESSARY)` 固定。**格式化屬配接器責任，領域層不碰展現格式**；`UNNECESSARY` 代表不四捨五入，因「有效小數位 ≤ 2」是領域不變量，此處捨掉的永遠只是尾零 |
| 幣別 | 自由字串、**不設白名單**；入庫前正規化為 `trim()` + 大寫；比對不分大小寫；長度上限 10 |
| 時間 | `LocalDateTime`（不帶時區），與 MVC 對照版一致；JSON 以 ISO-8601 輸出 |
| 狀態 | 領域層為列舉 `ACTIVE` / `FROZEN`；對外 JSON 輸出為字串 |
| 回應欄位 | `walletId`、`currency`、`balance`、`status`、`updatedAt`（與前端測試控制台契約一致） |
| 錯誤格式 | 一律 `{"error": "<可讀訊息>"}`，由 `web/` 層集中轉譯 |

### 2.1 HTTP 狀態碼總表
| 狀態碼 | 使用情境 |
|---|---|
| `201 Created` | 建立錢包成功 |
| `200 OK` | 扣款 / 入帳 / 凍結 / 查詢成功 |
| `400 Bad Request` | 參數不合法、業務不變量違反、重複建立、重複凍結、request JSON 格式錯誤 |
| `404 Not Found` | 指定 `walletId` 不存在 |
| `500 Internal Server Error` | 非預期系統錯誤（隱藏堆疊與 SQL） |

> 本版**不使用** `409 Conflict`（併發採悲觀鎖序列化處理，詳見 `design.md` §6）。

---

## 3. 使用者故事與驗收標準

### US-01：建立錢包
> **身為** 系統／帳務呼叫端
> **我想要** 指定錢包編號、幣別與初始餘額建立錢包
> **以便於** 擁有可用的帳務錢包進行後續資金異動

- **API**：`POST /api/wallets`，成功回 `201 Created`
- **驗收標準（AC）**
  - **AC-01.1（正常建立）**：提供合法 `walletId`、幣別（如 `TWD`）與大於等於 `0` 的初始餘額時，建立錢包、初始狀態設為 `ACTIVE`，並寫入 `updatedAt`。
  - **AC-01.2（重複編號拒絕）**：若 `walletId` 已存在，拒絕建立並回 `400 Bad Request`，既有資料不變。
  - **AC-01.3（非法輸入拒絕）**：若 `walletId` 為空／空白、幣別為空／空白、幣別長度大於 `10`、初始餘額為 `null` 或小於 `0`，拒絕建立並回 `400 Bad Request`。
  - **AC-01.4（小數位溢位拒絕）**：初始餘額小數位超過 `2` 位（如 `100.005`）時，拒絕建立並回 `400 Bad Request`。
  - **AC-01.5（幣別正規化）**：輸入 `twd ` 時，儲存與回傳皆為 `TWD`。

### US-02：錢包扣款（Debit）
> **身為** 帳務呼叫端
> **我想要** 對指定錢包執行扣款
> **以便於** 扣除合法金額並更新可用餘額

- **API**：`POST /api/wallets/{walletId}/debit`，body `{"currency":"TWD","amount":100}`，成功回 `200 OK`
- **驗收標準（AC）**
  - **AC-02.1（正常扣款）**：錢包為 `ACTIVE`、扣款幣別與錢包幣別一致、扣款金額 `> 0` 且餘額充足（扣款後餘額 `>= 0`）時，餘額正確減少並更新時間戳記。
  - **AC-02.2（金額非正數拒絕）**：扣款金額為 `null`、`<= 0` 時，拒絕扣款且餘額不變（`400`）。
  - **AC-02.3（幣別不符拒絕）**：扣款幣別與錢包幣別不一致（或為空）時，拒絕扣款且餘額不變（`400`）；大小寫不同視為一致。
  - **AC-02.4（凍結狀態禁止扣款）**：錢包狀態為 `FROZEN` 時，禁止扣款並拋出狀態例外，餘額維持不變（`400`）。**凍結檢核優先於金額與幣別檢核**——凍結是帳戶層級狀態，凍結戶的任何請求（即使金額為 `null`、負數或幣別不符）一律回報凍結錯誤，不再往下驗證。
  - **AC-02.5（餘額不足拒絕）**：扣款金額大於目前餘額時，禁止扣款並拋出例外，餘額維持不變（`400`）。
  - **AC-02.6（小數位溢位拒絕）**：扣款金額小數位超過 `2` 位時，拒絕扣款且餘額不變（`400`）。
  - **AC-02.7（查無錢包）**：指定不存在的 `walletId` 時，回 `404 Not Found`，且**不得寫入任何資料**。
  - **AC-02.8（併發扣款不得超扣）**：兩個請求同時對同一錢包扣款時，最終餘額必須等於「依序執行」的結果，且不得出現負餘額；餘額不足的那一筆回 `400`。

### US-03：錢包入帳（Credit）
> **身為** 帳務呼叫端
> **我想要** 對指定錢包執行入帳
> **以便於** 增加錢包餘額並延續資金進出循環

- **API**：`POST /api/wallets/{walletId}/credit`，body `{"currency":"TWD","amount":100}`，成功回 `200 OK`
- **驗收標準（AC）**
  - **AC-03.1（正常入帳）**：錢包為 `ACTIVE`、入帳幣別與錢包幣別一致且金額 `> 0` 時，餘額正確增加並更新時間戳記。
  - **AC-03.2（金額非正數拒絕）**：入帳金額為 `null`、`<= 0` 時，拒絕入帳且餘額不變（`400`）。
  - **AC-03.3（幣別不符拒絕）**：入帳幣別與錢包幣別不一致（或為空）時，拒絕入帳且餘額不變（`400`）。
  - **AC-03.4（凍結狀態禁止入帳）**：錢包狀態為 `FROZEN` 時，禁止入帳並拋出例外（`400`）。**凍結檢核優先於金額與幣別檢核**（理由同 AC-02.4）。
  - **AC-03.5（小數位溢位拒絕）**：入帳金額小數位超過 `2` 位時，拒絕入帳且餘額不變（`400`）。
  - **AC-03.6（查無錢包）**：指定不存在的 `walletId` 時，回 `404 Not Found`，且不得寫入任何資料。

### US-04：凍結錢包（Freeze）
> **身為** 風控／管理呼叫端
> **我想要** 將指定錢包狀態變更為 `FROZEN`
> **以便於** 阻止後續扣款與入帳操作

- **API**：`POST /api/wallets/{walletId}/freeze`，**無 request body**，成功回 `200 OK`
- **驗收標準（AC）**
  - **AC-04.1（正常凍結）**：錢包為 `ACTIVE` 時，狀態更新為 `FROZEN` 且餘額不變，並更新時間戳記。
  - **AC-04.2（重複凍結處理）**：錢包已為 `FROZEN` 時，拋出狀態例外並回 `400 Bad Request`（本版預設拒絕重複凍結）。
  - **AC-04.3（查無錢包）**：指定不存在的 `walletId` 時，拋出找不到錢包例外並回 `404 Not Found`。
  - **AC-04.4（無 body 仍可成功）**：前端測試控制台呼叫凍結時**不送任何 request body**，後端必須正常處理，不得因缺少 body 而回 `400`。

### US-05：查詢錢包狀態（Get）
> **身為** 呼叫端
> **我想要** 查詢指定錢包目前資訊
> **以便於** 確認錢包餘額、幣別、狀態與最後更新時間

- **API**：`GET /api/wallets/{walletId}`，成功回 `200 OK`
- **驗收標準（AC）**
  - **AC-05.1（查詢成功）**：回傳 `walletId`、`currency`、`balance`、`status`、`updatedAt`。
  - **AC-05.2（查無錢包）**：指定不存在的 `walletId` 時，拋出找不到錢包例外並回 `404 Not Found`。

---

## 4. 非功能性約定與本版範圍邊界

### 4.1 併發控制
- 扣款／入帳／凍結屬 read-modify-write，**`@Transactional` 本身無法防止遺失更新（Lost Update）**。
- 本版採**悲觀寫鎖（`PESSIMISTIC_WRITE`）**將同一錢包的異動序列化：實作成本最低、對外契約不新增狀態碼（不需 `409`、不需重試邏輯、不需 `version` 欄位），符合 AC-02.8。
- 建立錢包的 `exists` + `save` 非原子，併發下由資料庫主鍵衝突攔截，須轉譯為 `400`（對應 AC-01.2），**不得**外洩為 `500`。

### 4.2 冪等性（本版不實作）
- **本版明文不保證冪等**：同一筆扣款／入帳請求重送 N 次，即產生 N 次異動。
- 前端測試控制台不送 `Idempotency-Key`，本版亦**不提供**該 header、不建請求去重表。
- 需有一個**行為見證測試（characterization test）**鎖住此已知行為：連續送出兩次相同扣款 → 餘額被扣兩次。避免日後誤以為已具冪等性。
- 若未來要做真正的冪等，需搭配交易流水表與業務單號，另開 US。

### 4.3 前端聯調與同源
- 前端測試控制台（`index.html` / `app.js` / `styles.css`）放置於 `src/main/resources/static/`，以**同源**方式提供，**本版不設定 CORS**。
- 線上 `htmlpreview` 預覽連結僅供外觀參考：https 頁面無法 fetch `http://localhost:8080`（Mixed Content 瀏覽器阻擋），此限制非後端可解。

### 4.4 設定與機敏資訊
- 本專案使用**專屬資料庫 `mini_wallet_hexagonal`**，與三層式 MVC 對照版的 `mini_wallet` 完全隔離，兩邊資料各自乾淨、不互相污染。
- 連線 URL 與使用者名稱寫在 `application.properties`；**密碼不寫入版控**，改放 `application-local.properties`（已由 `.gitignore` 排除），以 `spring.config.import=optional:classpath:/application-local.properties` 自動匯入。

### 4.5 本版明確不做（避免過度設計）
- 交易流水／對帳表、解凍、轉帳、錢包列表與分頁查詢
- **凍結的衍生資訊**（凍結原因 reason、操作人 operator、凍結來源如風控系統／人工／法院扣押）——本版只關注狀態是 `ACTIVE` 還是 `FROZEN` 兩種，與 MVC 對照版一致，`FROZEN` 之後不再衍生任何細節。因此 `FreezeWalletUseCase` 與 `GetWalletUseCase` 只收 `String walletId`，不包 Command 物件（包一個單欄位 record 既不聚合參數、也不防傳錯順序、更無擴充點可預留）
- 冪等鍵、重試機制、樂觀鎖版本號、分散式鎖
- 認證授權、稽核日誌、Domain Event、CQRS 讀寫分離
- API 文件工具（Swagger/OpenAPI）、容器化、CI pipeline

---

## 5. AC 通過證據對照表（T-14）

每條 AC 對應到實際測試方法。**25 / 25 全數被測試覆蓋，無缺口**。
測試層級縮寫：**D** = Domain 純單元測試、**A** = Application 用例測試（Fake Repository）、**W** = Web 切片測試（MockMvc）、**I** = 整合測試（真實 MSSQL）、**E2E** = 端對端實測（T-13 對照表）。

| AC | 內容 | 層級 | 測試方法 |
|---|---|---|---|
| AC-01.1 | 正常建立 | D / A / W / E2E | `WalletTest.正常建立`、`WalletTest.初始餘額為零`、`WalletApplicationServiceTest.建立成功`、`WalletControllerTest.建立錢包`、T-13 #01 |
| AC-01.2 | 重複編號拒絕 | A / I / E2E | `WalletApplicationServiceTest.重複建立`、`WalletConcurrencyIntegrationTest.併發建立同一錢包只會成功一次`、T-13 #03 |
| AC-01.3 | 非法輸入拒絕 | D | `WalletTest.編號為null`、`.編號為空白`、`.幣別為空`、`.幣別長度超限`、`.初始餘額為null`、`.初始餘額為負` |
| AC-01.4 | 初始餘額小數位溢位 | D | `WalletTest.初始餘額小數位溢位`、`MoneyTest.of_小數位溢位` |
| AC-01.5 | 幣別正規化 | D / E2E | `WalletTest.幣別正規化`、`MoneyTest.of_正規化幣別`、T-13 #01（送 `twd` 回 `TWD`） |
| AC-02.1 | 正常扣款 | D / A / W / E2E | `WalletTest.正常扣款`、`WalletTest.扣到剛好為零`、`WalletApplicationServiceTest.扣款成功`、`WalletControllerTest.扣款並驗證二轉`、T-13 #05 |
| AC-02.2 | 金額非正數拒絕 | D / E2E | `WalletTest.金額為null`、`.金額為零`、`.金額為負`、T-13 #08 #09 |
| AC-02.3 | 幣別不符拒絕 | D / E2E | `WalletTest.幣別不一致`、`WalletTest.幣別大小寫不同`（大小寫視為一致）、T-13 #10 |
| AC-02.4 | 凍結禁止扣款（**凍結優先**） | D / A / E2E | `WalletTest.已凍結`、`.已凍結優先於金額檢核`、`.已凍結優先於幣別檢核`、`WalletApplicationServiceTest.已凍結不存檔`、T-13 #14 |
| AC-02.5 | 餘額不足拒絕 | D / A / W / E2E | `WalletTest.餘額不足`、`WalletApplicationServiceTest.餘額不足不存檔`、`WalletControllerTest.領域例外回400`、T-13 #11 |
| AC-02.6 | 小數位溢位拒絕 | D / E2E | `WalletTest.小數位溢位`、`MoneyTest.of_小數位溢位`、T-13 #06（`100.500` 接受）#07（`100.005` 拒絕） |
| AC-02.7 | 查無錢包回 404 且不寫入 | A / E2E | `WalletApplicationServiceTest.查無錢包不存檔`、T-13 #18 |
| AC-02.8 | 併發扣款不得超扣 | I | `WalletConcurrencyIntegrationTest.併發扣款不得超扣`、`.併發扣款不得遺失更新` |
| AC-03.1 | 正常入帳 | D / A / W / E2E | `WalletTest.正常入帳`、`WalletApplicationServiceTest.入帳成功`、`WalletControllerTest.入帳`、T-13 #04 |
| AC-03.2 | 金額非正數拒絕 | D | `WalletTest.金額非正數` |
| AC-03.3 | 幣別不符拒絕 | D | `WalletTest.幣別不一致`（Credit 巢狀區塊） |
| AC-03.4 | 凍結禁止入帳（**凍結優先**） | D / E2E | `WalletTest.已凍結`、`.已凍結優先於金額檢核`（Credit 巢狀區塊）、T-13 #15 |
| AC-03.5 | 小數位溢位拒絕 | D | `WalletTest.小數位溢位`（Credit 巢狀區塊）、`MoneyTest.of_小數位溢位` |
| AC-03.6 | 查無錢包回 404 且不寫入 | A | `WalletApplicationServiceTest.查無錢包不存檔`（Credit） |
| AC-04.1 | 正常凍結 | D / A / E2E | `WalletTest.正常凍結`、`WalletApplicationServiceTest.凍結成功`、T-13 #13 |
| AC-04.2 | 重複凍結拒絕 | D / A / E2E | `WalletTest.重複凍結`、`WalletApplicationServiceTest.重複凍結不存檔`、T-13 #16 |
| AC-04.3 | 查無錢包回 404 | A | `WalletApplicationServiceTest.查無錢包不存檔`（Freeze） |
| AC-04.4 | 無 body 仍可成功 | W / E2E | `WalletControllerTest.凍結不送body`、T-13 #13（curl 未送 body） |
| AC-05.1 | 查詢成功回完整欄位 | A / W / E2E | `WalletApplicationServiceTest.查詢成功`、`WalletControllerTest.查詢錢包`、T-13 #02 |
| AC-05.2 | 查無錢包回 404 | A / W / E2E | `WalletApplicationServiceTest.查無錢包`、`WalletControllerTest.查無錢包回404`、T-13 #17 |

### 5.1 不對應任何 AC 的額外測試（契約防護）

這些測試沒有 AC 編號，但守住 `design.md` 的設計決策，刪掉會讓迴歸失去保護：

| 測試方法 | 守住的契約 | 出處 |
|---|---|---|
| `WalletControllerTest.回應小數位統一為2位` | 回應 `balance` 一律 2 位小數 | §2 共通契約 |
| `WalletControllerTest.回應整數餘額補滿2位` | 同上（`1000` → `1000.00`） | §2 共通契約 |
| `WalletControllerTest.非預期錯誤回500` | 500 回應不得含 SQL／堆疊，只寫日誌 | design.md §5 |
| `WalletControllerTest.格式錯誤回400` | 壞掉的 JSON 回 400 `{"error":"請求格式不正確"}` | design.md §5 |
| `WalletControllerTest.方法不支援維持405` | 405/415 不得被 500 攔截器吃掉 | design.md §5 |
| `WalletControllerTest.回應為JSON` | `Content-Type: application/json` | §2 共通契約 |
| `MoneyTest`（13 項） | 值物件不變量：正規化、加減、正負判定 | design.md §4 |
| `WalletPersistenceMapperTest`（4 項） | Entity ⇄ Domain 雙向轉換不失真 | design.md §4.2 |
| `MiniWalletHexagonaldddApplicationTests.contextLoads` | Spring 組態可啟動、Bean 接線完整 | design.md §7 |
