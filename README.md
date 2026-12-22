# Mini Wallet — Hexagonal + DDD

以**六角架構（Hexagonal / Ports & Adapters）＋ DDD** 實作的微型錢包服務，支援錢包建立、扣款、入帳、凍結與查詢。

開發流程採 **SDD（規格驅動）＋ TDD**：先寫規格（[specs/](specs/)）→ 寫失敗測試 → 最小實作 → 重構。

> 本專案另有一份與三層式 MVC 的架構差異對照：**[MVC-vs-HEXAGONAL.md](MVC-vs-HEXAGONAL.md)**

---

## 技術棧

| 項目 | 版本 / 選型 |
|---|---|
| Java | 21 |
| Spring Boot | 4.2.1 |
| 持久化 | Spring Data JPA + Hibernate |
| 資料庫 | MSSQL，資料庫 `mini_wallet_hexagonal`、資料表 `dbo.wallets` |
| 測試 | JUnit 5 + AssertJ + Mockito；MockMvc 做 Web 切片、整合測試直連本機 MSSQL |
| 輔助 | Lombok（**僅限 `infrastructure/`、`web/`**，`domain/` 保持零依賴） |

---

## 快速開始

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

接著編輯該檔，填入你的密碼：

```properties
spring.datasource.password=你的密碼
```

> `src/main/resources/application-local.properties` 已列入 `.gitignore`。
> 主設定檔以 `spring.config.import=optional:classpath:/application-local.properties` 匯入它，
> 因此**即使這個檔案不存在，應用程式仍可啟動**（只是連不上資料庫）。

### 3. 啟動

```bash
./mvnw spring-boot:run
```

啟動後開啟 <http://localhost:8080/> 即為內建的測試控制台，可直接操作五個端點。

---

## API 端點

| 方法 | 路徑 | 說明 | 成功狀態碼 |
|---|---|---|---|
| `POST` | `/api/wallets` | 建立錢包 | `201` |
| `POST` | `/api/wallets/{walletId}/debit` | 扣款 | `200` |
| `POST` | `/api/wallets/{walletId}/credit` | 入帳 | `200` |
| `POST` | `/api/wallets/{walletId}/freeze` | 凍結（**不需 request body**） | `200` |
| `GET` | `/api/wallets/{walletId}` | 查詢 | `200` |

**共通約定**

- 金額一律使用 `BigDecimal`，有效小數位上限 **2** 位（`100.500` 接受、`100.005` 拒絕，**不四捨五入**）
- 回應的 `balance` 一律以 2 位小數輸出（`1000` → `1000.00`）
- 幣別自動正規化為 `trim()` + 大寫，不設白名單
- 錯誤一律回 `{"error": "<可讀訊息>"}`
- 查無錢包回 `404`，其餘業務錯誤回 `400`

請求與回應範例：

```bash
# 建立
curl -X POST http://localhost:8080/api/wallets \
  -H "Content-Type: application/json" \
  -d '{"walletId":"W900","currency":"TWD","initialBalance":1000}'
# → 201 {"walletId":"W900","currency":"TWD","balance":1000.00,"status":"ACTIVE","updatedAt":"..."}

# 扣款
curl -X POST http://localhost:8080/api/wallets/W900/debit \
  -H "Content-Type: application/json" \
  -d '{"amount":300,"currency":"TWD"}'
# → 200 {"walletId":"W900",...,"balance":700.00,...}

# 凍結（不送 body）
curl -X POST http://localhost:8080/api/wallets/W900/freeze
# → 200 {"walletId":"W900",...,"status":"FROZEN",...}
```

---

## 專案結構

依賴方向**只能由外向內**：`web` / `infrastructure` → `application` → `domain`。

```
src/main/java/com/example/mini_wallet_hexagonalddd/
├─ domain/              ← 核心，22 個類別，零框架依賴
│  ├─ model/              Wallet（聚合根）、Money（值物件）、WalletStatus
│  ├─ exception/          WalletDomainException + 8 個子類
│  └─ port/
│     ├─ in/              5 個用例介面 + Command / Result
│     └─ out/             WalletRepositoryPort（持久化介面）
├─ application/         ← 用例協調，1 個類別
│  └─ service/            WalletApplicationService（實作 5 個用例介面、管交易）
├─ infrastructure/      ← 驅動配接器，4 個類別
│  └─ persistence/        JpaWalletRepositoryAdapter（實作 out port）、Entity、Mapper
└─ web/                 ← 驅動配接器，7 個類別
   ├─ controller/         WalletController
   ├─ dto/                Request / Response DTO
   └─ advice/             GlobalExceptionHandler（集中轉譯錯誤）
```

各層職責：

| 層 | 職責 | 不可以做的事 |
|---|---|---|
| `domain/` | 業務規則與不變量（餘額、幣別、狀態機） | 不得 import 任何框架，也不得 import 外層套件 |
| `application/` | 協調用例流程、管理交易邊界 | 不得認識 HTTP 或 JPA |
| `infrastructure/` | 把 out port 接到真實資料庫 | 不得被核心反向依賴 |
| `web/` | HTTP 契約、DTO 轉換、錯誤碼對應 | 不得放業務規則 |

> 每個套件都附有 `package-info.java`，以 Javadoc 記載該層職責與依賴規則。

---

## 測試

```bash
./mvnw test
```

**共 82 個測試**，分布如下：

| 測試 | 數量 | 性質 |
|---|---|---|
| `WalletTest`（聚合根） | 32 | 純單元，零框架 |
| `WalletApplicationServiceTest` | 16 | 用例流程，搭配 In-Memory Fake Repository |
| `MoneyTest`（值物件） | 13 | 純單元，零框架 |
| `WalletControllerTest` | 13 | MockMvc 切片，驗證 HTTP 契約 |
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

# 2. domain/ 不得反向依賴外層
grep -rnE "^import com\.example\.mini_wallet_hexagonalddd\.(application|web|infrastructure)\." $D/domain/

# 3. application/ 不得依賴 web/ 或 infrastructure/
grep -rnE "^import com\.example\.mini_wallet_hexagonalddd\.(web|infrastructure)\." $D/application/
```

---

## 文件導覽

| 文件 | 內容 |
|---|---|
| [specs/requirements.md](specs/requirements.md) | 功能規格：共通契約、5 個 US 與 25 條驗收標準（AC）、AC ↔ 測試對照表 |
| [specs/design.md](specs/design.md) | 技術設計：架構圖、API 契約、資料流程、錯誤處理、併發控制、依賴矩陣 |
| [specs/tasks.md](specs/tasks.md) | 任務拆解與完成紀錄（T-01 ～ T-17） |
| [MVC-vs-HEXAGONAL.md](MVC-vs-HEXAGONAL.md) | 與三層式 MVC 的架構差異對照 |
