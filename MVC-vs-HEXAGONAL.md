# 三層式 MVC vs 六角架構 + DDD — 架構差異對照

本文件比較兩個**功能完全相同**的錢包服務實作：

| | 專案 | 架構 | 資料庫 |
|---|---|---|---|
| **A** | `mini-wallet-hexagonalddd`（本專案） | 六角架構（Ports & Adapters）+ DDD | `mini_wallet_hexagonal` |
| **B** | `ATGSS-mini-wallet-mvc` | 三層式 MVC | `mini_wallet` |

兩邊的 API 契約、前端測試控制台、狀態機（`ACTIVE` / `FROZEN`）都一致，資料庫各自獨立。
**差異純粹來自架構，不是功能多寡。**

---

## 一眼看懂

| 比較項 | 三層式 MVC | 六角架構 + DDD |
|---|---|---|
| 依賴鏈 | `Controller → Service → Repository`，一路指向**實作類別** | `Controller → 用例介面 ← Service`，實作在執行期注入 |
| 業務規則放哪 | Service（搭配 Entity 的 getter/setter） | **聚合根 `Wallet`**，Service 只做協調 |
| 核心能否脫離框架 | 不能（Service 綁 Spring／JPA） | **能**，`domain/` 零框架依賴 |
| DTO 轉換 | 一次（JSON → Request DTO，直接往下傳） | **兩次**（再轉成 `Command`） |
| 抽換持久化技術 | Service 要跟著改 | 只換 `infrastructure/` 的 Adapter |
| 檔案數量 | 少、直接 | 多（34 個類別），多出介面與轉換物件 |
| 上手速度 | 快 | 慢，需先理解埠與配接器的分工 |

---

## 1. 依賴方向：最根本的差異

### MVC：依賴指向實作

```java
// Controller
import com.example.service.WalletService;      // ← 具體類別
// Service
import com.example.repository.WalletRepository; // ← 具體類別
```

依賴鏈一路向下指向實作。Service 認識 JPA，Controller 認識 Service。

### 六角：依賴指向介面，核心不知道外界存在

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

## 2. 轉換鏈：MVC 一轉，本版二轉

### MVC

```
JSON ──①──► DebitWalletRequest ──────────────► WalletService.debit(request)
```

`WalletService` 直接收 `DebitWalletRequest`，因此 **Service 認得 Web 層的型別**。
前端欄位改名 → Service 跟著改。

### 六角

```
JSON ──①──► DebitWalletRequest ──②──► DebitWalletCommand ──► 用例介面
                （web/dto）              （domain/port/in）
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

### MVC：寫在 Entity 的生命週期回呼

```java
@Entity
public class Wallet {
    @PreUpdate
    void onUpdate() { this.updatedAt = LocalDateTime.now(); }
}
```

「異動要更新時間戳記」這條**業務規則**被交給了 JPA。
後果是：**不啟動 JPA 就測不到這條規則**，而且換掉 ORM 規則就跟著不見。

### 六角：寫在聚合根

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

| 情境 | MVC | 本版 | 為什麼改 |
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

**在 MVC 版，同樣的修正會落在 Service** ——因為 MVC 的 Service 直接回傳 Response DTO，
格式化責任混在業務層。本版因為轉換鏈④是個明確邊界，
「顯示格式屬於配接器的責任」這件事是**結構保證的**，不是靠開發者記得。

---

## 6. 可測試性

| | MVC | 六角 |
|---|---|---|
| 測業務規則要啟動什麼 | Spring context（Service 綁框架） | **什麼都不用** |
| domain 測試數量與耗時 | — | **45 個，毫秒級**（`WalletTest` 32 + `MoneyTest` 13） |
| 需要資料庫的測試 | 多數測試都需要 DB | **只有 4 個**（3 個併發測試 + `contextLoads`） |

本專案 82 個測試中，**78 個不需要資料庫**。
整包跑完約 7 秒，其中 5.3 秒花在那 3 個真連 MSSQL 的併發測試上——
「純核心測試毫秒級、碰資料庫就是秒級」這個對比本身就是個展示點。

---

## 7. 公允的取捨

六角架構不是免費的，也不是在所有情境下都比較好：

**MVC 的真實優點**

- 檔案少、層次淺，新人打開專案就能從 Controller 一路讀到 Repository
- 簡單 CRUD 幾乎沒有業務規則，多一層介面只是多打字
- 不需要理解「埠」「配接器」「依賴反轉」就能維護

**六角架構的成本**

- 本專案為了 5 個端點用了 34 個類別，其中 5 個用例介面各只有一個實作
- 多出 `Command` / `Result` 這組只為了隔離而存在的型別
- 讀程式碼要在介面與實作之間跳轉，IDE 「跳到定義」常常跳到介面

**什麼時候值得**

當業務規則本身複雜（而不是資料表複雜）、規則需要獨立於框架演進、
或系統壽命長到會換掉資料庫或 Web 框架時，這些成本才會回本。

本專案是**教學與展示用途**，刻意把架構完整做出來以呈現差異；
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
