# 三層式 MVC vs 六角架構 + DDD — 架構差異對照

本文件比較兩個**功能完全相同**的錢包服務實作：

| | 專案 | 架構 | 啟動埠號 | 資料庫 |
|---|---|---|---|---|
| **專案代號#6** | `mini-wallet-hexagonalddd`（本專案） | 六角架構 + DDD | **8080** | `mini_wallet_hexagonal` |
| **專案代號#3** | `mini-wallet-mvc` | 三層式 + MVC | **8081** | `mini_wallet` |

兩邊的 API 契約、前端測試控制台、狀態機（`ACTIVE` / `FROZEN`）都一致，資料庫各自獨立。
**差異純粹來自架構，不是功能多寡。**

---

## 同時啟動兩個專案（埠號已錯開，不必互相關閉）

兩個專案都是 Spring Boot，預設埠號都是 8080。若兩邊都不指定，先啟動的會佔住 8080，後啟動的會直接啟動失敗：

```
***************************
APPLICATION FAILED TO START
***************************

Description:

Web server failed to start. Port 8080 was already in use.
```

因此 `mini-wallet-mvc` 已在 `application.properties` 固定 `server.port=8081`，本專案維持預設 8080。**兩個專案可以同時 Run，瀏覽器開兩個分頁並排比較，不需要先關掉其中一個。**

| 版本 | 測試控制台 | 資料庫 | 埠號來源 |
|---|---|---|---|
| 六角架構 + DDD 版 （本專案） | http://localhost:8080/index.html | `mini_wallet_hexagonal` | 於`application.properties`用 Spring Boot 預設 `server.port=8080` |
| 三層式 + MVC 版 | http://localhost:8081/index.html | `mini_wallet` | 於`application.properties`改為 `server.port=8081` |

兩邊的測試控制台頁面上方都有「API Base URL」欄位，預設值已分別填成各自的埠號，直接用即可；要讓某一邊的前端打到另一邊的後端做對照時，手動改這個欄位就行。

兩個資料庫完全隔離（`mini_wallet_hexagonal` vs `mini_wallet`），同時啟動不會互相污染資料。

> 若仍遇到 `Port 8080 was already in use`，表示有舊的程序沒關乾淨。在 VS Code 以 `Shift + F5`（或除錯工具列的紅色方塊 ■）停止，或查出佔用者：
> ```powershell
> netstat -ano | findstr :8080
> tasklist /FI "PID eq <PID>"
> taskkill /PID <PID> /F
> ```

---

## 一眼看懂

| 比較項 | 三層式 + MVC | 六角架構 + DDD |
|---|---|---|
| 依賴鏈 | `Controller → Service → Repository`，一路指向**實作類別** | `Controller → 用例介面 ← Service`，實作在執行期注入 |
| 業務規則放哪 | Service（搭配 Entity 的 getter/setter） | **聚合根 `Wallet`**，Service 只做協調 |
| 核心能否脫離框架 | 不能（Service 綁 Spring／JPA） | **能**，`domain/` 零框架依賴 |
| DTO 轉換 | 一次（JSON → Request DTO，直接往下傳） | **兩次**（JSON → Request DTO → 再轉成 `Command`，往下傳） |
| 抽換持久化技術 | Service 要跟著改 | 只換 `infrastructure/` 的 Adapter |
| 檔案數量 | 少、直接 | 多（34 個類別），多出介面與轉換物件 |
| 上手速度 | 快 | 慢，需先理解埠與配接器的分工 |

---

## 1. 依賴方向：最根本的差異

### 三層式 + MVC：依賴指向實作

```java
// Controller
import com.example.service.WalletService;      // ← 具體類別
// Service
import com.example.repository.WalletRepository; // ← 具體類別
```

依賴鏈一路向下指向實作。Service 認識 JPA，Controller 認識 Service。

```mermaid
flowchart TB
    classDef classBox fill:#1f1f1f,stroke:#1f1f1f,color:#ffffff,font-family:monospace
    classDef noteText fill:none,stroke:none,color:#555555
    classDef dbBox fill:#f0f0f0,stroke:#999999,color:#333333

    subgraph M1["1. controller/ — Web Layer"]
        A["WalletController"]:::classBox
        A2["- import 具體類別 WalletService<br/>- Request DTO 原封不動往下傳<br/>- @ExceptionHandler 寫在 Controller 內"]:::noteText
    end

    subgraph M2["2. service/ — Service Layer（業務規則住在這裡）"]
        B["WalletService"]:::classBox
        B2["- 餘額檢查、凍結判斷、幣別比對全寫在這裡<br/>- 直接收 DebitWalletRequest、直接回 WalletResponse<br/>- import WalletRepository 與 Entity"]:::noteText
    end

    subgraph M3["3. repository/ + entity/ — Persistence Layer"]
        C["WalletRepository（Spring Data）"]:::classBox
        D["Wallet（@Entity，getter / setter 齊全）"]:::classBox
        D2["- @PreUpdate 自動更新 updatedAt<br/>（業務規則被交給 JPA，見 §3）"]:::noteText
        E[("MSSQL mini_wallet")]:::dbBox
        C --> E
        D --- C
    end

    A -->|"(1) 依賴具體類別：Controller 認得 WalletService"| B
    B -->|"(2) 依賴具體類別：Service 認得 Repository 與 Entity"| C
```

**箭頭全部由上往下、而且端點都是實作類別**——沒有任何一支箭頭指向介面。
後果是業務規則所在的 Service 離不開 Spring 與 JPA：要測它就得啟動框架，要換掉 ORM 它就得跟著改。

### 六角架構 + DDD：依賴指向介面，核心不知道外界存在

```mermaid
flowchart TB
    classDef classBox fill:#1f1f1f,stroke:#1f1f1f,color:#ffffff,font-family:monospace
    classDef noteText fill:none,stroke:none,color:#555555
    classDef dbBox fill:#f0f0f0,stroke:#999999,color:#333333

    subgraph L1["1. web/ — Interfaces Layer"]
        A["WalletController"]:::classBox
        A2["- 只 import 五個用例介面與 web/dto<br/>- 全程不認識 WalletApplicationService"]:::noteText
    end

    subgraph L2["domain/port/in — 輸入埠（介面住在核心）"]
        P1{{"«interface» DebitWalletUseCase"}}:::classBox
        P1b["（Create / Debit / Credit / Freeze / Get 共五個）"]:::noteText
    end

    subgraph L3["2. application/service/ — Application Layer"]
        B["WalletApplicationService"]:::classBox
        B2["- implements 五個輸入埠<br/>- @Transactional 畫交易邊界<br/>- 只做流程編排，沒有業務判斷"]:::noteText
    end

    subgraph L4["3. domain/ — Domain Layer（純淨核心，零框架依賴）"]
        C["Wallet（Aggregate Root）"]:::classBox
        C2["- debit / credit / freeze 守護所有不變量<br/>- updatedAt 由聚合根自己維護"]:::noteText
        D["Money（Value Object）"]:::classBox
    end

    subgraph L5["domain/port/out — 輸出埠（介面住在核心）"]
        E{{"«interface» WalletRepositoryPort"}}:::classBox
        E2["+ findById / findByIdForUpdate<br/>+ save / existsById<br/>簽章只出現 domain 型別"]:::noteText
    end

    subgraph L6["4. infrastructure/persistence/ — Infrastructure Layer"]
        F["JpaWalletRepositoryAdapter"]:::classBox
        H["WalletJpaRepository / WalletPersistenceMapper<br/>WalletJpaEntity（無 setter、無 @PreUpdate）"]:::classBox
        G[("MSSQL mini_wallet_hexagonal")]:::dbBox
        F --> H
        H --> G
    end

    A -->|"(1) 只依賴介面（往內指）"| P1
    B -->|"(2) implements【依賴反轉關鍵處】箭頭由下往上"| P1
    B -->|"(3) 呼叫聚合根執行業務行為"| C
    C --- D
    B -->|"(4) 透過介面存取資料（往內指）"| E
    F -->|"(5) implements【依賴反轉關鍵處】箭頭由下往上"| E
```

兩處 `implements` 箭頭 (2) (5) 都是**由下往上**：介面住在核心、實作放在外層，
所以 `web` 換成 gRPC、`infrastructure` 換成 MongoDB，`domain/` 與 `application/` 一行都不用改。

實測本專案的四層依賴矩陣（由程式掃描 import 產生）：

| 來源層 ＼ 依賴 | domain | application | infrastructure | web |
|---|---|---|---|---|
| **domain** | — | · | · | · |
| **application** | 13 處 | — | · | · |
| **infrastructure** | 4 處 | · | — | · |
| **web** | 11 處 | **·** | · | — |

`·` = 零依賴。**右上三角全為零，代表沒有任何一層依賴比自己更外層的東西。**

兩個格子值得細看：

**（a）`domain` 整列全為 `·`**

`domain/` 的 22 個類別，全部外部 import 只有 5 個，而且**全是 JDK**：

```
java.math.BigDecimal   java.time.LocalDateTime   java.util.Locale
java.util.Objects      java.util.Optional
```

沒有 Spring、沒有 JPA、沒有 Jackson、沒有 Lombok。可用一行指令證明：

```bash
grep -rE "org\.springframework|jakarta\.persistence|com\.fasterxml|lombok" \
  src/main/java/com/example/mini_wallet_hexagonalddd/domain/
# → 無輸出
```

**（b）`web → application` 是 `·`**

控制器只 import `domain/port/in` 底下的五個用例**介面**，
**從頭到尾不認識 `WalletApplicationService` 這個實作類別**。

有趣的旁證：把所有類別拿去 grep 有沒有人引用，
`JpaWalletRepositoryAdapter` 和 `GlobalExceptionHandler` 會顯示「**無人使用**」。
它們不是死碼——是由 `@Repository`、`@RestControllerAdvice` 接線的，
**沒有任何檔案 import 它們的類別名**。「找不到呼叫者」正是依賴反轉成立的指紋。

---

## 2. 轉換鏈：三層式 + MVC 為一轉；本版 六角架構 + DDD為二轉

### 三層式 + MVC

```mermaid
flowchart TB
    classDef classBox fill:#1f1f1f,stroke:#1f1f1f,color:#ffffff,font-family:monospace
    classDef noteText fill:none,stroke:none,color:#555555
    classDef dbBox fill:#f0f0f0,stroke:#999999,color:#333333

    subgraph N1["controller/ + dto/ — Web Layer"]
        J["JSON request body"]:::classBox
        R["DebitWalletRequest"]:::classBox
    end

    subgraph N2["service/ — Service Layer"]
        S["WalletService.debit(DebitWalletRequest)"]:::classBox
        S2["← 邊界在此失守：Service 的方法簽章出現 web 層型別"]:::noteText
        RP["WalletResponse（由 Service 直接組出）"]:::classBox
        RP2["← 連「顯示格式」都是業務層的責任"]:::noteText
    end

    J -->|"(1) 一轉：Jackson 反序列化成 Request DTO"| R
    R -->|"(2) 原封不動往下傳，不再轉換"| S
    S -->|"(3) Service 直接回傳 HTTP 回應型別"| RP
```

`WalletService` 直接收 `DebitWalletRequest`，因此 **Service 認得 Web 層的型別**。
前端欄位改名 → Service 跟著改。

### 六角架構 + DDD

```mermaid
flowchart TB
    classDef classBox fill:#1f1f1f,stroke:#1f1f1f,color:#ffffff,font-family:monospace
    classDef noteText fill:none,stroke:none,color:#555555
    classDef dbBox fill:#f0f0f0,stroke:#999999,color:#333333

    subgraph K1["web/dto + web/controller — 去程"]
        J["JSON request body"]:::classBox
        R["DebitWalletRequest"]:::classBox
    end

    subgraph K2["domain/port/in — 埠的契約（住在核心）"]
        CMD["DebitWalletCommand"]:::classBox
        UC{{"«interface» DebitWalletUseCase"}}:::classBox
        RES["WalletResult（唯讀快照，非聚合本身）"]:::classBox
    end

    subgraph K3["domain/model — 核心"]
        W["Wallet / Money"]:::classBox
        W2["← 這裡只看得到 BigDecimal 與 String，<br/>看不到任何 HTTP 型別"]:::noteText
    end

    subgraph K4["web/dto — 回程"]
        RP["WalletResponse"]:::classBox
        JO["JSON response（balance 固定 2 位小數）"]:::classBox
    end

    J -->|"(1) 一轉：JSON → Request DTO"| R
    R -->|"(2) 二轉：Request DTO → Command，往內送之前完成"| CMD
    CMD -->|"(3) 以 Command 呼叫用例介面"| UC
    UC -->|"(4) 由 application/service 實作，協調聚合根執行業務行為"| W
    W -->|"(5) 三轉：application/service 呼叫 WalletResult.from(wallet)"| RES
    RES -->|"(6) 四轉：WalletResult → Response DTO，格式化在此發生"| RP
    RP -->|"(7) Jackson 序列化回 JSON"| JO
```

| 轉換 | 做什麼 | 在哪一層 |
|---|---|---|
| ① 一轉 | JSON → Request DTO | `web/dto/` |
| ② 二轉 | Request DTO → **`Command`** | `web/controller/`（往內送之前） |
| ③ | 聚合根 → `WalletResult` | `application/` |
| ④ | `WalletResult` → Response DTO | `web/dto/` |

關鍵在於：**用例層只認 `Command`，永遠不認一轉出來的 Request DTO。**
這不是靠自律，是**編譯期擋死**——`domain/port/in` 看不到 `web/dto` 的型別，寫錯根本編不過。

代價很誠實：多一組 `Command` 類別、多一次轉換。換來的是核心不會被 HTTP 契約牽著走。

---

## 3. 時間戳記放哪：一個容易忽略但很能說明問題的例子

### 三層式 + MVC：寫在 Entity 的生命週期回呼

```java
@Entity
public class Wallet {
    @PreUpdate
    void onUpdate() { this.updatedAt = LocalDateTime.now(); }
}
```

「異動要更新時間戳記」這條**業務規則**被交給了 JPA。
後果是：**不啟動 JPA 就測不到這條規則**，而且換掉 ORM 規則就跟著不見。

### 六角架構 + DDD：寫在聚合根

```java
public void debit(BigDecimal amount, String currency) {
    // ...驗證與扣款...
    touch();   // ← 業務動作自己負責更新時間
}
```

`WalletJpaEntity` **沒有 `@PrePersist` / `@PreUpdate`，也沒有 setter**。
時間戳記由聚合根維護，所以一個毫秒級的純單元測試就能驗證它。

---

## 4. 刻意做得不一樣的兩個行為

這兩處**不是 bug，是設計決策**，並且已寫入 `requirements.md`：

| 情境 | 三層式 + MVC | 本版 | 為什麼改 |
|---|---|---|---|
| 查無錢包 | `IllegalArgumentException` → `400` | **`404`** | 「資源不存在」在語意上就是 404；MVC 版用通用例外，把它和參數錯誤混為一談 |
| 已凍結又送錯誤金額 | 先驗金額 → 回金額錯誤 | **先驗凍結** → 回凍結錯誤 | 帳戶凍結是帳戶層級狀態，凍結戶的任何請求都不該再往下驗證，這更貼近真實銀行業務 |

「凍結優先」可以用一條 curl 證明——同時犯三個錯（已凍結、金額負數、幣別不符）：

```bash
curl -X POST http://localhost:8080/api/wallets/W001/debit \
  -H "Content-Type: application/json" \
  -d '{"amount":-999,"currency":"XXX"}'
# → 400 {"error":"錢包已凍結，禁止扣款"}   ← 回的是凍結錯誤，不是金額錯誤
```

---

## 5. 變更影響面：一個真實發生的例子

開發期間發現一個瑕疵：寫入類端點的回應，餘額小數位不一致。

```
POST /api/wallets        → "balance":1000      （應為 1000.00）
POST /{id}/debit 100.500 → "balance":1099.500  （三位小數）
```

原因是 `BigDecimal` 減法會保留較大的 scale，而建立時的 `initialBalance` 直接取自 JSON（scale=0）。

**修正只動了一行**，位置在轉換鏈④：

```java
// web/dto/WalletResponse.from()
result.balance().setScale(2, RoundingMode.UNNECESSARY)
```

可以驗證它確實沒碰到核心：

```bash
grep -rn "setScale" src/main/java/
# → 全專案只有 web/dto/WalletResponse.java 一處
```

**在 三層式 + MVC 版，同樣的修正會落在 Service** ——因為 MVC 的 Service 直接回傳 Response DTO，
格式化責任混在業務層。本版因為轉換鏈④是個明確邊界，
「顯示格式屬於配接器的責任」這件事是**結構保證的**，不是靠開發者記得。

---

## 6. 可測試性

| | 三層式 + MVC | 六角架構 + DDD |
|---|---|---|
| 測業務規則要啟動什麼 | Spring context（Service 綁框架） | **什麼都不用** |
| domain 測試數量與耗時 | — | **45 個，毫秒級**（`WalletTest` 32 + `MoneyTest` 13） |
| 需要資料庫的測試 | 多數測試都需要 DB | **只有 4 個**（3 個併發測試 + `contextLoads`） |

本專案 82 個測試中，**78 個不需要資料庫**。
整包跑完約 7 秒，其中 5.3 秒花在那 3 個真連 MSSQL 的併發測試上——
「純核心測試毫秒級、碰資料庫就是秒級」這個對比本身就是個展示點。

---

## 7. 選擇的取捨

**三層式 + MVC 的真實優點**

- 小型簡易專案、檔案少、層次淺，新人打開專案就能從 Controller 一路讀到 Repository
- 簡單 CRUD 幾乎沒有業務規則，多一層介面只是多打字，沒有太大實際意義
- 不需要理解「埠」、「配接器」、「依賴反轉」就能維護

**六角架構 + DDD 的成本**

- 本專案為了 5 個端點用了 34 個類別，其中 5 個用例介面各只有一個實作
- 多出 `Command` / `Result` 這組只為了隔離而存在的型別
- 讀程式碼要在介面與實作之間跳轉，IDE 「跳到定義」常常跳到介面

**什麼時候值得用 六角架構 + DDD**

當業務規則本身複雜（而不是資料表複雜）、規則需要獨立於框架演進、
或系統壽命長到會換掉資料庫或 Web 框架時，這些成本才會回本。

本專案是**讀書會與展示用途**，刻意把架構完整做出來以呈現差異；
真實專案應依業務複雜度決定，而不是因為「六角架構比較高級」。

---

## 附錄：自行驗證的指令

```bash
# 依賴邊界（三條都是無輸出即通過）
D=src/main/java/com/example/mini_wallet_hexagonalddd
grep -rE "org\.springframework|jakarta\.persistence|com\.fasterxml|lombok" $D/domain/
grep -rnE "^import com\.example\.mini_wallet_hexagonalddd\.(application|web|infrastructure)\." $D/domain/
grep -rnE "^import com\.example\.mini_wallet_hexagonalddd\.(web|infrastructure)\." $D/application/

# domain 的全部外部依賴（應只有 5 個 java.* ）
grep -rhoP '(?<=^import )[a-z][^;]*' $D/domain/ | grep -v "^com.example" | sort -u

# 控制器依賴的型別（應只有介面與 web/dto）
grep "^import com.example" $D/web/controller/WalletController.java

# 全部測試
./mvnw test
```
