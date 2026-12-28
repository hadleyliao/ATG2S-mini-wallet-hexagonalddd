# CLAUDE.md

本檔案提供給 Claude Code 在此專案中工作時的慣例與規則，每次開啟專案時會自動讀取，不需使用者額外提醒。

## 專案概覽

Mini Wallet 是一個以 **六角架構（Hexagonal Architecture）+ DDD** 實作的簡易錢包系統練習專案，支援建立錢包、扣款、入帳、凍結與查詢。核心目標是練習「業務邏輯與框架解耦」的分層設計，細節見 README.md。

- Java 21 / Spring Boot 4.2.1
- 持久化：Spring Data JPA + Hibernate，資料庫為 MSSQL（`mini_wallet_hexagonal` / `dbo.wallets`）
- 測試：JUnit 5 + AssertJ + Mockito；MockMvc 做 Web 切片，整合測試直連本機 MSSQL

## 分層架構規則（務必遵守，修改程式碼前先確認不違反）

| 層 | 路徑 | 職責 | 不可以做的事 |
|---|---|---|---|
| Domain | `domain/` | 業務規則與不變量（餘額、幣別、狀態機） | 不得 import 任何框架，也不得 import 外層套件 |
| Application | `application/service/` | 協調用例流程、管理交易邊界 | 不得認識 HTTP 或 JPA |
| Infrastructure | `infrastructure/persistence/` | 把 out port 接到真實資料庫 | 不得被核心（domain）反向依賴 |
| Web | `web/` | HTTP 契約、DTO 轉換、錯誤碼對應 | 不得放業務規則 |

依賴方向永遠是：`web` / `infrastructure` → `application` → `domain`。`domain/port/out` 定義介面，由 `infrastructure` 實作（依賴反轉）。

## API 共通約定

- 金額一律使用 `BigDecimal`，有效小數位上限 2 位，超過直接拒絕，不四捨五入
- 回應的 `balance` 一律以 2 位小數輸出
- 幣別自動正規化為 `trim()` + 大寫，不設白名單
- 錯誤一律回 `{"error": "<可讀訊息>"}`；查無錢包回 404，其餘業務錯誤回 400

## 📐 架構流程圖產生慣例（新增或修改 use case 時務必遵守）

每個主要 use case / API 端點都應搭配一張「分層架構 + 呼叫流程」圖，放在對應文件（README.md 或 `specs/design.md`）的「請求流程範例」小節，目的是讓新進／初階工程師同時看懂「程式碼放在哪一層」跟「一次請求實際怎麼跑」。

新增或修改 use case、或被要求「補文件 / 畫架構圖」時，依以下規則產圖：

1. **固定分層**：`web/`（Interfaces）→ `application/service/`（Application）→ `domain/`（Domain，含 Aggregate 與 Value Object）→ `domain/port/out`（介面）→ `infrastructure/persistence/`（Infrastructure）
2. **每層框內只列這次請求會用到的類別／方法**，不用列整層所有類別
3. **用數字箭頭 (1)(2)(3)... 標示呼叫順序**，並在箭頭旁用一句話說明做了什麼
4. **Infrastructure 實作 `domain/port/out` 介面時，箭頭一律由下往上**，並標註「依賴反轉關鍵處」
5. **圖表語法固定用 Mermaid `flowchart TB`**（不要用純文字 ASCII 圖或截圖），方便在 GitHub／VS Code 直接預覽，且之後改內容只要改文字
6. **固定樣式**：每張圖開頭一律先貼這段 `classDef`，類別名稱用深色框（`classBox`）、補充說明用無框文字（`noteText`）、資料庫用圓柱形（`dbBox`）、介面用六角形節點 `{{"«interface» 名稱"}}`：
   ```
   classDef classBox fill:#1f1f1f,stroke:#1f1f1f,color:#ffffff,font-family:monospace
   classDef noteText fill:none,stroke:none,color:#555555
   classDef dbBox fill:#f0f0f0,stroke:#999999,color:#333333
   ```
7. 直接參考 README.md「請求流程範例（以扣款 API 為例）」那張圖當模板，複製後把類別名稱、方法、步驟說明換成新 use case 的內容

不要自創其他圖示風格；若規則與實際程式碼不符（例如類別改名），先更新本檔案與 README 再繼續畫圖。

## 測試慣例

- 新增或修改 `domain/` / `application/` 程式碼時，優先補單元測試，不依賴資料庫
- 修改 `web/` 層時，補 MockMvc 切片測試並確認錯誤碼對應正確
- 涉及持久化邏輯的變更，補整合測試（連本機 MSSQL）

## 文件同步規則

- 修改分層職責、API 端點或共通約定時，同步更新 README.md 對應章節，不要讓文件與程式碼脫節
- 新增 API 端點時，README.md「API 端點」表格與「文件導覽」如涉及新文件，一併更新
