# Mini Wallet — Hexagonal + DDD

以 **六角架構（Hexagonal Architecture / Ports & Adapters）** 與 **領域驅動設計（DDD）** 實作的微型錢包服務，支援建立錢包、扣款、入帳、凍結與查詢，核心業務邏輯與框架完全解耦。

開發流程採 **SDD（規格驅動）＋ TDD**：先寫規格（[specs/](specs/)）→ 寫失敗測試 → 最小實作 → 重構。

> 本專案另有一份與三層式 MVC 的架構差異對照：**[MVC-vs-HEXAGONAL.md](MVC-vs-HEXAGONAL.md)**

---

## 功能特色

- 錢包建立（US-01）、查詢（US-05）
- 扣款 Debit（US-02）/ 入帳 Credit（US-03）
- 錢包凍結 Freeze（US-04），ACTIVE 單向轉 FROZEN、不提供解凍
- 金額採 `BigDecimal` 精算，避免浮點誤差；有效小數位上限 2 位，超過直接拒絕
- 同一錢包的異動以 **悲觀寫鎖** 序列化，避免併發扣款遺失更新
- Domain 層零框架依賴，可單獨測試、可替換任何外層技術（45 個 domain 測試連 Spring 都不碰）
- 內建前端測試控制台，啟動後即可操作五個端點

## 技術棧

| 項目 | 版本 / 選型 |
|---|---|
| Java | 21 |
| Spring Boot | 4.2.1（`spring-boot-starter-webmvc`、`spring-boot-starter-data-jpa`） |
| 持久化 | Spring Data JPA + Hibernate |
| 資料庫 | MSSQL，資料庫 `mini_wallet_hexagonal`、資料表 `dbo.wallets` |
| 測試 | JUnit 5 + AssertJ + Mockito；MockMvc 做 Web 切片、整合測試直連本機 MSSQL |
| 輔助 | Lombok（在 `pom.xml` 宣告為 optional，目前程式碼尚未實際使用；若啟用，**僅限 `infrastructure/`、`web/`**，`domain/` 永遠保持零依賴） |

## 環境需求

- JDK 21
- Maven（專案內含 `./mvnw`，免另外安裝）
- MSSQL（本機或遠端皆可）

## 快速啟動

### 1. 準備資料庫

在 MSSQL 建立資料庫與登入帳號（資料表會由 `ddl-auto=update` 自動建立，不需手動建表）：

```sql
CREATE DATABASE mini_wallet_hexagonal;
GO
```

### 2. 設定密碼

資料庫密碼不進版控，需自行建立本機設定檔：

```bash
cp application-local.properties.example src/main/resources/application-local.properties
```

接著編輯該檔，填入 `wallet_user` 的密碼：

```properties
spring.datasource.password=你的密碼
```

> `src/main/resources/application-local.properties` 已列入 `.gitignore`。
> 主設定檔以 `spring.config.import=optional:classpath:/application-local.properties` 匯入它，
> 因此 **即使這個檔案不存在，應用程式仍可啟動**（只是連不上資料庫）。

### 3. 啟動

```bash
./mvnw spring-boot:run
```

啟動後開啟 <http://localhost:8080/> 即為內建的測試控制台，可直接操作五個端點並看到原始 JSON 回應。

---

## API 端點

| 方法 | 路徑 | 說明 | 成功狀態碼 |
|---|---|---|---|
| `POST` | `/api/wallets` | 建立錢包 | `201` |
| `POST` | `/api/wallets/{walletId}/debit` | 扣款 | `200` |
| `POST` | `/api/wallets/{walletId}/credit` | 入帳 | `200` |
| `POST` | `/api/wallets/{walletId}/freeze` | 凍結（**不需 request body**） | `200` |
| `GET` | `/api/wallets/{walletId}` | 查詢 | `200` |

所有端點共用前綴 `/api/wallets`，`Content-Type: application/json`，`walletId` 一律走 path variable。

### 共通約定

| 項目 | 約定 |
|---|---|
| 金額型別 | 後端一律 `BigDecimal`，**禁止** `double` / `float` |
| 金額小數位 | 最多 **2** 位，以「去除尾端零後的有效小數位」計算：`100.500` 視為 2 位**接受**、`100.005` **拒絕**；超過一律回 `400`，**不自動四捨五入**（避免靜默改動帳務數字） |
| 回應的 `balance` | **一律 2 位小數**（`1000` → `1000.00`、`1099.500` → `1099.50`）。由 `web/dto/WalletResponse.from()` 以 `setScale(2, UNNECESSARY)` 固定，格式化屬配接器責任，領域層不碰展現格式 |
| 幣別 | 自由字串、**不設白名單**；入庫前正規化為 `trim()` + 大寫（`twd ` → `TWD`），比對不分大小寫，長度上限 **10** 碼 |
| 時間 | `LocalDateTime`（不帶時區），JSON 以 ISO-8601 輸出，如 `2026-12-21T14:21:03.123` |
| 狀態 | 領域層為列舉 `ACTIVE` / `FROZEN`，對外 JSON 輸出為字串；只允許 `ACTIVE` → `FROZEN` 單向轉換，**不提供解凍** |
| 錯誤格式 | 一律 `{"error": "<可讀訊息>"}`，由 `web/advice/GlobalExceptionHandler` 集中轉譯 |
| 檢核順序 | 扣款／入帳一進聚合根就先擋 `FROZEN`：**凍結檢核優先於金額與幣別檢核**，凍結戶即使送出 `null`、負數或錯誤幣別，回的也是凍結錯誤 |
| 交易保證 | 任一步失敗整筆回滾，**絕不寫入錯誤的餘額或狀態**；查無錢包時連 `save` 都不會執行 |
| 併發 | 同一錢包的扣款／入帳／凍結以**悲觀寫鎖**序列化，**不使用 `409 Conflict`**、不需重試邏輯 |
| 冪等性 | **本版明文不保證冪等**：同一筆扣款重送 N 次就異動 N 次，不支援 `Idempotency-Key` |

**成功回應 `WalletResponse`**（五個端點共用同一結構）

```json
{
  "walletId": "W001",
  "currency": "TWD",
  "balance": 900.00,
  "status": "ACTIVE",
  "updatedAt": "2026-12-21T14:21:03.123"
}
```

| 欄位 | 型別 | 說明 |
|---|---|---|
| `walletId` | `string` | 錢包編號（已 `trim()`） |
| `currency` | `string` | 幣別，已正規化為大寫 |
| `balance` | `number` | 目前餘額，固定 2 位小數 |
| `status` | `string` | `ACTIVE` 或 `FROZEN` |
| `updatedAt` | `string` | 最後異動時間（ISO-8601），由聚合根自己維護、非 JPA 生命週期回呼 |

**錯誤回應 `ErrorResponse`**（`400` / `404` / `500` 共用）

```json
{ "error": "餘額不足" }
```

### 1. 建立錢包

```
POST /api/wallets        → 201 Created
```

對應 US-01。先由聚合根驗證輸入（編號／幣別／金額），再檢查編號是否重複——這樣非法輸入得到的是明確的 `400`，而不是把 `null` 編號丟進資料庫而炸成 `500`。

| 欄位 | 型別 | 必填 | 規則 |
|---|---|---|---|
| `walletId` | `string` | ✔ | 不可為空／空白，前後空白會被 `trim()`。長度僅受 DB 欄位 `wallet_id VARCHAR(64)` 約束，**領域層未設長度不變量** |
| `currency` | `string` | ✔ | 不可為空／空白，長度上限 10，自動 `trim()` + 轉大寫 |
| `initialBalance` | `number` | ✔ | **可以是 `0`**，但不可為 `null` 或小於 `0`；小數位上限 2 |

```bash
curl -X POST http://localhost:8080/api/wallets \
  -H "Content-Type: application/json" \
  -d '{"walletId":"W900","currency":"twd ","initialBalance":1000}'
# → 201
# {"walletId":"W900","currency":"TWD","balance":1000.00,"status":"ACTIVE","updatedAt":"2026-12-24T17:30:11.482"}
```

| 失敗情境 | HTTP | `error` 訊息 | AC |
|---|---|---|---|
| `walletId` 為空／空白 | `400` | `錢包編號不可為空` | AC-01.3 |
| 幣別為空／空白 | `400` | `幣別不可為空` | AC-01.3 |
| 幣別超過 10 碼 | `400` | `幣別長度不可超過 10 碼：XXXXXXXXXXX` | AC-01.3 |
| `initialBalance` 為 `null` | `400` | `金額不可為空` | AC-01.3 |
| `initialBalance` 小於 0 | `400` | `餘額不可小於 0` | AC-01.3 |
| 小數位超過 2 位 | `400` | `金額小數位不可超過 2 位：100.005` | AC-01.4 |
| `walletId` 已存在 | `400` | `錢包已存在: W900`（既有資料完全不變） | AC-01.2 |
| 併發建立撞主鍵 | `400` | `錢包已存在`（由 `DataIntegrityViolationException` 轉譯，**不可外洩成 500**） | AC-01.2 |

### 2. 扣款（Debit）

```
POST /api/wallets/{walletId}/debit        → 200 OK
```

對應 US-02。以寫鎖讀出錢包 → `wallet.debit(amount, currency)` → 存回，全程在同一個交易內。

| 欄位 | 型別 | 必填 | 規則 |
|---|---|---|---|
| `amount` | `number` | ✔ | 必須 **大於 0**、不可為 `null`，小數位上限 2 |
| `currency` | `string` | ✔ | 必須與錢包幣別一致（大小寫不拘，會先正規化再比對） |

```bash
curl -X POST http://localhost:8080/api/wallets/W900/debit \
  -H "Content-Type: application/json" \
  -d '{"amount":300,"currency":"TWD"}'
# → 200
# {"walletId":"W900","currency":"TWD","balance":700.00,"status":"ACTIVE","updatedAt":"2026-12-24T17:31:02.907"}
```

| 失敗情境 | HTTP | `error` 訊息 | AC |
|---|---|---|---|
| 錢包已凍結（**最優先檢核**） | `400` | `錢包已凍結，禁止扣款` | AC-02.4 |
| `amount` 為 `null` | `400` | `金額不可為空` | AC-02.2 |
| `amount` ≤ 0 | `400` | `扣款金額必須大於 0` | AC-02.2 |
| 小數位超過 2 位 | `400` | `金額小數位不可超過 2 位：100.005` | AC-02.6 |
| 幣別為空 | `400` | `幣別不可為空` | AC-02.3 |
| 幣別與錢包不一致 | `400` | `扣款幣別與錢包幣別不一致` | AC-02.3 |
| 餘額不足（扣後會變負） | `400` | `餘額不足` | AC-02.5 |
| `walletId` 不存在 | `404` | `找不到錢包: W999`（**不寫入任何資料**） | AC-02.7 |

> **併發保證（AC-02.8）**：兩個請求同時對同一錢包扣款時，最終餘額等於「依序執行」的結果，不會出現負餘額，餘額不足的那一筆回 `400`。實作為 `WalletJpaRepository` 上的 `@Lock(PESSIMISTIC_WRITE)` 查詢，鎖持有到交易結束；`domain/` 完全不知道鎖存在。

### 3. 入帳（Credit）

```
POST /api/wallets/{walletId}/credit        → 200 OK
```

對應 US-03。欄位與規則同扣款，差別只在沒有「餘額不足」這條（入帳只會讓餘額變大）。

```bash
curl -X POST http://localhost:8080/api/wallets/W900/credit \
  -H "Content-Type: application/json" \
  -d '{"amount":250.5,"currency":"TWD"}'
# → 200
# {"walletId":"W900","currency":"TWD","balance":950.50,"status":"ACTIVE","updatedAt":"2026-12-24T17:32:44.118"}
```

| 失敗情境 | HTTP | `error` 訊息 | AC |
|---|---|---|---|
| 錢包已凍結（**最優先檢核**） | `400` | `錢包已凍結，禁止入帳` | AC-03.4 |
| `amount` 為 `null` | `400` | `金額不可為空` | AC-03.2 |
| `amount` ≤ 0 | `400` | `入帳金額必須大於 0` | AC-03.2 |
| 小數位超過 2 位 | `400` | `金額小數位不可超過 2 位：100.005` | AC-03.5 |
| 幣別為空或與錢包不一致 | `400` | `幣別不可為空` / `入帳幣別與錢包幣別不一致` | AC-03.3 |
| `walletId` 不存在 | `404` | `找不到錢包: W999`（不寫入任何資料） | AC-03.6 |

### 4. 凍結（Freeze）

```
POST /api/wallets/{walletId}/freeze        → 200 OK        ← 無 request body
```

對應 US-04。凍結後餘額不變、只改狀態與時間戳記；凍結是單向的，本版不提供解凍端點。

```bash
# 不送 body，也不需要 Content-Type
curl -X POST http://localhost:8080/api/wallets/W900/freeze
# → 200
# {"walletId":"W900","currency":"TWD","balance":950.50,"status":"FROZEN","updatedAt":"2026-12-24T17:33:20.655"}
```

| 失敗情境 | HTTP | `error` 訊息 | AC |
|---|---|---|---|
| 錢包已經是 `FROZEN` | `400` | `錢包已經是凍結狀態` | AC-04.2 |
| `walletId` 不存在 | `404` | `找不到錢包: W999` | AC-04.3 |

> **實作地雷（AC-04.4）**：`WalletController.freeze()` **刻意不宣告 `@RequestBody`**。前端測試控制台呼叫此端點時完全不送 body，一旦宣告了 `@RequestBody`，Spring 會因讀不到 body 而回 `400`，凍結功能就直接壞掉。

### 5. 查詢錢包狀態

```
GET /api/wallets/{walletId}        → 200 OK
```

對應 US-05。唯讀用例：`@Transactional(readOnly = true)`、**不加鎖、不寫入**，走的是 `findById` 而非 `findByIdForUpdate`。

```bash
curl http://localhost:8080/api/wallets/W900
# → 200
# {"walletId":"W900","currency":"TWD","balance":950.50,"status":"FROZEN","updatedAt":"2026-12-24T17:33:20.655"}
```

| 失敗情境 | HTTP | `error` 訊息 | AC |
|---|---|---|---|
| `walletId` 不存在 | `404` | `找不到錢包: W999` | AC-05.2 |

### HTTP 狀態碼與例外對應總表

錯誤碼的決定全部集中在 `web/advice/GlobalExceptionHandler`，核心層只負責拋出語意明確的領域例外、完全不認識 HTTP。

| 狀態碼 | 使用情境 | 對應例外 |
|---|---|---|
| `201 Created` | 建立錢包成功 | — |
| `200 OK` | 扣款 / 入帳 / 凍結 / 查詢成功 | — |
| `400 Bad Request` | 參數不合法、業務不變量違反、重複建立、重複凍結 | `WalletDomainException` 的所有子類（`InvalidWalletIdException`、`InvalidAmountException`、`CurrencyMismatchException`、`InsufficientBalanceException`、`WalletFrozenException`、`WalletAlreadyFrozenException`、`WalletAlreadyExistsException`） |
| `400 Bad Request` | 併發建立撞主鍵 | `DataIntegrityViolationException` → `錢包已存在` |
| `400 Bad Request` | request body 不是合法 JSON 或型別對不上 | `HttpMessageNotReadableException` → `請求格式不正確` |
| `404 Not Found` | 指定 `walletId` 不存在 | `WalletNotFoundException`（本專案**唯一**對應 404 的例外） |
| `500 Internal Server Error` | 非預期系統錯誤（MSSQL 斷線、逾時等） | `RuntimeException` → `系統忙碌中，請稍後再試`（堆疊與 SQL 只寫入伺服器日誌，絕不回傳呼叫端） |

> 所有領域例外都繼承抽象父類別 `WalletDomainException`，所以 `web/advice` 攔父型別就一次涵蓋全部 `400`，只有 `WalletNotFoundException` 另外對應 `404`。
> 前端以 `Number(input)` 取值：空字串 → `0`、非數字 → `NaN` → JSON `null`，因此 `amount` / `initialBalance` 必須能安全承接 `null`（交由領域層回 `400`，不可變成 `500`）。

### 本版明確不提供

`DELETE` 端點（不提供硬刪除）、解凍、轉帳、錢包列表與分頁查詢、交易流水查詢、冪等鍵、認證授權、CORS 設定（前端以同源方式由 `static/` 提供）、Swagger/OpenAPI。完整範圍邊界見 [specs/requirements.md](specs/requirements.md) §4.5。

---

## 專案結構

依賴方向**只能由外向內**：`web` / `infrastructure` → `application` → `domain`。

`src/main/java` 底下共 **35 個類別**（另有 14 個 `package-info.java`，以 Javadoc 記載各層職責與依賴規則）：

```
src/main/java/com/example/mini_wallet_hexagonalddd/
│
├─ MiniWalletHexagonaldddApplication.java  # Spring Boot 進入點，全專案唯一的 @SpringBootApplication
│
├─ domain/                        ═════════ 核心層：22 個類別，零框架依賴、不認識外層 ═════════
│  ├─ model/                          # 聚合根與值物件 ➔ 業務規則的唯一所在地
│  │  ├─ Wallet.java                    #【聚合根】create / restore / debit / credit / freeze ➔ 守護所有不變量；private 建構子，造不出不合法的錢包                                
│  │  ├─ Money.java                     #【值物件】金額 + 幣別，不可變；plus / minus / isPositive ➔ 小數位上限 2、幣別 trim + 大寫的規則收斂於此                             
│  │  └─ WalletStatus.java              #【列舉】ACTIVE / FROZEN，單向轉換、不提供解凍
│  │
│  ├─ exception/                      # 領域例外：語意明確、完全不認識 HTTP 狀態碼
│  │  ├─ WalletDomainException.java     #【抽象父類】web/advice 攔它就一次涵蓋所有 400
│  │  ├─ InvalidWalletIdException.java      # 錢包編號為空／空白
│  │  ├─ InvalidAmountException.java        # 金額為 null、非正數、小數位超過 2 位
│  │  ├─ CurrencyMismatchException.java     # 幣別為空、超過 10 碼、與錢包不一致
│  │  ├─ InsufficientBalanceException.java  # 餘額不足
│  │  ├─ WalletFrozenException.java         # 已凍結，禁止扣款／入帳
│  │  ├─ WalletAlreadyFrozenException.java  # 重複凍結
│  │  ├─ WalletAlreadyExistsException.java  # 錢包編號重複建立
│  │  └─ WalletNotFoundException.java       # 唯一對應 404 的例外
│  │
│  └─ port/                            # 埠（Ports）：核心對外的契約，介面一律放核心
│     ├─ in/                            # 輸入埠：由 application 實作、由 web 呼叫
│     │  ├─ CreateWalletUseCase.java      # 《interface》建立錢包（US-01）
│     │  ├─ DebitWalletUseCase.java       # 《interface》扣款（US-02）
│     │  ├─ CreditWalletUseCase.java      # 《interface》入帳（US-03）
│     │  ├─ FreezeWalletUseCase.java      # 《interface》凍結（US-04），只收 String walletId
│     │  ├─ GetWalletUseCase.java         # 《interface》查詢（US-05），只收 String walletId
│     │  ├─ CreateWalletCommand.java      # record：walletId / currency / initialBalance
│     │  ├─ DebitWalletCommand.java       # record：walletId / amount / currency
│     │  ├─ CreditWalletCommand.java      # record：walletId / amount / currency
│     │  ├─ WalletResult.java             # record：用例輸出的唯讀快照（非聚合本身）
│     │  └─ package-info.java             # Command / Result 刻意放核心：放 application 會讓 domain 反向依賴外層，違反六角架構最核心的規則
│     │                                    
│     └─ out/                           # 輸出埠：由 infrastructure 實作（依賴反轉關鍵處）
│        └─ WalletRepositoryPort.java     #《interface》findById / findByIdForUpdate / save / existsById，簽章只出現 domain 型別
│        
│
├─ application/                   ═════════ 用例協調層：1 個類別，認得介面但不認得 JPA / HTTP ═════════
│  ├─ service/
│  │  └─WalletApplicationService.java   # 實作 5 個輸入埠；@Transactional 畫交易邊界 ➔ 只做「取聚合 → 呼叫業務方法 → 存回」的編排，查詢用例為 readOnly、不加鎖
│  │
├─ infrastructure/                ═════════ 輸出配接器（Adapter）：4 個類別，把 out port 接上 MSSQL ═════════
│  └─ persistence/
│     ├─ JpaWalletRepositoryAdapter.java   # implements WalletRepositoryPort ➔ 依賴反轉成形處：介面在核心、實作在最外層
│     ├─ WalletJpaRepository.java          #《interface》extends JpaRepository 中 findByIdForUpdate 以 @Lock(PESSIMISTIC_WRITE) ➔ 序列化同一錢包的異動（AC-02.8）
│     ├─ WalletPersistenceMapper.java      # Entity ⇄ Domain 互轉（還原時重跑不變量檢核）
│     └─ entity/
│        └─ WalletJpaEntity.java           # @Entity → dbo.wallets；純持久化載體 ➔ 無業務方法、刻意不提供 setter
│   
│   
└─ web/                           ═════════ 輸入配接器（Adapter）：7 個類別，只管 HTTP 契約 ═════════
   ├─ controller/
   │  └─  WalletController.java            # 5 個端點；只依賴 5 個用例「介面」，不認識 WalletApplicationService 實作類別，freeze() 刻意不宣告 @RequestBody（AC-04.4）
   │
   ├─ dto/                               # HTTP 契約，只活在本層、不會進入用例
   │  ├─ CreateWalletRequest.java          # record：walletId / currency / initialBalance
   │  ├─ DebitWalletRequest.java           # record：amount / currency（須能承接 null）
   │  ├─ CreditWalletRequest.java          # record：amount / currency
   │  ├─ WalletResponse.java               # from(WalletResult)：balance 在此才固定 2 位小數、status 在此才由列舉攤平成字串
   │  ├─ ErrorResponse.java                # record：{"error": "..."}，400/404/500 共用
   │  └─ package-info.java
   │ 
   └─ advice/
      └─ GlobalExceptionHandler.java       # @RestControllerAdvice：領域例外 → HTTP 狀態碼 404 / 400 / 500 的決定全部集中在這一個檔案
```


| 層 | 類別數 | 對框架的依賴 |
|---|---|---|
| `domain/` | 22 | **零**。全層外部 import 只有 5 個 `java.*`：`BigDecimal`、`LocalDateTime`、`Locale`、`Objects`、`Optional` |
| `application/` | 1 | 僅 `@Service` / `@Transactional` 兩個註解 |
| `infrastructure/` | 4 | Spring Data JPA、Jakarta Persistence |
| `web/` | 7 | Spring Web MVC |
| 進入點 | 1 | Spring Boot |

> 前端測試控制台不在 `src/main/java`，位於 `src/main/resources/static/`（`index.html` / `app.js` / `styles.css`），以同源方式提供，本版不設定 CORS。

### 各層職責

| 層 | 路徑 | 職責 | 不可以做的事 |
|---|---|---|---|
| Domain | `domain/` | 業務規則與不變量（餘額、幣別、狀態機） | 不得 import 任何框架，也不得 import 外層套件 |
| Application | `application/service/` | 協調用例流程、管理交易邊界 | 不得認識 HTTP 或 JPA |
| Infrastructure | `infrastructure/persistence/` | 把 out port 接到真實資料庫 | 不得被核心反向依賴 |
| Web | `web/` | HTTP 契約、DTO 轉換、錯誤碼對應 | 不得放業務規則 |

`domain/port/out` 定義介面、由 `infrastructure` 實作，依賴方向因此被反轉：核心完全不知道 JPA 與 MSSQL 存在。

### 請求流程範例（以扣款 API 為例）

兩張圖搭配著看：**圖一**回答「一次請求從外面打進來、怎麼跑完再回去」，**圖二**回答「每一層裡面放了哪些類別與方法」。

#### 圖一：系統運作流程圖（一次請求的完整來回）

> 這張圖只回答一個問題：**一次 `POST /api/wallets/{walletId}/debit` 從外部打進來，到底依序經過哪些檔案、最後怎麼回去。**
> 去程 (1)→(8)、回程 (9)→(10)、失敗則走 (E)。至於「每一層內部放了什麼類別與方法」，看下面的圖二。

```mermaid
flowchart TB
    classDef classBox fill:#1f1f1f,stroke:#1f1f1f,color:#ffffff,font-family:monospace
    classDef noteText fill:none,stroke:none,color:#555555
    classDef dbBox fill:#f0f0f0,stroke:#999999,color:#333333

    CALLER["外部呼叫方<br/>static/ 測試控制台 · curl · Postman"]:::classBox

    subgraph W["web/ — Interfaces Layer（只管 HTTP 契約）"]
        WC["WalletController.debit()"]:::classBox
        WE["GlobalExceptionHandler"]:::classBox
    end

    subgraph AP["application/service/ — Application Layer（只管編排與交易）"]
        AS["WalletApplicationService.debit()<br/>@Transactional"]:::classBox
    end

    subgraph DM["domain/ — Domain Layer（業務規則的唯一所在地）"]
        WA["Wallet.debit(amount, currency)"]:::classBox
        MO["Money（Value Object）"]:::classBox
    end

    subgraph PO["domain/port/out — 輸出埠（介面放核心）"]
        PT{{"«interface» WalletRepositoryPort"}}:::classBox
    end

    subgraph IN["infrastructure/persistence/ — Infrastructure Layer（接上真實資料庫）"]
        AD["JpaWalletRepositoryAdapter"]:::classBox
        JR["WalletJpaRepository（@Lock 悲觀寫鎖）<br/>WalletPersistenceMapper（Entity ⇄ Domain）"]:::classBox
    end

    DB[("MSSQL dbo.wallets")]:::dbBox

    CALLER -->|"(1) 送出 HTTP POST /api/wallets/W900/debit（帶扣款金額與幣別）"| WC
    WC -->|"(2) DebitWalletRequest → DebitWalletCommand，再透過 DebitWalletUseCase 介面呼叫用例"| AS
    AS -->|"(3) 開啟交易後呼叫 findByIdForUpdate(walletId)，把這個錢包鎖到交易結束"| PT
    AD -->|"(4) implements【依賴反轉關鍵處：介面在核心、實作在最外層】"| PT
    AD -->|"(5) 轉交 Spring Data JPA，並以 Mapper 把 Entity 還原成 Wallet（還原時重跑不變量）"| JR
    JR -->|"(6) 實際下 SELECT（悲觀寫鎖）／UPDATE"| DB
    AS -->|"(7) 呼叫 wallet.debit(...)：未凍結 → 金額 > 0 → 幣別一致 → 餘額不為負"| WA
    WA -->|"(7a) 交給 Money 計算扣款後的新餘額"| MO
    AS -->|"(8) save(wallet) 存回異動後的聚合，方法正常結束才提交交易"| PT
    AS -->|"(9) 回傳 WalletResult（唯讀快照，不外洩聚合本身）"| WC
    WC -->|"(10) WalletResponse.from(...) → 200 JSON，balance 在此才固定 2 位小數"| CALLER
    WA -.->|"(E) 違反任一業務規則就拋領域例外，整段流程中斷"| WE
    WE -.->|"(E) 領域例外 → 404 / 400 與 error 訊息；交易整筆回滾，資料庫不留下半筆異動"| CALLER
```

對照三層式 MVC 版的同一張圖，差別主要有三處，但每一處都是關鍵：

| | 三層式 MVC | 本專案（六角 + DDD） |
|---|---|---|
| 業務規則寫在哪 | MVC 圖的步驟 (3)：`Service` 一次扛完檢查與改欄位 | 本圖步驟 (7)：全部收斂在 `Wallet` / `Money`，`Service` 只負責編排 |
| 箭頭方向 | 全程由上往下一條龍：`Controller → Service → Repository → DB` | 本圖步驟 (4) 由下往上：資料庫端實作核心定義的介面，核心不知道 MSSQL 存在 |
| 貫穿全程的物件 | `@Entity` 直接從資料庫貫穿到 JSON | 每層各自的型別：`Request → Command → Wallet → Entity`，回程再逐層轉回 |

#### 圖二：分層架構圖（每一層放了什麼）

> 下圖把「目錄結構」跟「一次請求實際怎麼跑」畫在一起，初階工程師可以對照著「專案結構」小節一起看。

```mermaid
flowchart TB
    classDef classBox fill:#1f1f1f,stroke:#1f1f1f,color:#ffffff,font-family:monospace
    classDef noteText fill:none,stroke:none,color:#555555
    classDef dbBox fill:#f0f0f0,stroke:#999999,color:#333333

    subgraph L1["1. web/ — Interfaces Layer"]
        A["WalletController"]:::classBox
        A2["- POST /api/wallets/{walletId}/debit<br/>- DebitWalletRequest → DebitWalletCommand（二轉）<br/>- WalletResult → WalletResponse（四轉，balance 固定 2 位小數）"]:::noteText
    end

    subgraph L2["2. application/service/ — Application Layer"]
        B["WalletApplicationService"]:::classBox
        B2["- @Transactional（管理交易邊界，失敗整筆回滾）<br/>- 編排：加鎖查出錢包 → 執行扣款 → 儲存錢包<br/>- 沒有任何業務判斷"]:::noteText
    end

    subgraph L3["3. domain/ — Domain Layer（純淨核心，零框架依賴）"]
        C["Wallet（Aggregate Root）"]:::classBox
        C2["- debit(BigDecimal amount, String currency)<br/>- 檢核順序：未凍結 → 金額 > 0 → 幣別一致 → 餘額不為負"]:::noteText
        D["Money（Value Object）"]:::classBox
        D2["- 金額小數位與幣別正規化規則"]:::noteText
    end

    subgraph L4["domain/port/out — 依賴反轉的介面"]
        E{{"«interface» WalletRepositoryPort"}}:::classBox
        E2["+ findByIdForUpdate(String)<br/>+ save(Wallet)"]:::noteText
    end

    subgraph L5["4. infrastructure/persistence/ — Infrastructure Layer"]
        F["JpaWalletRepositoryAdapter"]:::classBox
        H["WalletJpaRepository（悲觀寫鎖）<br/>WalletPersistenceMapper（Entity ⇄ Domain）"]:::classBox
        G[("MSSQL dbo.wallets")]:::dbBox
        F --> H
        H --> G
    end

    A -->|"(1) 透過 DebitWalletUseCase 介面呼叫用例（DebitWalletCommand）"| B
    B -->|"(2) findByIdForUpdate 取出聚合並獨占到交易結束"| E
    B -->|"(3) 呼叫領域模型執行業務行為 wallet.debit(...)"| C
    C --- D
    B -->|"(4) save 存回異動後的聚合"| E
    F -->|"(5) implements【依賴反轉關鍵處】"| E
```

重點：箭頭 (5) 由下往上——介面在核心、實作在最外層，所以把 MSSQL 換成 JDBC、MongoDB 或記憶體假實作，`domain/` 與 `application/` 一行都不用改。

---

## 測試

```bash
./mvnw test
```

**共 82 個測試**，分布如下：

| 測試 | 數量 | 性質 |
|---|---|---|
| `WalletTest`（聚合根） | 32 | 純單元，零框架 |
| `WalletApplicationServiceTest` | 16 | 用例流程，搭配 `InMemoryWalletRepository` 假實作 |
| `MoneyTest`（值物件） | 13 | 純單元，零框架 |
| `WalletControllerTest` | 13 | MockMvc 切片，驗證 HTTP 契約與錯誤碼 |
| `WalletPersistenceMapperTest` | 4 | Entity ⇄ Domain 轉換 |
| `WalletConcurrencyIntegrationTest` | 3 | **整合測試，直連本機 MSSQL** |
| `contextLoads` | 1 | Spring 組態可啟動 |

> **執行 `./mvnw test` 需要本機 MSSQL 正在運行。**
> 其中 4 個測試會連資料庫：3 個併發測試，以及 `contextLoads`（`@SpringBootTest` 啟動時 Hibernate 會因 `ddl-auto=update` 嘗試連線）。
> 剩下 **78 個測試不需要資料庫**，其中 45 個 domain 測試（`WalletTest` + `MoneyTest`）連框架都不碰，執行時間以毫秒計。

全部驗收標準（AC）與測試方法的對照表見 [specs/requirements.md](specs/requirements.md) §5。

### 測試資料清理

- **併發測試的 `TEST-*` 資料會自動清除**，不需人工介入。
- **人工驗證建立的錢包請自行清理**。建議先確認再刪：

```sql
-- 1. 先看要刪什麼
SELECT * FROM dbo.wallets WHERE wallet_id LIKE 'E2E-%';

-- 2. 確認無誤後刪除
DELETE FROM dbo.wallets WHERE wallet_id LIKE 'E2E-%';
```

> 這是**維運操作**，與 `requirements.md` §1「不提供硬刪除」的業務規則不衝突——
> 後者指的是「服務不對外開 DELETE 端點、刪除錢包不是一種可呼叫的業務動作」。

---

## 架構邊界檢查

三條指令都是「**無輸出即通過**」（`grep` 無命中時回傳碼為 `1`，看到 `exit=1` 才是對的）：

```bash
D=src/main/java/com/example/mini_wallet_hexagonalddd

# 1. domain/ 不得 import 任何框架
grep -rE "org\.springframework|jakarta\.persistence|com\.fasterxml|lombok" $D/domain/

# 2. domain/ 不得反向依賴外層（六角架構最核心的規則）
grep -rnE "^import com\.example\.mini_wallet_hexagonalddd\.(application|web|infrastructure)\." $D/domain/

# 3. application/ 不得依賴 web/ 或 infrastructure/
grep -rnE "^import com\.example\.mini_wallet_hexagonalddd\.(web|infrastructure)\." $D/application/
```

依賴方向矩陣的實測結果見 [specs/design.md](specs/design.md) §9.2。

---

## 文件導覽

| 文件 | 內容 |
|---|---|
| README.md | 本文件 — 專案總覽、技術棧、快速啟動、API 速覽、請求流程圖 |
| [specs/requirements.md](specs/requirements.md) | 功能規格：共通契約、5 個 US 與 25 條驗收標準（AC）、AC ↔ 測試對照表 |
| [specs/design.md](specs/design.md) | 技術設計：架構圖、API 契約、資料流程、資料模型分層、錯誤處理、併發控制、依賴矩陣 |
| [specs/tasks.md](specs/tasks.md) | 任務拆解與完成紀錄（T-01 ～ T-17） |
| [MVC-vs-HEXAGONAL.md](MVC-vs-HEXAGONAL.md) | 與三層式 MVC 的架構差異對照（依賴方向、轉換鏈、可測試性、取捨） |
| [CLAUDE.md](CLAUDE.md) | 給 Claude Code / AI 助手的專案慣例：分層規則、API 約定、架構流程圖產生慣例、測試與文件同步規則 |

> 新增或修改 use case 時，請依 [CLAUDE.md](CLAUDE.md)「架構流程圖產生慣例」在對應章節補一張同風格的 Mermaid 流程圖，
> 可直接複製上面「請求流程範例（以扣款 API 為例）」的**圖一（一次請求的完整來回）**與**圖二（每一層放了什麼）**當模板。
