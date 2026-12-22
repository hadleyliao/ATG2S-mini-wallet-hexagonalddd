# 技術設計文件（Design）

> 設計準則：以「能對照三層式 MVC」為唯一目的，**刻意維持最小設計**。
> 任何未被 `requirements.md` 的 AC 要求的機制（事件、CQRS、冪等鍵、分散式鎖等）一律不實作。

---

## 0. 技術棧與版本基準

| 項目 | 版本 / 選型 |
|---|---|
| Java | 21 |
| Spring Boot | 4.2.1（starter 名稱為 Boot 4 新命名：`spring-boot-starter-webmvc`、`spring-boot-starter-data-jpa`） |
| 持久化 | Spring Data JPA + Hibernate |
| 資料庫 | MSSQL `mini_wallet_hexagonal`（本專案專屬），資料表 `dbo.wallets`（`ddl-auto=update`） |
| 測試 | JUnit 5；Domain / Application 純單元測試，Web 用 MockMvc，Adapter 直連本機 MSSQL |
| 輔助 | Lombok（**僅限 `infrastructure/`、`web/`，`domain/` 不使用**，保持核心零依賴） |

---

## 1. 系統架構圖（六角架構 / Ports & Adapters）
依賴方向嚴格**向內**（`web/` 與 `infrastructure/` 依賴 `application/` 與 `domain/`；`domain/` 不依賴任何外部框架、HTTP 註解或資料庫類別）。

```
[外部呼叫端：HTTP Client / Insomnia / 測試控制台]
        │
        ▼ (HTTP / JSON)
┌───────────────────────────┐
│ Inbound Adapter (web/)    │ ── Controller、HTTP Request/Response DTO、@ExceptionHandler 例外轉譯
└─────────────┬─────────────┘
              │ (呼叫 Inbound Port)
              ▼
┌───────────────────────────┐
│ Inbound Port              │ ── 用例介面（Create / Debit / Credit / Freeze / Get）
│ (domain/port/in/)         │
└─────────────┬─────────────┘
              │
              ▼
┌───────────────────────────┐
│ Application Service       │ ── @Transactional 交易邊界、用例協調、Command/Result 轉換
│ (application/service/)    │
└──────┬─────────────┬──────┘
       │             │ (呼叫 Outbound Port)
       ▼             ▼
┌──────────────┐ ┌───────────────────────────┐
│ Domain Core  │ │ Outbound Port             │ ── 介面契約（WalletRepositoryPort）
│ (domain/)    │ │ (domain/port/out/)        │
│ model/       │ └─────────────┬─────────────┘
│ exception/   │               │ (由 Outbound Adapter 實作)
└──────────────┘               ▼
                 ┌───────────────────────────┐
                 │ Outbound Adapter          │ ── JpaWalletRepositoryAdapter、Entity ⇄ Domain 互轉
                 │ (infrastructure/)         │    以 Spring 元件掃描組裝，無額外 Config 類別
                 └─────────────┬─────────────┘
                               │
                               ▼
                 [MSSQL 資料庫：dbo.wallets]
```

### 1.1 套件結構（已確認採用：Port 置於 `domain/`，Controller 置於頂層 `web/`）

```
com.example.mini_wallet_hexagonalddd
├─ MiniWalletHexagonaldddApplication.java
├─ domain/                         ← 零框架依賴（禁 import Spring / JPA / Jackson / Lombok）
│  ├─ model/      Wallet（聚合根）、Money（值物件）、WalletStatus（列舉）
│  ├─ exception/  WalletNotFoundException、WalletAlreadyExistsException、
│  │              InvalidAmountException、CurrencyMismatchException、
│  │              WalletFrozenException、InsufficientBalanceException、
│  │              WalletAlreadyFrozenException
│  └─ port/
│     ├─ in/      CreateWalletUseCase、DebitWalletUseCase、CreditWalletUseCase、
│     │           FreezeWalletUseCase、GetWalletUseCase
│     │           CreateWalletCommand、DebitWalletCommand、CreditWalletCommand、WalletResult
│     │           （Command / Result 是「埠的契約」，必須與介面同套件；
│     │             放到 application 會讓 domain 反向依賴 application）
│     └─ out/     WalletRepositoryPort（findById / findByIdForUpdate / save / existsById）
├─ application/                     ← 僅依賴 domain
│  └─ service/    WalletApplicationService（實作 5 個 in-port、@Transactional）
├─ infrastructure/                  ← 實作 out-port
│  └─ persistence/
│     ├─ entity/WalletJpaEntity（@Entity @Table(name="wallets", schema="dbo")）
│     ├─ WalletJpaRepository（extends JpaRepository<WalletJpaEntity, String>）
│     ├─ WalletPersistenceMapper（Entity ⇄ Domain 雙向轉換）
│     └─ JpaWalletRepositoryAdapter（implements WalletRepositoryPort）
└─ web/                             ← Inbound Adapter
   ├─ controller/WalletController
   ├─ dto/        CreateWalletRequest、DebitWalletRequest、CreditWalletRequest、
   │              WalletResponse、ErrorResponse
   └─ advice/     GlobalExceptionHandler（@RestControllerAdvice）

src/main/resources/static/   index.html、app.js、styles.css（前端測試控制台，同源掛載）
```

> **與 MVC 對照版的差異重點（本專案展示用）**：MVC 版是 `controller → service → repository` 的單向三層，`WalletService` 直接依賴 `WalletRepository`（Spring Data 介面）與 `WalletEntity`；本版的 `application` 只認得 `WalletRepositoryPort` 介面，**依賴方向由 `infrastructure` 反轉指向核心**，因此核心可在零資料庫環境下被測試。

---

## 2. 對外 API 契約（與前端測試控制台 `static/app.js` 完全對齊）

共通：`Content-Type: application/json`；`walletId` 走 path variable（前端已 `encodeURIComponent`）。

| # | Method | Endpoint | Request Body | 成功回應 |
|---|---|---|---|---|
| 1 | `POST` | `/api/wallets` | `{"walletId":"W001","currency":"TWD","initialBalance":1000}` | `201` + WalletResponse |
| 2 | `POST` | `/api/wallets/{walletId}/debit` | `{"currency":"TWD","amount":100}` | `200` + WalletResponse |
| 3 | `POST` | `/api/wallets/{walletId}/credit` | `{"currency":"TWD","amount":100}` | `200` + WalletResponse |
| 4 | `POST` | `/api/wallets/{walletId}/freeze` | **無 body** | `200` + WalletResponse |
| 5 | `GET` | `/api/wallets/{walletId}` | 無 | `200` + WalletResponse |

**WalletResponse**
```json
{ "walletId": "W001", "currency": "TWD", "balance": 900.00, "status": "ACTIVE", "updatedAt": "2026-12-21T14:21:03.123" }
```

**ErrorResponse**
```json
{ "error": "餘額不足" }
```

> 實作注意（來自前端契約盤點）：
> 1. 第 4 項**不得**宣告 `@RequestBody`（前端不送 body，宣告後 Spring 會回 `400 HttpMessageNotReadableException`）。
> 2. 前端以 `Number(input)` 取值：空字串 → `0`、非數字 → `NaN` → JSON `null`，故 `amount` / `initialBalance` 必須能安全處理 `null`（回 `400`，不可 `500`）。
> 3. 前端不解析回應欄位（整包 `JSON.stringify` 印出），但欄位命名仍以上表為準，與 MVC 對照版一致。

---

## 3. 資料流程（以扣款 Debit 為例）
1. `web/controller` 接收 `DebitWalletRequest`（JSON），轉為 `domain/port/in` 的 `DebitWalletCommand` 並呼叫 Inbound Port。
2. `application/service` 透過 `WalletRepositoryPort` 取得領域模型（**以寫鎖讀取**，見 §6）。
3. Domain Model（`Wallet` / `Money`）執行 `debit(...)` 驗證規則與狀態；若違規拋出 `domain/exception`。
4. `application/service` 透過 `WalletRepositoryPort` 儲存更新後的領域模型，並回傳 `WalletResult` 給 `web/` 組裝 HTTP 回應。

```
[ 外部呼叫端 (HTTP Client / Insomnia / 測試控制台) ]
        │
        ▼ (1) POST /api/wallets/{walletId}/debit (JSON)
  ┌──────────────────────────────────────────────────────────┐
  │ (2) Inbound Adapter (web/)                               │
  │     WalletController 接收並轉譯成 DebitWalletRequest DTO │
  │     組裝 DebitWalletCommand ──► 呼叫 DebitWalletUseCase  │
  └──────────────────────────┬───────────────────────────────┘
                             │
                             ▼ (3) 進入用例協調層
  ┌──────────────────────────────────────────────────────────┐
  │ (4) Application Layer (application/)                     │
  │     Application Service (@Transactional 交易邊界)        │
  │     透過輸出埠介面 WalletRepositoryPort 請求讀取錢包     │
  └──────────────┬───────────────────────────▲───────────────┘
                 │ (5) 查詢指令              │ (7) 回傳純淨 Wallet Model
                 ▼                           │
  ┌──────────────────────────────────────────┴───────────────┐
  │ (6) Outbound Adapter (infrastructure/)                   │
  │     JpaWalletRepositoryAdapter 呼叫 JPA 查 MSSQL         │
  │     Mapper 將 WalletJpaEntity ◄──► 轉譯為 Wallet Model   │
  └──────────────────────────┬───────────────────────────────┘
                             │
                             ▼ (8) 執行業務規則檢核
  ┌──────────────────────────────────────────────────────────┐
  │ (9) Domain Core (domain/model/)                          │
  │     wallet.debit(amount, currency)                       │
  │     檢核：非 FROZEN（最優先）→ 金額 > 0、小數 <= 2 位    │
  │           → 幣別一致 → 餘額 >= 0                         │
  │     (若違反規則，直接拋出領域例外；不碰 HTTP / JPA)      │
  └──────────────────────────┬───────────────────────────────┘
                             │
                             ▼ (10) 狀態更新後經 Mapper 存回 MSSQL
  [ MSSQL 資料庫: dbo.wallets ] ──► 轉回 WalletResponse JSON 回傳 200 OK
```

---

## 4. 資料模型分層（Model vs. Entity vs. DTO）
- **Domain Model（`domain/model/`）**：純業務物件，封裝餘額、幣別、狀態流轉與扣款／入帳／凍結規則（無 `@Entity`、JSON 註解或 Lombok）。
- **DB Entity（`infrastructure/persistence/entity/`）**：對應關聯式資料表欄位（`wallet_id`、`currency`、`balance`、`status`、`updated_at`），搭配 Mapper 與 Domain Model 互轉。
- **DTO（`web/dto/` 與 `domain/port/in/`）**：區分對外 HTTP 契約（Request/Response）與用例的輸入/輸出契約（Command/Result），避免資料表結構外洩。Command / Result 與用例介面同套件，確保依賴方向永遠向內。

```
  ┌────────────────────────┐      ┌────────────────────────┐
  │   web/ (外層 API 邊界)  │      │ domain/port/in/        │
  ├────────────────────────┤      ├────────────────────────┤
  │ • DebitWalletRequest   │─────►│ • DebitWalletCommand   │
  │ • CreditWalletRequest  │─────►│ • CreditWalletCommand  │
  │ • WalletResponse       │◄─────│ • WalletResult         │
  │ (掛 JSON 格式註解，     │      │ (跨層傳遞用例參數)       │
  │  不暴露內部資料表結構)   │      └───────────┬────────────┘
  └────────────────────────┘                  │
                                              ▼ (嚴格隔離：不混用 JPA/JSON)
                                  ┌────────────────────────┐
                                  │ domain/model/ (核心層)  │
                                  ├────────────────────────┤
                                  │ • Wallet (聚合根)       │
                                  │   - id, balance, status│
                                  │   - debit() / credit() │
                                  │   - freeze()           │
                                  │ • Money (值物件)        │
                                  │ • WalletStatus (列舉)   │
                                  │ (純 Java、零框架依賴)    │
                                  └───────────▲────────────┘
                                              │
                                              │ Mapper 雙向轉換
                                              ▼
                                  ┌─────────────────────────┐
                                  │ infrastructure/ (持久層) │
                                  ├─────────────────────────┤
                                  │ • WalletJpaEntity       │
                                  │   (@Entity, @Table)     │
                                  │ • 對應 MSSQL            │
                                  │   [dbo].[wallets]       │
                                  │ (無硬刪除，以狀態控管)    │
                                  └─────────────────────────┘
```

### 4.1 欄位對應與型別
| Domain | Entity 欄位 | DB 型別 | Response 欄位 |
|---|---|---|---|
| `Wallet.id` | `wallet_id` | `VARCHAR(64)` PK | `walletId` |
| `Money.currency` | `currency` | `VARCHAR(10)` | `currency` |
| `Money.amount` | `balance` | `DECIMAL(19,2)` | `balance` |
| `WalletStatus` | `status` | `VARCHAR(20)` | `status`（字串） |
| `Wallet.updatedAt` | `updated_at` | `DATETIME2` | `updatedAt` |

### 4.2 轉換鏈與 MVC 對照（本專案核心展示點之一）

請求進來（Inbound）：

    JSON ─①一轉→ DebitWalletRequest    ─②二轉→ DebitWalletCommand    ─→ Wallet.debit()
                 (web/dto，HTTP 契約)           (domain/port/in，用例契約)

回應出去（Outbound）：

    Wallet (聚合根) ─③→ WalletResult    ─④→ WalletResponse    ─→ JSON
                        (domain/port/in)      (web/dto)

> **一句話記住**：**用例層只認 `Command`**（`create` / `debit` / `credit`）**或 `walletId` 字串**（`freeze` / `get`），
> **永遠不認一轉出來的 Request DTO**。
> 而且這不是靠自律——`application/` 與 `domain/` 依賴方向向內，**連 import `web/dto` 都辦不到，編譯期就擋死**（檢查方式見 §9）。
> 對照 MVC 版：它沒有二轉，`WalletService` 直接收 `DebitWalletRequest`，Service 因此永遠擺脫不了 HTTP 契約。

| 轉換 | 本版（六角架構 + DDD） | 三層式 MVC 對照版 |
|---|---|---|
| ① JSON → Web DTO | 有 | 有 |
| ② Web DTO → Command | **有**：用例完全不知道 HTTP 契約長什麼樣 | **無**：`WalletService.debit(String walletId, DebitWalletRequest req)` 直接吃 HTTP 請求物件 |
| ③ 聚合 → Result | **有**：外層只拿到唯讀快照，改不動聚合 | **無**：Service 內部直接操作可被 setter 改動的 `WalletEntity` |
| ④ Result → Web DTO | **有**：HTTP 欄位名稱與狀態字串在最外層才成形 | **無**：Service 直接回傳 `WalletResponse`，Service 綁死 HTTP 契約 |

②與④看似「多餘的一層」，但正是它們讓核心與 HTTP 契約脫鉤：前端改欄位名稱只需動 `web/`，用例與領域一行不改；反之 MVC 版改 `WalletResponse` 就會直接波及 Service。
**這個代價是刻意付的，不得以「簡化」為由移除。**

---

## 5. 錯誤處理策略（Error Handling Strategy）

原則：
- 核心層（`domain/`、`application/`）拋出**語意明確的領域例外**，不認識 HTTP。
- 外層 `web/` 透過 `@RestControllerAdvice` 集中轉譯為統一 JSON 格式 `{"error": "..."}`。
- **失敗時絕不寫入錯誤的餘額或狀態**（交易回滾）。

| # | 情境 | 檢查層級 | 例外 | HTTP | 回應範例 |
|---|---|---|---|---|---|
| 1 | 錢包編號為空、金額 `<= 0`／`null`、小數超過 2 位、幣別空或長度超限 | `domain/` | `InvalidWalletIdException` / `InvalidAmountException` / `CurrencyMismatchException` | `400` | `{"error":"扣款金額必須大於 0"}` |
| 2 | 餘額不足、已凍結、重複凍結 | `domain/` | `InsufficientBalanceException` / `WalletFrozenException` / `WalletAlreadyFrozenException` | `400` | `{"error":"錢包已凍結，禁止異動"}` |
| 3 | `walletId` 已存在（重複建立） | `application/` | `WalletAlreadyExistsException` | `400` | `{"error":"錢包已存在: W001"}` |
| 4 | 併發建立造成主鍵衝突 | `infrastructure/` | `DataIntegrityViolationException` | `400` | `{"error":"錢包已存在: W001"}` |
| 5 | 查無目標錢包 | `application/` | `WalletNotFoundException` | **`404`** | `{"error":"找不到錢包: W001"}` |
| 6 | Request JSON 格式錯誤／型別不符 | `web/` | `HttpMessageNotReadableException` | `400` | `{"error":"請求格式不正確"}` |
| 7 | 非預期系統錯誤（MSSQL 斷線、逾時） | 全域 | `Exception` | `500` | `{"error":"系統忙碌中，請稍後再試"}`（隱藏堆疊與 SQL） |

> **凍結檢核最優先**：`debit` / `credit` 一進來就先擋 `FROZEN`，凍結戶的請求即使金額或幣別不合法也一律回報凍結錯誤。這是帳戶層級狀態優先於交易層級驗證的業務語意，**刻意與 MVC 對照版不同**（MVC 版先驗金額）。
> 所有領域例外皆繼承抽象父類別 `WalletDomainException`，`web/advice` 可一次攔截父型別轉譯為 `400`，只有 `WalletNotFoundException` 另外對應 `404`。
> 第 5 項為與 MVC 對照版的**刻意差異**：MVC 版查無錢包丟 `IllegalArgumentException` 回 `400`；本版依 `requirements.md` AC-04.3 / AC-05.2 使用專屬領域例外並回 `404`。
> 第 7 項必須確認不回傳 Spring 預設 Whitelabel 結構（`timestamp/status/path/trace`）。

---

## 6. 併發控制策略（Concurrency）

- **問題：遺失更新（Lost Update）**。扣款／入帳／凍結皆為 read-modify-write，沒有鎖時會發生：

    時間   執行緒 A（扣 600）     執行緒 B（扣 600）     DB 餘額
    t1     讀到 1000                                   1000
    t2                           讀到 1000             1000
    t3     算出 400，寫入                               400
    t4                           算出 400，寫入         400   ← A 的扣款憑空消失

  結果是扣了兩次 600（共 1200），餘額卻只少 600，而且**兩筆都回報成功、沒有任何例外**。
- **為什麼 `@Transactional` 擋不住**：交易保證的是「全有全無」與「不讀到未提交的髒資料」，**不保證「不被覆蓋」**。
  MSSQL 預設 READ COMMITTED，A 讀完即釋放共用鎖，B 照樣讀得到 1000；從資料庫角度看這兩筆交易根本沒有碰撞。
- **三種解法的取捨**：

  | 做法 | 要寫的東西 | 對外契約 | 備註 |
  |---|---|---|---|
  | **悲觀鎖（本版採用）** | 1 個 `@Lock` 註解 + 1 個查詢方法 | **不變**，不新增狀態碼 | 行為可預測、測試穩定 |
  | 樂觀鎖 `@Version` | Entity 與資料表加欄位、攔例外、決定 409 或重試迴圈 | 多一個 `409` 或重試語意 | 失敗非決定性，併發測試易 flaky |
  | 條件式 UPDATE `WHERE balance >= ?` | 原生 SQL | 不變 | **「餘額不足」會從聚合根漏到 SQL，違背本專案主旨** |
- **本版選型：悲觀寫鎖 `PESSIMISTIC_WRITE`**（在 `WalletJpaRepository` 以 `@Lock(LockModeType.PESSIMISTIC_WRITE)` 的查詢方法取得錢包）。
  - 選它的理由（最小設計）：同一錢包的異動被資料庫序列化，**不需新增 `version` 欄位、不需 `409` 狀態碼、不需重試迴圈**，對外契約與回應欄位皆不變。
  - 鎖的生命週期由 `application/service` 的 `@Transactional` 邊界界定；查詢用例（`GET`）**不加鎖、不開寫交易**（`@Transactional(readOnly = true)`）。
  - 鎖只存在於 `infrastructure/` 與交易邊界，`domain/` 完全不知道鎖的存在。
- **建立錢包競態**：`existsById` + `save` 非原子，最終由主鍵衝突攔截，並在 `web/advice` 轉譯為 `400`（§5 第 4 項）。
- **不做**：樂觀鎖版本號、重試退避、分散式鎖、交易流水表。

---

## 7. 環境設定與啟動

| 設定 | 值 |
|---|---|
| 資料庫 | `mini_wallet_hexagonal`（與 MVC 對照版的 `mini_wallet` 隔離，各自乾淨） |
| `spring.datasource.url` | `jdbc:sqlserver://localhost:1433;databaseName=mini_wallet_hexagonal;encrypt=true;trustServerCertificate=true` |
| `spring.datasource.username` | `wallet_user`（寫在 `application.properties`） |
| `spring.datasource.password` | 放在 `application-local.properties`（已由 `.gitignore` 排除），經 `spring.config.import=optional:classpath:/application-local.properties` 匯入 |
| `spring.jpa.hibernate.ddl-auto` | `update`（自動建立 `dbo.wallets`） |
| 前端 | `src/main/resources/static/index.html`，啟動後開 `http://localhost:8080/index.html`（同源，無需 CORS） |
| 測試指令 | `./mvnw test` |
| 啟動指令 | `./mvnw spring-boot:run` |
| 重新載入程式碼 | **本版不裝 `spring-boot-devtools`**：改完程式碼自行重啟即可。裝了雖然免手動重啟，但 console 會多出重啟訊息（且服務開著時跑 `./mvnw test` 會重編 `target/classes`，連帶觸發重啟），**展示時畫面不夠乾淨**，故不採用 |

---

## 8. 測試策略（TDD 優先）
- **Domain 單元測試（最優先、無外部依賴）**：以紅燈 → 綠燈 → 重構節奏驗證 `Wallet` 狀態機、金額／小數位／幣別規則與例外拋出。
- **Application 用例測試**：使用 In-Memory Fake `WalletRepositoryPort` 驗證用例流程與邊界情境（含「查無錢包不存檔」）。
- **Adapter / 整合與端對端驗證**：`web` 以 MockMvc 驗證狀態碼與 JSON 契約（含 freeze 無 body、JSON 格式錯誤）；`infrastructure` 直連本機 MSSQL 驗證映射與併發行為。

必測的邊界案例（對應 `requirements.md`）：

| 案例 | 層級 | 對應 AC |
|---|---|---|
| 負數／零／`null` 金額 | Domain | AC-02.2、AC-03.2 |
| 小數位溢位（`100.005`） | Domain | AC-01.4、AC-02.6、AC-03.5 |
| 幣別大小寫／空值／超長 | Domain | AC-01.3、AC-02.3 |
| 餘額不足、凍結禁止異動、重複凍結 | Domain | AC-02.4、AC-02.5、AC-03.4、AC-04.2 |
| 查無錢包回 404 且不存檔 | Application + Web | AC-02.7、AC-03.6、AC-04.3、AC-05.2 |
| 用例是否**選用**正確的讀取方式（異動加鎖、查詢不加鎖） | Application（記憶體假實作） | `design.md` §6 |
| **雙請求同時扣款不得超扣**（鎖是否真的**生效**） | Infrastructure（整合，連真實 MSSQL） | AC-02.8 |
| 併發建立同一錢包只成功一次，失敗那筆可轉 `400` | Infrastructure（整合，連真實 MSSQL） | AC-01.2 |
| **冪等鍵重送（行為見證）**：連送兩次相同扣款 → 扣兩次 | Application | §4.2（本版不保證冪等） |

```
TDD 開發循環：[ 紅燈 (寫失敗測試) ] ──► [ 綠燈 (最小實作) ] ──► [ 重構 (整理架構) ]

                           ┌────────────────────┐
                           │  端對端與整合驗證    │  ◄── 比例最少 / 驗證真實環境
                           │ (API/控制台+MSSQL)  │      測 DTO 轉譯、例外回應、DB 讀寫、併發
                           └─────────┬──────────┘
                      ┌──────────────┴────────────────────┐
                      │   Application 層用例測試           │  ◄── 比例中 / 搭配 In-Memory Fake
                      │  (JUnit 5 + In-Memory Port 實作)  │      測流程協調、查無資料不存檔
                      └──────────────┬────────────────────┘
                 ┌───────────────────────┴───────────────────┐
                 │             Domain 層單元測試              │  ◄── 比例最高 / 執行最快
                 │         (純 JUnit 5、零框架依賴)           │      測 Wallet / Money 不變量與防呆
                 └───────────────────────────────────────────┘
```

---

## 9. 架構邊界檢查（階段六驗收）

依賴規則只有一條：**依賴只能由外向內**。`domain/` 是最內層，不得知道任何外層或任何框架的存在。

### 9.1 三條檢查指令（可直接複製執行）

> 這三條都是「**無輸出即通過**」。`grep` 無命中時回傳碼為 `1`，所以看到 `exit=1` 才是對的。
> 路徑一律寫完整到 `com/example/mini_wallet_hexagonalddd/`——**不要用 `src/main/java/**/domain/`**，
> `**` 在未開 `globstar` 的 bash 不會展開，grep 會回 `No such file or directory`，
> 容易把錯誤訊息誤判成「無輸出 = 通過」。

```bash
D=src/main/java/com/example/mini_wallet_hexagonalddd

# 1. domain/ 不得 import 任何框架
grep -rE "org\.springframework|jakarta\.persistence|com\.fasterxml|lombok" $D/domain/

# 2. domain/ 不得反向依賴外層（六角架構最核心的規則）
grep -rnE "^import com\.example\.mini_wallet_hexagonalddd\.(application|web|infrastructure)\." $D/domain/

# 3. application/ 不得依賴 web/ 或 infrastructure/
grep -rnE "^import com\.example\.mini_wallet_hexagonalddd\.(web|infrastructure)\." $D/application/
```

### 9.2 依賴方向矩陣（2026-12-22 實測）

| 來源層 ＼ 依賴 | domain | application | infrastructure | web |
|---|---|---|---|---|
| **domain** | — | · | · | · |
| **application** | 13 處 | — | · | · |
| **infrastructure** | 4 處 | · | — | · |
| **web** | 11 處 | **·** | · | — |

`·` = 零依賴。**矩陣右上三角全為 `·`，代表沒有任何一層依賴比自己更外層的東西。**

兩個值得注意的格子：

- **`domain → 全部為 ·`**：27 個 domain 檔案的全部外部 import 只有 5 個，且**全是 JDK**：
  `java.math.BigDecimal`、`java.time.LocalDateTime`、`java.util.Locale`、`java.util.Objects`、`java.util.Optional`。
- **`web → application` 是 `·`**：控制器只 import `domain/port/in` 的五個用例介面，
  **從頭到尾不認識 `WalletApplicationService` 這個實作類別**（全專案唯一提到它的地方，是控制器裡說明這件事的註解）。
  實作在執行期才由 Spring 注入——這就是依賴反轉實際長出來的樣子。

還有一個反過來的證據：把所有類別拿去 `grep` 有沒有人引用，**`JpaWalletRepositoryAdapter` 與 `GlobalExceptionHandler` 會顯示「無人使用」**。
這不是死碼——它們是由註解（`@Repository`、`@RestControllerAdvice`）接線的，**沒有任何一個檔案 import 它們的類別名**。
`WalletApplicationService` 從頭到尾只認 `WalletRepositoryPort` 這個介面，實作是執行期才被 Spring 插進來的。**「找不到調用者」正是依賴反轉成立的指紋。**

另已核實：無「只含 `package-info.java` 的空殼套件」、無空目錄（專案刻意不建用不到的分層）。

### 9.3 與三層式 MVC 的對照

MVC 版的 Controller 直接 `import ...service.WalletService`（具體類別），Service 又直接 `import ...repository.WalletRepository`。
依賴鏈是 `Controller → Service → Repository`，一路向下指向實作，所以：

| | 三層式 MVC | 本版（六角） |
|---|---|---|
| Controller 認識的型別 | `WalletService`（實作類別） | 五個用例**介面** |
| 抽換持久化技術 | Service 要跟著改 | 只換 `infrastructure/` 的 Adapter |
| 核心能否脫離 Spring 測試 | 不能（Service 綁 Spring／JPA） | 能（45 個 domain 測試毫秒級、零框架） |
| 編譯期能否擋住越界 | 不能 | 能（`domain/` 看不到外層型別，寫錯直接編譯失敗） |
