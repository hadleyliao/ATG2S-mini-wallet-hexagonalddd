# 任務拆解清單（Tasks）

> **維護原則**：本文件（`specs/requirements.md`、`specs/design.md`、`specs/tasks.md`）會隨專案演進更新，實作或規格調整時需同步回寫，確保規格與程式碼一致。
> **範圍原則**：單次對話只處理**一個 Task（T-xx）**，禁止順手重構未提及的既有檔案；其餘想法一律回寫到本清單，不直接寫入程式碼。
> **測試指令**：`./mvnw test`（每個 Task 的完成定義都包含「全部測試通過」）。

---

## 階段一：規格與骨架（0% → 15%）

- [x] **T-01 建立規格文件**
  - 產出：`specs/requirements.md`、`specs/design.md`、`specs/tasks.md`
  - 完成定義：三份文件已對齊前端測試控制台契約，且 Q1–Q13 決策已回寫（404、201、小數 2 位、幣別正規化、悲觀鎖、不做冪等、同源靜態資源、環境變數）

- [x] **T-02 建立六角架構目錄骨架**（2026-12-21 完成）
  - 對應：`design.md` §1.1
  - 產出：15 個 `package-info.java`，宣告 `domain/{model,exception,port/in,port/out}`、`application/{dto,service}`、`infrastructure/{persistence,persistence/entity}`、`web/{controller,dto,advice}` 與四個層根套件，並以 Javadoc 記載各層職責與依賴規則
  - 備註：原先一併建立的 `infrastructure/config/` 已於 2026-12-21 移除——Bean 全部以 Spring 元件掃描（`@Service` / `@Component`）組裝，不需要 Config 類別，留著就是空殼
  - 完成定義：`./mvnw test-compile` 通過；`design.md` §9 架構邊界檢查通過（`domain/` 無框架 import）
  - 備註：`contextLoads` 綠燈改列為 T-03 完成定義（需先有 DataSource），故本項不以 `./mvnw test` 為驗證標準

- [x] **T-03 資料庫連線與啟動設定**（2026-12-21 完成）
  - 對應：`design.md` §7、`requirements.md` §4.4
  - 產出：`src/main/resources/application.properties`（連線與 JPA 設定）、`src/main/resources/application-local.properties`（僅密碼、不入版控）、專案根目錄 `application-local.properties.example`（範本檔，可入版控、不進 classpath）、`.gitignore` 新增排除規則
  - 連線基準：`jdbc:sqlserver://localhost:1433;databaseName=mini_wallet_hexagonal;encrypt=true;trustServerCertificate=true`、使用者 `wallet_user`
  - 機敏資訊處理：密碼單獨置於 `application-local.properties`（`.gitignore` 已排除），由 `application.properties` 的 `spring.config.import=optional:classpath:/application-local.properties` 自動匯入；不需環境變數、不需切換 profile，`./mvnw test` 與 `./mvnw spring-boot:run` 皆自動生效
  - 完成定義：`./mvnw test` 的 `contextLoads` 綠燈且 HikariCP 實際連線成功；明文密碼未進入任何版控檔案
  - 備註 1：**本專案使用專屬資料庫 `mini_wallet_hexagonal`**，與 MVC 對照版的 `mini_wallet` 完全隔離，兩邊資料互不污染
  - 備註 2：`dbo.wallets` 資料表尚未建立——`ddl-auto=update` 需要有 `@Entity` 才會建表，本階段尚無 Entity，故**建表驗證移至 T-10**

- [x] **T-04 放置前端測試控制台（同源）**（2026-12-21 完成）
  - 對應：`requirements.md` §4.3
  - 產出：`src/main/resources/static/` 下的 `index.html`、`app.js`、`styles.css`（取自 MVC 對照版，MD5 位元組一致）
  - 完成定義：啟動後 `/`、`/index.html`、`/app.js`、`/styles.css` 皆回 `200` 且 Content-Type 正確（Spring Boot 自動以 `static/index.html` 作為歡迎頁），同源、無需 CORS
  - 文案調整（2026-12-21）：標題改為「Mini Wallet Hexagonal+DDD 測試控制台」、徽章改為「專案 A 驗證用」，以便與 MVC 對照版同時展示時辨識。**僅改顯示文字，未動任何 `fetch` 呼叫與欄位契約**
  - 清理（2026-12-21）：移除 Spring Initializr 產生但用不到的空 `src/main/resources/templates/` 目錄

---

## 階段二：Domain 核心與 TDD（15% → 40%）

- [x] **T-05 Domain 測試（紅燈）**（2026-12-21 完成）
  - 對應 AC：AC-01.1、AC-01.3、AC-01.4、AC-01.5、AC-02.1~02.6、AC-03.1~03.5、AC-04.1、AC-04.2
  - 產出：`MoneyTest`（12 個測試）、`WalletTest`（27 個測試，以 `@Nested` 依 US 分組），純 JUnit 5 + AssertJ、零框架依賴、不需資料庫
  - 一併產出類別骨架（方法先拋 `UnsupportedOperationException`，讓測試能編譯並跑出「真紅燈」而非編譯錯誤）：`Wallet`、`Money`、`WalletStatus`、`WalletDomainException` 與 6 個子類別例外
  - 必含邊界：`null`／零／負數金額、小數位溢位 `100.005`、幣別空值／大小寫／長度超限、餘額不足、凍結禁止異動、重複凍結
  - 完成定義（已達成）：`./mvnw test` 顯示 `Tests run: 40, Failures: 12, Errors: 27`——39 個 Domain 測試全紅、失敗原因皆為「T-06 尚未實作」，`contextLoads` 仍綠

- [x] **T-06 實作 Domain Model 與例外（綠燈 → 重構）**（2026-12-21 完成）
  - 對應：`design.md` §4、§5
  - 產出：`domain/model/{Wallet,Money,WalletStatus}`、`domain/exception/*`（共 7 個例外類別）
  - 實作決策：
    - 檢核順序：**未凍結（最優先）** → 金額 > 0 → 幣別一致 → 餘額不為負。凍結是帳戶層級狀態，凍結戶的任何請求一律先回凍結錯誤（2026-12-21 依實際銀行業務語意調整，**刻意與 MVC 對照版不同**：MVC 版先驗金額再驗凍結）。錯誤訊息文字仍與 MVC 版對齊
    - `Wallet.restore()` 套用與 `create()` 相同的不變量檢核，資料表被改壞也組不出不合法聚合；`status` / `updatedAt` 為 null 視為程式錯誤（拋 `NullPointerException`）而非業務違規
    - 小數位以 `stripTrailingZeros()` 取有效位數：`100.500` 可接受、`100.005` 拒絕（已回寫 `requirements.md` §2）
    - 幣別以 `toUpperCase(Locale.ROOT)` 正規化，避免土耳其語 I 的地區性問題
  - 重構階段補測：`Money` 尾端補零、`Wallet.restore()` 不變量檢核共 2 個測試
  - 完成定義（已達成）：`./mvnw test` → `Tests run: 43, Failures: 0, Errors: 0`，`BUILD SUCCESS`；`domain/` 零框架 import（`design.md` §9 檢查通過）

- [x] **T-07 定義 Port 介面**（2026-12-21 完成）
  - 對應：`design.md` §1.1
  - 產出：`domain/port/in/` 五個用例介面 + 三個 Command + `WalletResult`；`domain/port/out/WalletRepositoryPort`
  - 規格矛盾修正：原本規定 Port 放 `domain/port/in` 但 Command / Result 放 `application/dto`，兩者無法並存——那會讓 `domain` 反向依賴 `application`。已將 Command / Result 移入 `domain/port/in`（它們是埠契約的一部分），並**移除空的 `application/dto/` 套件**
  - `WalletRepositoryPort` 提供兩種讀取：`findById`（唯讀查詢，不加鎖）與 `findByIdForUpdate`（異動前取得獨占存取權，對應 AC-02.8）；核心只表達「我要獨占地修改」，用什麼鎖是 infrastructure 的細節
  - 完成定義（已達成）：介面只出現 domain 型別與 Java 標準型別，無 JPA／HTTP／Spring 概念；`./mvnw test` → `Tests run: 46, Failures: 0`

---

## 階段三：Application 用例與 TDD（40% → 60%）

- [x] **T-08 Application 用例測試（紅燈，搭配 In-Memory Fake Port）**（2026-12-21 完成）
  - 對應 AC：AC-01.1、AC-01.2、AC-02.1、AC-02.4、AC-02.5、AC-02.7、AC-03.1、AC-03.6、AC-04.1、AC-04.2、AC-04.3、AC-05.1、AC-05.2，以及 `requirements.md` §4.2（冪等行為見證）
  - 產出：`InMemoryWalletRepository`（測試用 Fake，含 `saveCount` / `findByIdCount` / `findByIdForUpdateCount` 呼叫統計）、`WalletApplicationServiceTest`（16 個測試，依 US 分 5 組）
  - 一併產出：`WalletNotFoundException`、`WalletAlreadyExistsException`，以及 `WalletApplicationService` 骨架（方法先拋 `UnsupportedOperationException`，讓測試跑出真紅燈）
  - 必含案例（皆已涵蓋）：重複建立被拒且既有餘額不變、**查無錢包／凍結／餘額不足時 `saveCount` 為 0（失敗絕不存檔）**、連送兩次相同扣款 → 餘額被扣兩次（鎖住「本版不保證冪等」的已知行為）
  - 額外驗證 `design.md` §6 的讀取策略：異動用例只呼叫 `findByIdForUpdate`（加鎖）、查詢用例只呼叫 `findById`（不加鎖、不存檔）——不必連資料庫就能驗證鎖策略有被正確選用
  - 完成定義（已達成）：`./mvnw test` → `Tests run: 62, Failures: 8, Errors: 8`，16 個用例測試全紅、45 個 Domain 測試維持綠燈；**整組用例測試不需要資料庫也不需要 Spring context，0.2 秒跑完**（綠燈歸 T-09）

- [x] **T-09 實作 Application 用例協調**（2026-12-21 完成）
  - 對應：`design.md` §3、§6
  - 產出：`application/service/WalletApplicationService`（類別層 `@Transactional` 為寫入交易邊界，`get` 覆寫為 `@Transactional(readOnly = true)`）
  - 實作決策：建立錢包時**先由聚合根驗證輸入、再查重複編號**（與 MVC 對照版順序相反）。理由是 `existsById(null)` 在 JPA 會拋 `InvalidDataAccessApiUsageException` 變成 500；先驗證可讓非法輸入穩定得到 400
  - 實作決策：`@Service` 不在本階段掛上。實測確認掛了會讓 `contextLoads` 紅燈（`WalletRepositoryPort` 尚無實作者），故 Bean 組裝與 Adapter 同時完成，見 T-10
  - 重構階段：移除把 `Optional` 當參數傳的輔助方法，改為 `walletNotFound(walletId)` 工廠方法
  - 完成定義（已達成）：`./mvnw test` → `Tests run: 62, Failures: 0, Errors: 0`，16 個用例測試由紅轉綠；`application/` 只依賴 `domain/` 與 Spring 的 `@Transactional`

---

## 階段四：Adapter 與組裝（60% → 80%）

- [x] **T-10 實作 Persistence Adapter**（2026-12-21 完成）
  - 對應：`design.md` §4.1、§6
  - 產出：`WalletJpaEntity`（`@Table(name="wallets", schema="dbo")`）、`WalletJpaRepository`（含 `@Lock(PESSIMISTIC_WRITE)` 查詢方法）、`WalletPersistenceMapper`、`JpaWalletRepositoryAdapter`，並在 `WalletApplicationService` 補上 `@Service` 完成 Bean 組裝（T-09 刻意延後的部分）
  - 實作決策：
    - `WalletJpaEntity` **不提供 setter**，每次存檔由 Mapper 建立新實例，避免被當成可隨手改動的「錢包」
    - `WalletJpaEntity` **不掛 `@PrePersist` / `@PreUpdate`**。MVC 對照版把「異動要更新時間戳記」寫在 Entity 的生命週期回呼裡，等於業務規則落在持久層；本版 `updatedAt` 由聚合根自己維護，Entity 只負責寫入
    - `status` 在 Entity 是 `String`、在 domain 是列舉，由 Mapper 雙向轉換，讓「Entity 不等於 Domain Model」看得見
    - `WalletPersistenceMapper` 為無狀態純函式，採靜態方法、不註冊成 Bean
    - 悲觀鎖以 `@Lock(PESSIMISTIC_WRITE)` + `@Query` 明確宣告，不靠覆寫 `findById` 的隱性行為
    - `save()` 走 JPA merge（主鍵為指定值，Spring Data 判定為非新物件），建立錢包時會多一次 SELECT。**已確認維持現狀**，不為此引入 `EntityManager.persist()` 分流而增加複雜度
  - 完成定義（已達成）：
    - `WalletPersistenceMapperTest` 4 個測試通過（含「資料表餘額被改壞時還原會被不變量擋下」）
    - `./mvnw test` → `Tests run: 66, Failures: 0, Errors: 0`；`contextLoads` 首次在**完整 Bean 圖**下通過
    - MSSQL `mini_wallet_hexagonal` 已自動建出 `dbo.wallets`，欄位經 `sqlcmd` 核對與 `design.md` §4.1 完全一致（`wallet_id varchar(64)`、`currency varchar(10)`、`balance numeric(19,2)`、`status varchar(20)`、`updated_at datetime2`，皆 NOT NULL）
    - `domain/` 未因此被加入任何註解（架構邊界檢查通過）

- [x] **T-11 實作 Web Adapter 與例外轉譯**（2026-12-21 完成）
  - 對應：`design.md` §2、§5；AC-04.4
  - 產出：`WalletController`（5 個端點，**freeze 不宣告 `@RequestBody`**）、`web/dto/*`、`GlobalExceptionHandler`
  - 必含：`201` 建立、`200` 其餘成功、`400`／`404`／`500` 統一 `{"error":"..."}`、JSON 格式錯誤轉譯、`500` 不外洩堆疊與 SQL
  - **不處理**：資料表 `status` 欄位被手動改成非法字串（`WalletStatus.valueOf` 會拋 `IllegalArgumentException` → 500）。這屬於資料被外力改壞的情境，非本版重點，不另外加對應規則
  - 實作決策：
    - Controller 建構子注入**五個用例介面**，不認識 `WalletApplicationService` 這個實作類別
    - Controller 內**沒有任何業務判斷**（沒有 if 檢查餘額或狀態），只做二轉、呼叫用例、四轉
    - 全域例外處理器攔 `WalletDomainException` 父型別一次涵蓋所有 400 情境，`WalletNotFoundException` 由更具體的方法接成 404
    - catch-all 刻意攔 `RuntimeException` 而非 `Exception`：Spring MVC 的 405／415 屬受檢的 `ServletException`，攔了會把它們通通變成 500
  - 完成定義（已達成）：`WalletControllerTest` 11 個 MockMvc 測試全數通過，涵蓋 `201`／`200`／`400`／`404`／`405`／`500`、freeze 無 body（AC-04.4）、JSON 格式錯誤、500 不外洩堆疊與 SQL，以及以 `ArgumentCaptor` 驗證「Request DTO → Command」的二轉；`./mvnw test` → `Tests run: 77, Failures: 0, Errors: 0`

- [x] **T-12 併發扣款整合測試**（2026-12-21 完成）
  - 對應 AC：AC-02.8、AC-01.2（併發建立）；`design.md` §6
  - 產出：`WalletConcurrencyIntegrationTest`（`@SpringBootTest`，連真實 MSSQL，3 個測試）
    - 同時扣 600 × 2（餘額 1000）→ 只有一筆成功、另一筆 `InsufficientBalanceException`、最終餘額 `400.00`
    - 同時扣 400 × 2（餘額 1000）→ 兩筆都成功、最終餘額 `200.00`（驗證無遺失更新）
    - 同時建立同一錢包 × 2 → 只成功一次，另一筆為 `WalletAlreadyExistsException` 或 `DataIntegrityViolationException`（皆可轉 400，不得是 500）
  - 刻意**不**在測試上掛 `@Transactional`：必須讓兩條執行緒各自開啟真實交易並提交，否則鎖不會被觸發，測試會變成假保證
  - 測試夾具以唯一 `TEST-<uuid>` 編號建立、`@AfterEach` 自行移除資料列（**屬測試夾具清理，與「不提供硬刪除錢包」的業務規則無關**），資料庫維持乾淨
  - **鎖有效性的反證**：實際將 `@Lock(PESSIMISTIC_WRITE)` 暫時移除後重跑，立刻重現 `design.md` §6 的失效情境——同時扣 600 × 2 **兩筆都成功**（超扣），同時扣 400 × 2 餘額停在 `600.00` 而非 `200.00`（遺失更新）。還原註解後恢復全綠
  - Hibernate 實際發出的 SQL 已確認含鎖提示：`dbo.wallets wje1_0 with (updlock, holdlock, rowlock)`
  - 完成定義（已達成）：`./mvnw test` → `Tests run: 80, Failures: 0, Errors: 0`

---

## 階段五：端對端驗證與規格回顧（80% → 95%）

- [x] **T-13 端對端驗證**
  - 產出：以 curl smoke test 逐一驗證 5 個端點，並核對 MSSQL `dbo.wallets` 實際資料
  - 完成定義：每個端點附「請求 → 實際狀態碼 → 回應 JSON → DB 實際值」對照紀錄
  - 驗證方式（2026-12-22）：服務由 IDE 啟動（`MiniWalletHexagonaldddApplication`，埠 8080），以 `curl` 連跑 18 個情境，再以 `sqlcmd` 核對 `dbo.wallets`。驗證錢包編號 `E2E-01`（不與使用者手動測試留下的 `W001` 衝突，後者依裁示保留為展示資料）

### T-13 端對端對照表（實測結果）

| # | 情境 | 請求 | 狀態碼 | 回應 JSON（節錄） | 對應 AC |
|---|---|---|---|---|---|
| 01 | 建立錢包（幣別小寫 `twd`） | `POST /api/wallets` `{"walletId":"E2E-01","currency":"twd","initialBalance":1000}` | **201** | `{"walletId":"E2E-01","currency":"TWD","balance":1000.00,"status":"ACTIVE",...}` | AC-01.1 / AC-01.5 |
| 02 | 查詢錢包 | `GET /api/wallets/E2E-01` | 200 | `{"balance":1000.00,"status":"ACTIVE",...}` | AC-05.1 |
| 03 | 重複建立同一錢包 | `POST /api/wallets` 同一 `walletId` | 400 | `{"error":"錢包已存在: E2E-01"}` | AC-01.2 |
| 04 | 入金 500 | `POST /api/wallets/E2E-01/credit` `{"amount":500,"currency":"TWD"}` | 200 | `{"balance":1500.00,...}` | AC-03.1 |
| 05 | 扣款 300 | `POST /api/wallets/E2E-01/debit` `{"amount":300,"currency":"TWD"}` | 200 | `{"balance":1200.00,...}` | AC-02.1 |
| 06 | 扣款 `100.500`（有效小數 2 位，接受） | `.../debit` `{"amount":100.500,...}` | 200 | `{"balance":1099.50,...}` | AC-02.6 |
| 07 | 扣款 `100.005`（小數位溢出，拒絕） | `.../debit` `{"amount":100.005,...}` | 400 | `{"error":"金額小數位不可超過 2 位：100.005"}` | AC-02.6 |
| 08 | 扣款金額為負 | `.../debit` `{"amount":-50,...}` | 400 | `{"error":"扣款金額必須大於 0"}` | AC-02.2 |
| 09 | 扣款金額為零 | `.../debit` `{"amount":0,...}` | 400 | `{"error":"扣款金額必須大於 0"}` | AC-02.2 |
| 10 | 扣款幣別不符 | `.../debit` `{"amount":10,"currency":"USD"}` | 400 | `{"error":"扣款幣別與錢包幣別不一致"}` | AC-02.3 |
| 11 | 扣款餘額不足 | `.../debit` `{"amount":999999,...}` | 400 | `{"error":"餘額不足"}` | AC-02.5 |
| 12 | JSON 格式錯誤 | `.../debit` `{"amount":}` | 400 | `{"error":"請求格式不正確"}` | （非 AC：design.md §5） |
| 13 | 凍結錢包（**無請求 body**） | `POST /api/wallets/E2E-01/freeze` | 200 | `{"balance":1099.50,"status":"FROZEN",...}` | AC-04.1 |
| 14 | 凍結後扣款（金額負、幣別也錯） | `.../debit` `{"amount":-999,"currency":"XXX"}` | 400 | `{"error":"錢包已凍結，禁止扣款"}` | AC-02.4 |
| 15 | 凍結後入金 | `.../credit` `{"amount":100,"currency":"TWD"}` | 400 | `{"error":"錢包已凍結，禁止入帳"}` | AC-03.4 |
| 16 | 重複凍結 | `POST /api/wallets/E2E-01/freeze` | 400 | `{"error":"錢包已經是凍結狀態"}` | AC-04.2 |
| 17 | 查詢不存在錢包 | `GET /api/wallets/NO-SUCH-999` | **404** | `{"error":"找不到錢包: NO-SUCH-999"}` | AC-05.2 |
| 18 | 扣款不存在錢包 | `POST /api/wallets/NO-SUCH-999/debit` | **404** | `{"error":"找不到錢包: NO-SUCH-999"}` | AC-02.7 |

**情境 14 是「凍結優先」的關鍵證據**：請求同時犯了三個錯（已凍結、金額負數、幣別不符），回應回的是凍結錯誤而非金額錯誤，證實 `Wallet.debit()` 第一行的 `requireNotFrozen()` 確實先於其他檢核生效。

**驗證過程發現並修正的問題（回應小數位）**：初次實測時，情境 01 回 `"balance":1000`、情境 06 回 `"balance":1099.500`（三位）。原因是 `BigDecimal` 減法會取兩者較大的 scale（`1200.00 - 100.500 = 1099.500`），而建立時的 `initialBalance` 是直接從 JSON 解出來的 scale=0。數值始終正確（DB 欄位 `numeric(19,2)` 保證入庫值），僅「寫入後立即回應」會露出原始 scale。

裁示採選項 (b)：在 `web/dto/WalletResponse.from()` 加 `setScale(2, RoundingMode.UNNECESSARY)`，**格式化責任放在最外層配接器，領域層一行未改**。跟著補了 2 個測試（先紅燈後綠燈），且因 `jsonPath().value()` 是數值比較抓不到 scale 差異，改以斷言原始 JSON 字串 `"balance":1099.50,"status"` 驗證。

修正後於 8081 埠另起實例複驗（錢包 `E2E-03`）：建立回 `1000.00`、扣 `100.500` 回 **200** 且餘額 `899.50`、扣 `100.005` 仍回 **400** 拒絕、入金 `0.01` 得 `899.51`。**檢核邏輯完全未受影響，只改呈現**。

**DB 實際值核對**（`sqlcmd` 查 `dbo.wallets`，於 smoke test 完成後）：

```
wallet_id  currency  balance   status   updated_at
E2E-01     TWD       1099.50   FROZEN   2026-12-22 14:18:19.6611153
W001       TWD        500.00   FROZEN   2026-12-21 17:53:03.8179946
```

與情境 13 的回應 `balance=1099.50 / status=FROZEN / updatedAt` 逐字相符。所有被拒絕的請求（情境 07–12、14–16）**均未在 DB 留下任何變更**，證實例外路徑的交易回滾正常。

- [x] **T-14 AC 逐條回顧與規格回寫**
  - 產出：`requirements.md` **§5 AC 通過證據對照表**（25 條，含測試層級 D/A/W/I/E2E 標註）+ **§5.1 不對應 AC 的額外測試**（契約防護）
  - 完成定義：無未覆蓋的 AC；實作期間的任何契約調整已同步回寫規格
  - 覆蓋率（2026-12-22）：`requirements.md` 共 **25** 條 AC，測試中引用 **25** 條，**完全對上、零缺口**
  - 本任務找出並修正的問題：
    1. **T-13 對照表的 AC 編號標錯 6 處**（測試檔本身都正確）：#08/#09 金額非正數 `AC-02.3` → **`AC-02.2`**；#10 幣別不符 `AC-02.5` → **`AC-02.3`**；#11 餘額不足 `AC-02.2` → **`AC-02.5`**；#16 重複凍結 `AC-04.3` → **`AC-04.2`**；#18 扣款不存在錢包 `AC-05.2` → **`AC-02.7`**；#12 JSON 格式錯誤原標 `AC-02.7`，實為「非 AC」（屬 design.md §5 錯誤處理策略，並非驗收標準）
    2. **測試方法名混入簡體字**：`回應整數餘額補满2位`（满）→ `回應整數餘額補滿2位`（滿）。已全專案掃過 36 個常見簡體字，無其他混入
  - 驗證方式：以 `grep` 抽出表中所有被引用的測試方法名，與 `src/test/` 實際存在的方法名 `comm -23` 比對，確認**無任何指向不存在方法的假證據**

---

## 階段六：架構邊界檢查與專案收尾（95% → 100%）

- [x] **T-15 架構邊界與依賴檢查**
  - 對應：`design.md` §9（本任務已改寫為 §9.1 指令、§9.2 依賴矩陣、§9.3 MVC 對照）
  - 完成定義：`domain/` 無 Spring／JPA／Jackson／Lombok import；`./mvnw test` 全綠
  - 檢查結果（2026-12-22）：
    - **四項禁止 import 皆 0 命中**。`domain/` 27 個檔案的全部外部 import 只有 5 個，且**全是 JDK**：`BigDecimal`、`LocalDateTime`、`Locale`、`Objects`、`Optional`
    - **依賴方向矩陣右上三角全為零**（見 §9.2）。特別是 `web → application` 為 **0**：控制器只 import `domain/port/in` 的五個用例介面，全專案唯一提到 `WalletApplicationService` 的地方是說明此事的註解
    - 無死碼：35 個主程式類別中，僅 `JpaWalletRepositoryAdapter`、`GlobalExceptionHandler` 查無引用者，而這正是它們由註解接線、沒有任何檔案 import 實作類別名的證明
    - 無空殼套件（只含 `package-info.java`）、無空目錄
    - `./mvnw test`：**Tests run: 82, Failures: 0, Errors: 0**
  - 本任務找出並修正的問題：**§9 原本寫的檢查指令是壞的**。`src/main/java/**/domain/` 的 `**` 在未開 `globstar` 的 bash 不會展開，grep 回 `No such file or directory`；因規格寫「須無輸出」，**照做的人會把錯誤訊息誤判成通過**。已改寫為寫滿完整路徑的三條指令並實測（皆回 `exit=1` = 無命中 = 通過）
  - 額外核實（上輪承諾）：`design.md` §8 的 7 處 AC 引用逐條核對 `requirements.md` 原文，**全部正確、無需修正**

- [x] **T-16 測試資料處理**
  - 裁示（2026-12-22）：**維持現狀，只補說明**——不新增任何腳本或額外資料庫，避免為了一次性清理而增加專案複雜度
  - 實際做法（分兩種資料處理）：
    1. **自動化測試資料（`TEST-*`）——已自清，無需人工**：`WalletConcurrencyIntegrationTest` 以 `@BeforeEach` 產生 `"TEST-" + UUID` 唯一編號，`@AfterEach` 移除本次自己建的資料列。每次 `./mvnw test` 跑完不會留下任何殘留
    2. **人工驗證資料（`E2E-*`）——用完手動清掉**：本任務已清除 T-13 產生的 `E2E-01`、`E2E-02`、`E2E-03` 共 3 筆（`DELETE ... WHERE wallet_id IN (...)`，明確列舉編號、不用萬用字元）；**`W001` 依裁示保留為展示資料**（500.00 TWD / FROZEN，時間戳記未變）
  - 規格矛盾修正：原完成定義寫「不以硬刪除資料列的方式清理，以免違反 `requirements.md` §1」，是把**業務規則**與**維運操作**混為一談。§1 原文是「不提供硬刪除」——指服務不對外開 DELETE 端點、刪除錢包不是可呼叫的業務動作，並未約束測試夾具或 DBA 維運。已在 `requirements.md` §1 追加這條範圍澄清，讓規格自洽
  - 完成定義：驗證資料不殘留、展示資料完整；清理方式寫入 README（T-17）
  - 此刻 DB 狀態：`dbo.wallets` 僅 1 筆 `W001 | TWD | 500.00 | FROZEN`

- [x] **T-17 補齊 `README.md`**
  - 裁示（2026-12-22）：**拆成兩份文件**——`README.md` 只寫本專案獨立內容；與 MVC 的差異對照另寫 `MVC-vs-HEXAGONAL.md`，兩者職責分開更乾淨
  - 產出 1：**`README.md`**（205 行）——技術栈、快速開始（建庫 → `cp application-local.properties.example ...` 填密碼 → `./mvnw spring-boot:run`）、5 個 API 端點與共通約定、套件結構與各層職責表、測試指令與 82 個測試的分布、測試資料清理（承 T-16）、架構邊界檢查指令、文件導覽
  - 產出 2：**`MVC-vs-HEXAGONAL.md`**（255 行）——七個對照主題：①依賴方向（含四層矩陣、`domain` 僅 5 個 JDK import、`web → application` 為零）、②轉換鏈（一轉 DTO vs 二轉 Command）、③時間戳記歸屬（`@PreUpdate` vs 聚合根 `touch()`）、④刻意做不一樣的兩個行為（404 vs 400、凍結優先）、⑤變更影響面（`setScale` 一行修正）、⑥可測試性、**⑦公允的取捨**
  - 特別註記：§7「公允的取捨」誠實列出 MVC 的真實優點與六角架構的成本（5 個端點用了 34 個類別、用例介面各只有一個實作），並明記本專案是教學展示用途、真實專案應依業務複雜度決定
  - 完成定義：說明專案架構、目錄職責、測試指令、啟動步驟（含複製範本檔一步），並附上與三層式 MVC 版的差異對照說明
  - 文件內指令已逐條實測：三條邊界檢查指令皆回 `exit=1`；`domain` 外部依賴指令回 5 行；`setScale` 指令僅命中 1 處；README 三個 curl 範例實際打過（回應與文件逐字相符）；對照文件的凍結優先範例亦實測通過
  - curl 範例刻意改用 `W900` 而非 `W001`：`W001` 是保留的展示資料（已凍結），範例若用 `W001` 照著跑會撞 400；驗證用的 `W900` 已於驗證後清除

---

## 待辦池（想到但本版不做，避免過度設計）
- 交易流水表（ledger）與交易明細查詢端點
- 真正的冪等機制（`Idempotency-Key` + 請求去重表 + 業務單號）
- 樂觀鎖 `@Version` 與 `409 Conflict` 回應、重試退避
- 解凍、轉帳、錢包列表與分頁查詢
- 認證授權、稽核日誌、Domain Event、CQRS
- Swagger/OpenAPI、容器化、CI pipeline、ArchUnit 自動化架構測試
