# 高併發 RAG 知識庫問答服務

## 專案定位

這是一個用來展示高併發系統設計與效能優化能力的作品集專案。業務只做一件事：**使用者對一份知識庫提問，服務找出相關資料並回傳附來源的答案。**

業務規則保持簡單，工程挑戰放在大量問題同時進入時，如何有效檢索、控制模型服務負載、降低延遲與成本，並讓系統在依賴服務變慢或失效時維持穩定。

2026-11 起，本專案規劃為**同一個專案、兩個模組**：RAG 問答（上述業務）與「借還車」（練習寫入競爭、冪等與鎖策略，見「作品集策略與範圍」）。規劃中的資料庫一律使用 PostgreSQL；已實作的搜尋效能比較仍使用 SQLite，待遷移（見「資料庫決定」）。

## 引導式作業

依照[作業路線與協作方式](learning/README.md)，由你實作程式，Codex 提供題目、提示及 review。每份作業包含情境與目標、學習重點、任務範圍、步驟提示、驗收條件與方法說明；一次只展開一份詳細作業。

從[作業 001 讀取 SQuAD JSON 與建立文章型別](learning/assignments/001-read-squad.md)開始，接續目前尚未實作的 `ArticleRepositoryImpl.readArticle()`。交付程式、測試結果與方法說明後，再進入下一份作業。文件中的驗收條件是待完成的要求，不代表功能已交付。

## 業務範圍

- 系統管理一份預先建立的知識庫；文件切分後保存於資料庫（規劃使用 PostgreSQL，現有示範為 SQLite），第一版使用資料庫內建的全文檢索，避免一開始引入獨立向量資料庫。
- 使用者送出問題，系統找出相關文字片段，交由生成模型整理成答案。
- 回答需附上引用片段及文件來源；找不到足夠相關資料時，明確回覆目前資料不足。
- 不處理多租戶、複雜權限、文件審批、聊天工作流或商業交易。

## 核心工程問題

1. **高併發檢索**：大量請求同時查詢知識片段時，如何控制連線、併發和尾端延遲。
2. **模型容量管理**：模型服務速度有限時，如何排隊、限流、取消過期請求及避免資源耗盡。
3. **避免重複工作**：對相同問題或相同檢索條件，評估快取是否能降低延遲與模型呼叫量。
4. **穩定的端到端延遲**：分別量測排隊、檢索、重排、生成及串流時間，找出真正瓶頸。
5. **降級與恢復**：向量資料庫或模型服務暫時不可用時，回傳可理解的錯誤並限制故障擴大。
6. **答案可核對**：保存檢索到的來源，驗證引用確實對應知識庫片段，不以回答流暢度取代品質檢查。

## API 草案

| 方法 | 路徑 | 用途 |
| --- | --- | --- |
| `POST` | `/api/questions` | 提問並取得答案；可選擇串流回覆 |
| `GET` | `/api/requests/{requestId}` | 查詢排隊中或處理中的請求狀態 |
| `GET` | `/actuator/health` | 健康檢查 |
| `GET` | `/api/benchmark/compare?q=Normandy&runCounts=10` | 比較 SQLite 查詢與每次重新解析 JSON 的搜尋時間 |

同步處理時回傳答案、引用和耗時資訊。若採佇列模式，提交後回傳 `202 Accepted` 與 `requestId`，請求狀態為 `QUEUED`、`PROCESSING`、`COMPLETED` 或 `FAILED`。過載時回傳一致的繁忙錯誤或排隊結果，不讓請求無限制堆積。

## 程式資料夾架構

Java 程式使用 `com.flow.one` 作為 package 根目錄，依技術層分資料夾。這和 C# 常見的 Controller → Service → Repository 分層相近：

```text
src/main/java/com/flow/one/
├── config/       # 共用設定
├── controller/   # HTTP 路由與請求處理，例如 @GetMapping
├── service/      # 問答流程與應用程式邏輯
├── repository/   # 知識文件、片段等資料存取
├── model/        # 領域模型或資料實體
├── dto/          # API 請求與回應資料格式
└── exception/    # 例外與錯誤處理

src/main/resources/ # application.properties、templates/、static/ 等資源
src/test/java/com/flow/one/ # 測試程式
```

請求流程為 `HTTP request → Controller → Service → Repository → Service → Controller → HTTP response`。例如 Controller 以 `@GetMapping` 對應 GET 路徑，呼叫 Service 執行問答流程，再將結果整理成 DTO 回傳。Service 負責協調檢索與生成等工作，Repository 封裝知識資料存取。

目前 `OneApplication` 與既有 `HealthController` 位於 `com.flow.one` 根 package；新功能依上述分層放入對應資料夾。
## RAG 示範資料集

`data/squad-demo.sqlite3` 是由 Stanford SQuAD 2.0 官方 dev split 匯入的 SQLite 示範資料庫，包含 35 篇文件、1,204 個段落 chunks、11,873 個問題。資料集同時包含無法由段落回答的問題，可用來練習檢索與拒答。


### 資料表一覽

資料庫共有 **5 張資料表**：4 張保存文件與 QA 資料，`dataset_metadata` 保存資料集來源與授權資訊。

| 資料表 | 用途 | 欄位 | 資料範例（取自 SQLite） |
| --- | --- | --- | --- |
| `documents` | 知識來源文件 | `document_id` TEXT **PK**：文件 ID；`title` TEXT：文章標題；`source_url` TEXT：Wikipedia 來源網址；`attribution` TEXT：資料歸屬；`license` TEXT：授權名稱 | `document_id=squad-v2-dev-000`<br>`title=Normans`<br>`source_url=https://en.wikipedia.org/wiki/Normans`<br>`attribution=Rajpurkar et al., Stanford Question Answering Dataset; source passages are Wikipedia articles`<br>`license=CC BY-SA 4.0` |
| `chunks` | 文件段落，作為檢索單位 | `chunk_id` TEXT **PK**：段落 ID；`document_id` TEXT **FK → documents.document_id**：所屬文件；`chunk_index` INTEGER：文件內段落序號；`content` TEXT：段落全文 | `chunk_id=squad-v2-dev-000-p0000`<br>`document_id=squad-v2-dev-000`<br>`chunk_index=0`<br>`content="The Normans (Norman: Nourmands; French: Normands; Latin: Normanni) were the people who in the 10th and 11th centuries ga…"`（節錄） |
| `questions` | 對應段落的問題與是否可回答 | `question_id` TEXT **PK**：問題 ID；`chunk_id` TEXT **FK → chunks.chunk_id**：問題所屬段落；`question` TEXT：問題文字；`is_answerable` INTEGER：是否可由段落回答，`1` 是、`0` 否 | 可回答：`question_id=56ddde6b9a695914005b9628`；`chunk_id=squad-v2-dev-000-p0000`；`question=In what country is Normandy located?`；`is_answerable=1`<br>不可回答：`question_id=5a0c6698f5590b0018dab3e4`；`chunk_id=squad-v2-dev-010-p0000`；`question=Amazonia or the Amazon jungle are no longer used to refer to what?`；`is_answerable=0` |
| `answers` | 問題的參考答案及其在段落中的位置 | `answer_id` INTEGER **PK**：自動遞增 ID；`question_id` TEXT **FK → questions.question_id**：所屬問題；`answer_text` TEXT：答案文字；`answer_start` INTEGER：答案在段落 `content` 中的起始字元位置 | `answer_id=1`<br>`question_id=56ddde6b9a695914005b9628`<br>`answer_text=France`<br>`answer_start=159` |
| `dataset_metadata` | 資料集匯入與授權資訊 | `key` TEXT **PK**：metadata 名稱；`value` TEXT：metadata 值，例如版本、split、來源網址、SHA-256 與授權 | `key=dataset`<br>`value=Stanford Question Answering Dataset (SQuAD) v2.0`<br>另一筆：`key=license`；`value=CC BY-SA 4.0` |

### 資料表關聯

| 一方 | 關係 | 多方 | 說明 |
| --- | --- | --- | --- |
| `documents.document_id` | 1 對多 | `chunks.document_id` | 一篇來源文件含多個段落 chunks |
| `chunks.chunk_id` | 1 對多 | `questions.chunk_id` | 一個段落可對應多個問題 |
| `questions.question_id` | 1 對多 | `answers.question_id` | 一個問題可有多個參考答案；不可回答的問題沒有答案列 |
| `dataset_metadata` | 獨立 | — | 以 key/value 保存匯入資料集的整體 metadata，不連到個別文件 |

資料來源、授權、歸屬資訊及重建方式見 [`data/README.md`](data/README.md)；匯入程式為 [`scripts/import_squad_demo.py`](scripts/import_squad_demo.py)。資料集採 CC BY-SA 4.0，重新散布時須保留歸屬與相同授權。
目前 benchmark API 已讀取 SQLite demo DB 與來源 JSON；RAG 問答 API 尚未實作。

### 搜尋效能比較 API

呼叫 `GET /api/benchmark/compare?q=Normandy&runCounts=10`，會透過同一個 Controller／Service 流程比較兩種搜尋方式，回傳匹配段落數、前 5 筆結果預覽、每輪耗時，以及平均值、中位數、最小值和最大值（微秒）。`runCounts` 預設為 10，允許 1 到 100。

- **SQLite JDBC**：每輪建立連線，對 `chunks.content` 做不分大小寫的子字串掃描，並連接文件標題。
- **JSON parser**：每輪重新讀取並解析 SQuAD JSON，再逐段掃描 `context`。
- 每種方式各做一次不計時暖身，計時順序逐輪交替。測量包含資料讀取和搜尋，不包含 HTTP 回應序列化；這是本機 demo 的簡單量測，不能直接當成正式環境的效能結論。

成功回應中的 `sqlite` 和 `jsonParser` 會提供相同格式的結果，便於對照。例如：

```text
GET http://localhost:8080/api/benchmark/compare?q=Normandy&runCounts=10
```

測試會透過 MockMvc 呼叫此 API，檢查兩種方式的結果數一致、樣本耗時有回傳，以及空白查詢和超出範圍的 runCounts 會被拒絕。測試不斷言哪一種一定比較快，因為執行環境和檔案快取會影響耗時。
## 作品集策略與範圍

本節記錄 2026-11 對作品集方向的決定。以下全部是**規劃**，不代表已交付；已交付與未交付的區分以「目前進度」為準。

### 目前進度

- 已有：SQLite 與 JSON 搜尋效能比較 API、SQuAD 示範資料庫（SQLite）、MockMvc 測試。這些仍使用 SQLite，尚未遷移到 PostgreSQL。
- 尚未有：PostgreSQL 與 Docker Compose 環境、全文檢索、LLM 呼叫、`/api/questions`、附引用與拒答、借還車模組、CI、安全設定、監控、評測腳本。
- 履歷只寫已交付並有證據的項目；壓測數字等實測後才填，不預先寫。

### 為什麼做這個組合

依 2026-11 的市場研究（資料來源品質不一，樣本有限，僅作方向參考）：

- RAG 作為技能仍有需求，但基本的檢索管線已被雲端與模型廠商做成託管功能，「做過 RAG 聊天機器人」只是基本門檻。
- 較稀缺的是平台沒替你做的部分：評測、檢索層的權限控管、AI 應用安全、可觀測性、成本與延遲工程。本專案的範圍刻意放在這些地方。
- RAG／AI 工程師職缺的技能以 Python 為主（約六到七成），Java 較少見；台灣金融業與大型企業的 JD 常見 Java Spring Boot 加 AI。因此本專案用 Java 做面向使用者的服務，用 Python 做評測與模型模擬，兩邊都有可追問的產出。
- 各家 RAG 市場規模預測與部分職缺成長率查不到一手來源，不引用到履歷或面試。

### 範圍原則

- 四個方向（RAG、高併發、DevOps、DevSecOps／AppSec）依優先順序做，寧可少做幾項做完整，也不要每項都做一半。
- **同一個專案、兩個模組**：RAG 模組與借還車模組放在同一個 Spring Boot 專案，以 package 分開（規劃為 `rag`、`bike`），各自有 controller、service、repository，不互相呼叫對方的 service。這是練習用的決定；日後若要拆成獨立專案，模組邊界已經存在。
- **不拆微服務**：服務為模組化單體，避免跨服務一致性與部署成本蓋過要展示的重點。唯一的拆分是把模型服務放在邊界外（見下節），因為它是真實存在的下游依賴。
- **先做 RAG 模組的階段 A，再做借還車模組**，不同時開工，避免兩邊都停在一半。
- 雲端部署與 Kubernetes 排在最後，時間不足就不做。

### 資料庫決定

- 規劃中的所有功能統一使用 **PostgreSQL**（以 Docker Compose 在本機提供），兩個模組共用同一個資料庫服務，以不同 schema 或資料表前綴區分。
- 原因：借還車模組要練的是多個 writer 同時競爭，SQLite 同一時間只能有一個 writer，鎖策略與交易隔離等級的差異在它上面看不出來。
- 現況：已實作的搜尋效能比較與 `data/squad-demo.sqlite3` 仍是 SQLite。遷移到 PostgreSQL 是獨立的一步（見「實作順序」階段 0），完成前不宣稱已使用 PostgreSQL。
- 遷移會一併改寫本 README 中與 SQLite 相關的取捨說明；歷史上選擇 SQLite 的理由已不再適用於規劃中的功能。
- 中文全文檢索：PostgreSQL 預設的全文檢索設定不一定能切中文詞，可能需要額外擴充或 `pg_trgm` 之類的方式；這些尚未驗證，驗證前不宣稱中文檢索品質。
- `pgvector` 可作為日後向量檢索的選項，目前不列入範圍。

### 借還車模組（規劃）

目的是練習寫入競爭下的資料一致性與併發控制，不是重現 YouBike 的實際系統，也與 YouBike 官方無關。

**資料來源**：臺北市、新北市 YouBike2.0 即時資訊，由政府資料開放平臺提供 JSON，標示授權為政府資料開放授權條款第 1 版、免費（依 2026-11 的搜尋結果；欄位與更新頻率依各市資料集頁面為準，使用前需確認）。先以一個縣市為起點，取一次快照當站點種子資料，不做即時同步。使用時須依授權條款標註出處。

**業務規則（草案）**

- 每個站點有總車位數與可借車數；不變式：可借車數介於 0 與總車位數之間。
- 借車：該站可借車數大於 0 才成功，成功時扣一台並建立租借紀錄。
- 還車：該站有空位才成功，成功時加一台並結束租借。
- 同一使用者同時只能有一筆進行中的租借。
- 重複送出的相同請求（以冪等鍵識別）只生效一次。

**要練的併發問題**

- 最後一台車被多人同時借：不超借、不出現負數。
- 還車與借車同時發生時，可借數與租借紀錄保持一致。
- 使用者重複點擊或重試：冪等處理。

**要比較的策略（先建立基線，再逐項比較）**

1. 基線：先查再改，預期會出錯，用來證明問題存在。
2. 條件式更新：例如只在可借數大於 0 時才更新。
3. 樂觀鎖：版本欄位，衝突時重試。
4. 悲觀鎖：`SELECT ... FOR UPDATE`。
5. 冪等鍵：以唯一約束擋重複請求。
6. 交易隔離等級的差異。
7. 之後才評估 Redis 等外部元件；沒有量測支持就不加。

**驗證方式**：多個執行緒同時搶 M 台車，斷言沒有超借、最終數量與租借紀錄相符；每種策略記錄吞吐量、p95／p99、重試率、鎖等待與錯誤率。庫存搶購與超賣是同一類問題，這些做法可以直接對應到庫存扣減的情境。

**API 草案**

| 方法 | 路徑 | 用途 |
| --- | --- | --- |
| `POST` | `/api/bikes/rentals` | 借車，帶冪等鍵 |
| `POST` | `/api/bikes/rentals/{id}/return` | 還車 |
| `GET` | `/api/bikes/stations?q=` | 依站名或區域搜尋站點 |

站點搜尋是讀取路徑，中文搜尋方式需先驗證（見「資料庫決定」）。

### 雙語言分工

| 部分 | 語言 | 理由 |
| --- | --- | --- |
| 對外 API、權限、限流、佇列與背壓、併發保護 | Java | 要練的高併發後端工程；對應 `ReentrantLock`、`Condition`、虛擬執行緒等練習 |
| 資料匯入、切塊、評測腳本、檢索品質量測 | Python | 評測與資料處理的生態系在 Python；沿用 `scripts/import_squad_demo.py` |
| 模型模擬服務（`model-gateway`） | Python | 用 FastAPI 這類輕量框架即可，可設定延遲、限流、故障 |
| Docker、CI、安全掃描 | 與語言無關 | 兩邊都納入 pipeline |

分工原則：每個語言只做它最適合的部分，不為了練習把同一件事用兩種語言各寫一遍。Java 與 Python 服務之間以 HTTP 加 JSON 溝通，介面 schema 先定義，兩邊都寫契約測試。

### 模型呼叫與模擬策略（`ModelClient`）

Java 端透過 `ModelClient` 介面隔離模型呼叫，依階段切換實作：

- **起步階段（階段 A）**：先在 Java 內以 `StubModelClient` 直接回傳固定答案（不額外啟動獨立服務），先把 PostgreSQL 檢索、引用驗證、拒答與 API 主流程跑通。
- **併發壓測階段（階段 C）**：改為獨立的 `model-gateway`（FastAPI，放在 `docker-compose` 中），可設定延遲分佈、錯誤率、回傳 `429` 限流與串流回應，並固定隨機種子，用來驗證 HTTP 連線池、有界併發、隔艙、逾時、取消與熔斷是否真的有效。
- **真實模型驗證（選用）**：需要驗證真實語意生成時，可將同一介面切換至本機 **Ollama** 或雲端模型 API。
- 模擬結果不能直接當成真實模型的效能結論；README 與履歷需註明壓測使用的是模擬下游。

### 資料集選擇

2026-11 的調查結果。目前只有 SQuAD 2.0 已匯入；其餘都是**規劃**，尚未下載、匯入或試跑。授權內容是轉述各資料集頁面，不是法律意見，實際使用前請讀原始條款。

| 用途 | 資料集 | 說明與限制 |
| --- | --- | --- |
| 主要知識庫與評測（英文，含拒答） | SQuAD 2.0（已匯入） | 有無法回答的問題，可量拒答率；內容偏小且是英文 |
| 主要知識庫與評測（繁體中文） | [DRCD](https://github.com/DRCKnowledgeTeam/DRCD) | 台達研究院，繁體中文維基百科，約 2,108 篇文章、10,014 個段落、3 萬多個問題，格式為 SQuAD 風格 JSON；README 標示 CC-BY-SA 3.0（repo 找不到 LICENSE 檔，條款細節未讀）；沒有無法回答的問題 |
| 大語料與規模測試 | [CRUD-RAG](https://github.com/IAAR-Shanghai/CRUD_RAG) | 內含 8 萬多篇中文新聞，README 標示 Apache-2.0；簡繁體未確認；第一次建向量索引依 README 約需 3 小時；題目數與拒答題未核實 |
| 檢索品質（僅量檢索） | [MIRACL zh](https://huggingface.co/datasets/miracl/miracl) | 資料卡標示 Apache-2.0；只有相關段落判定，沒有答案文字，不能量答案正確率；中文語料約 493 萬段落，需抽樣；簡繁體未確認 |
| 拒答與雜訊壓力（選用） | [RGB](https://github.com/chen700564/RGB) | 中英文，每題附正負文件，可調雜訊比例；CC BY-NC-SA 4.0，僅限非商業；簡繁體未確認 |
| 真實繁中語料（選用） | 全國法規資料庫 | 政府資料開放授權條款第 1 版（可商用，須標註出處）；沒有現成問答，需自行出題；批次下載與 API 格式未確認 |
| 安全測試參考 | [BIPIA](https://github.com/microsoft/BIPIA) | 間接 prompt injection 基準；部分資料需自行到來源下載，授權未核實；主要的安全測試仍自行撰寫 |
| 借還車模組（併發練習） | [YouBike2.0 臺北市即時資訊](https://data.gov.tw/en/datasets/137993) 等 | 政府資料開放授權條款第 1 版、免費（依搜尋結果）；臺北約每 1 分鐘、新北約每 5 分鐘更新；各縣市欄位與格式不一致；只取一次快照當種子資料 |

決定與做法：

- DRCD 與 SQuAD 2.0 同為 SQuAD 風格，預期可共用匯入腳本，只需調整差異欄位（例如 DRCD 的答案多一個 id 欄位）；這一點尚未實作驗證。
- DRCD 沒有無法回答的題目，拒答評測以「問題所屬文章不在知識庫中」的方式自行建立，並在評測報告中說明這是自建的拒答集。
- 中文檢索：資料庫內建全文檢索不一定能切中文詞（SQLite FTS 預設不會；PostgreSQL 的做法尚未驗證），改用 DRCD 前先驗證分詞方式，驗證前不宣稱中文檢索品質。
- CRUD-RAG 與 MIRACL 只在需要規模或純檢索評測時使用，不作為主要資料集，避免範圍擴大。
- 安全測試自行撰寫：在知識庫放帶惡意指令的文件、無權限文件，以測試證明系統不被帶偏、不洩漏。
- 資料與授權：每個匯入的資料集在 `data/README.md` 記錄來源、版本、授權與歸屬，重新散布時依授權處理。RGB 的非商業限制不得用於商業用途。
- 沒有找到通用型的台灣中文 RAG 評測集，因此繁中評測以 DRCD 為主。

### 瓶頸假設需先量測

- 預期：資料庫檢索多為毫秒級，模型生成多為秒級，因此單一請求的大部分時間在等模型。這是**假設**，不是結論。
- 做法：先分別記錄排隊、檢索、重排、生成各階段耗時，再決定該保護哪一段。若數據顯示資料庫才是瓶頸，才處理連線池、索引或快取。
- 換用向量資料庫、加入 embedding 或重排序後，這些步驟也會變成外部呼叫，瓶頸可能移動，需重新量測。
- 比較項目之一：Java 25 虛擬執行緒與平台執行緒池在等待模型回應時的吞吐量與延遲；未量測前不宣稱優劣。

### 評測是什麼

評測（evals）是用一組固定的題目與標準答案，量測 RAG 系統的品質，而不是靠手動試幾題憑感覺判斷。RAG 的輸出可能每次不同，改了切塊、檢索參數或模型版本後品質可能變好或變差，只有固定的評測才能比較前後。

預計量測三項（以 SQuAD 風格資料集的問題、答案位置與可否回答標記為基礎）：

| 指標 | 做法 |
| --- | --- |
| 檢索命中率 | 對每個問題檢索，看前幾筆結果是否包含標準答案所在的段落 |
| 引用正確率 | 系統附的引用片段是否真的包含答案，防止引用造假 |
| 拒答率 | 對知識庫中沒有答案的問題，系統是否回覆資料不足而不是亂答 |

規則：

- 評測集固定，不在比較前後邊改題目，否則數字不能比較。
- 腳本以 Python 實作，放在 `eval/`；每次改動前後各跑一次並保存結果。
- 拒答集是自建的（見「資料集選擇」），報告需說明；答案正確性若使用模型當評審，也需註明並抽樣人工核對。
- 評測結果只代表所用的資料集與設定，不直接當成真實場景的品質結論。

### 為什麼併發保護的重點在模型下游

- 單一請求的時間主要花在等待生成模型（預期為秒級），而資料庫檢索預期為毫秒級；這是假設，要以量測確認（見下節）。
- 因此併發設計的重點不是加速模型，而是保護服務不被模型的慢、額度限制與失敗拖垮：限制同時呼叫模型的數量、排隊、逾時、取消已無人等待的請求、故障時降級、快取相同問題。
- 練習版可以先只做檢索專用的壓測當基線，再加入可設定延遲的假下游（例如 1 到 3 秒、偶爾失敗或回 `429`），保護機制才有東西可保護；只測毫秒級的檢索，佇列與背壓看不出效果。
- 只測檢索加假下游時，不寫成「做過 RAG」，履歷寫法見「履歷與面試寫法」。

### 實作順序

| 階段 | 內容 | 完成時的證據 |
| --- | --- | --- |
| 0. PostgreSQL 與環境 | `docker-compose` 提供 PostgreSQL；將 SQuAD 示範資料與搜尋效能比較 API 遷移到 PostgreSQL；更新 README 的資料庫取捨 | 可一鍵啟動的環境、遷移後測試通過 |
| A. RAG 主流程 | 全文檢索、以 `StubModelClient` 串接 `POST /api/questions`、附引用、資料不足時拒答；Python 評測腳本與小型評測集 | 檢索命中率、引用正確率、拒答率的實測結果 |
| B. DevOps 與安全基線 | Dockerfile（非 root、最小映像）、`docker-compose`、GitHub Actions 建置與測試、安全掃描、威脅模型 | CI 紀錄、掃描報告、`docs/THREAT-MODEL.md`、修過的漏洞清單 |
| C. 併發保護 | 有界併發、背壓、逾時、取消、限流、降級，搭配 `model-gateway` 壓測 | 優化前後的 p50／p95／p99、吞吐量、佇列等待、錯誤率 |
| E. 借還車模組 | 站點種子資料匯入、借還車業務規則、基線與各種鎖策略比較、併發正確性測試 | 搶車測試無超借、各策略的吞吐量與 p95／p99、重試率比較 |
| D. 選做 | 監控儀表板、雲端部署與 IaC 掃描、Kubernetes 基礎 | 可重現的部署與設定檔 |

階段 0 先於其他階段，因為後面都建立在 PostgreSQL 上。階段 A 先於 B、C，因為後面的安全與壓測都需要主流程才有東西可驗證。階段 E 排在 A 與 B 之後，與 C 彼此獨立。階段 C 的優化只在量測顯示改善且引用品質不退步時才保留，與下方「優化比較順序」一致。

### DevSecOps 範圍

CI（GitHub Actions）預計包含：

- 密鑰掃描（例如 gitleaks）。
- 映像與依賴漏洞掃描（例如 Trivy），以及依賴更新（Dependabot）。
- 靜態分析（例如 CodeQL 或 Semgrep）。
- 若有 IaC，再加 Checkov 或 tfsec。
- 設定掃描門檻：高風險發現會讓 pipeline 失敗；例外需在文件中說明原因。

### AppSec 範圍

API 與 RAG 流程預計處理：

- 驗證與授權（API key 或 JWT）、輸入驗證、限流、稽核日誌、密鑰不進程式碼或映像。
- 檢索層依使用者權限限制可查範圍，避免透過檢索洩漏無權限文件。
- 知識庫文件視為不受信任輸入，處理文件內被植入的惡意指令（indirect prompt injection）。
- 驗證引用確實對應檢索到的片段，防止引用造假。
- 昂貴查詢的資源耗盡防護（與有界併發、限流整合）。

`docs/THREAT-MODEL.md` 預計對照 OWASP Top 10 與 OWASP Top 10 for LLM Applications，列出威脅、對應的防護、是否已實作及測試位置；未實作者標明為已知缺口。

### 預計新增的目錄與檔案

```text
model-gateway/        # Python：模型模擬服務
eval/                 # Python：評測腳本與評測集
src/main/java/com/flow/one/rag/   # RAG 模組（規劃，現有程式尚未搬移）
src/main/java/com/flow/one/bike/  # 借還車模組（規劃）
src/main/resources/db/migration/  # 資料庫遷移腳本（規劃）
docs/THREAT-MODEL.md  # 威脅模型
Dockerfile
docker-compose.yaml
.github/workflows/    # CI
```

以上目錄與檔案目前尚不存在。

### 履歷與面試寫法

- **以「問題 → 解法 → 實測數據」取代技術名詞堆疊**：不只寫「實作了多執行緒／Connection Pool／Message Queue」，而是寫出在什麼併發情境下重現了什麼問題（例如無鎖超賣、連線池逾時、尾端延遲飆升），改用什麼策略後，吞吐量、p95/p99 延遲與錯誤率改善了多少。
- **作品集前 30 秒呈現原則**：等實驗與壓測完成交付後，在 README 最上方優先放上「系統架構與資料流圖」、「壓測前後數據對比表」及「併發正確性測試／CI 綠燈紀錄」，讓審閱者在 30 秒內看到可驗證的工程證據。
- 只寫已交付並有證據的項目；證據包括 CI 紀錄、掃描報告、威脅模型、評測結果與壓測前後數據。
- 壓測使用模擬下游時，要說明這一點。
- 能清楚說明為什麼這樣拆分、為什麼不拆微服務、哪些項目沒做與原因，比列出更多技術名詞更有說服力。

## 演進架構

### 里程碑一：建立正確基線

以 Spring Boot 提供問答 API，使用 PostgreSQL + ORM 保存文件與片段（現有示範為 SQLite，待遷移），透過全文檢索找出候選內容，再串接一個生成模型。先固定文件集、切塊方式、檢索參數與模型版本，量測單請求流程及答案引用品質。

### 里程碑二：找出併發瓶頸

逐步增加並行請求，分別記錄 API、資料庫檢索、模型生成的吞吐量與 p50/p95/p99 延遲。確認瓶頸來自應用程式執行緒、資料庫讀寫、連線池還是模型容量，再針對測量結果調整。

### 里程碑三：保護有限資源

加入有界併發、請求佇列、逾時、取消、限流及背壓。設定佇列容量與最大等待時間，確保過載時能快速回覆，而不是讓延遲無限增加。

### 里程碑四：降低重複成本

評估問題正規化後的答案快取、檢索結果快取及批次檢索。快取鍵需包含知識庫版本和檢索／生成設定，避免資料或設定更新後回傳過期答案。以命中率及答案品質確認快取效益。

### 里程碑五：故障與品質驗證

模擬模型變慢或中斷、資料庫連線耗盡或鎖競爭、請求取消及服務重啟。檢查系統能否限制佇列、釋放資源、回報狀態，並確保答案引用來自檢索結果。

## 高併發設計概念

以下概念會沿著一次問答請求的生命週期實作與比較，並以壓測數據驗證效果。不是每個元件都必須一開始導入；先有基線，再根據瓶頸加入對應機制。

| 概念 | 在本服務中的用法 | 要避免的問題 |
| --- | --- | --- |
| 有界併發與 Semaphore | 限制同時進入向量檢索、重排及模型生成的請求數；不同下游可設定不同上限 | 執行緒、記憶體或模型工作槽被塞滿 |
| 背壓與有界佇列 | 下游繁忙時暫存有限數量請求；佇列滿或等待過久時拒絕／降級。學習版以 `ReentrantLock` + `Condition` 實作 `notEmpty` / `notFull`，再和 `ArrayBlockingQueue` 比較 | 無限排隊造成延遲持續上升與資源耗盡 |
| Admission control | 進入昂貴檢索或生成前，依併發額度、佇列長度和期限決定接收或快速回覆繁忙 | 已無法在期限內完成的工作仍消耗資源 |
| 隔艙（Bulkhead） | 將向量資料庫、重排器、模型服務使用的執行緒／連線額度分開 | 單一下游變慢拖垮整個服務 |
| 逾時、取消與 deadline 傳遞 | 將請求剩餘期限傳到檢索、重排及生成；客戶端離線或逾時後停止可取消工作 | 已無人等待的請求繼續占用昂貴資源 |
| 平行扇出與結果合併 | 比較一次查詢多個索引／檢索通道的平行執行，再合併候選片段 | 串行等待增加延遲；無限制扇出放大下游流量 |
| 批次查詢 | 將短時間內多個 embedding 或向量查詢合併成批次，設定最大批次大小和等待窗口 | 單筆呼叫成本過高，或為湊批次引入過多延遲 |
| 連線池與資源池 | 分別設定 HTTP、向量資料庫及模型連線池容量，觀察等待時間和使用率 | 連線耗盡、池過大造成下游過載 |
| 快取與請求合併（single-flight） | 快取相同檢索結果；相同問題在短時間同時到達時合併一次進行中的計算 | 熱門問題重複查詢，或快取失效瞬間大量回源 |
| 快取防擊穿與版本隔離 | 對熱門 key 使用短暫互斥／隨機過期時間；key 納入知識庫版本及檢索設定 | 快取同時過期造成尖峰，或文件更新後命中舊答案 |
| 降載與熔斷 | 依錯誤率、延遲和佇列狀態暫停呼叫故障下游，必要時只回傳檢索來源或繁忙訊息 | 故障重試形成流量風暴並擴大故障 |
| 負載測試與容量估算 | 分別做穩定併發、逐步升壓、突發流量和長時間測試 | 只看平均延遲，忽略尾端延遲與容量極限 |

### Condition Lock 實作練習

自製固定容量的 `BoundedRequestQueue`，使用一個 `ReentrantLock` 保護佇列狀態，並建立兩個 `Condition`：`notEmpty` 與 `notFull`。

- 消費者在鎖內用 `while (queue.isEmpty()) notEmpty.await()` 等待工作；生產者放入工作後呼叫 `notEmpty.signal()`。
- 生產者在鎖內用 `while (queue.size() == capacity) notFull.await()` 等待空位；消費者取走工作後呼叫 `notFull.signal()`。
- `await()` 等待時會釋放鎖，醒來後重新取得鎖；條件必須用 `while` 重查，以處理虛假喚醒及多個消費者競爭。
- 透過 `try/finally` 釋放鎖，保留中斷語意，並定義 queue 關閉時如何喚醒所有等待者。
- 鎖只保護佇列入列、出列和關閉狀態；不得在持鎖期間呼叫資料庫、檢索服務或生成模型。
- 這是學習同步原語的比較實作；服務預設可使用 `ArrayBlockingQueue`。以同一組 producer/consumer 負載比較吞吐量、等待延遲、CPU 消耗與正確性。

### 一次請求的處理路徑

```text
問題請求
  -> Admission control / 使用者限流
  -> 相同請求合併或快取查詢
  -> 有界檢索併發
  -> 平行檢索與有限批次
  -> 候選片段合併／重排
  -> 有界模型併發與生成
  -> 附引用答案；逾時、過載或依賴失效時明確降級
```

每個階段都需傳遞同一個 deadline、request id 和取消訊號，並分別記錄等待時間與執行時間。這樣才能分辨延遲來自排隊、向量檢索、重排或模型生成，而不是只調整一個全域執行緒池。

### 優化比較順序

1. 先以同步、單次檢索建立正確性和延遲基線。
2. 加入量測，找到主要瓶頸及下游可承受容量。
3. 逐項加入有界併發、超時與背壓，確認過載時延遲和資源仍有上限。
4. 再評估平行檢索、批次、快取和請求合併，記錄吞吐量、p95/p99、成本與引用品質的變化。
5. 以突發流量及下游故障驗證降載、熔斷和恢復；每項優化都保留可重現的前後數據。
## 預期元件

- Java 25、Spring Boot、Gradle Kotlin DSL
- PostgreSQL + ORM（例如 Spring Data JPA）：兩個模組共用，儲存知識庫文件與片段、借還車的站點與租借紀錄、必要的請求狀態；以 Docker Compose 在本機提供；遷移腳本放在 `db/migration`（工具待定）。現有 SQLite 示範待遷移
- PostgreSQL 全文檢索：提供第一版檢索；查詢封裝在檢索 adapter，文件與一般資料仍透過 ORM 存取。中文分詞方式尚未驗證。ORM 有助於隔離一般 CRUD，但不會抹平各資料庫的全文檢索、鎖定和併發差異
- 生成模型：根據檢索片段生成答案
- Redis：非必要，只有單機快取／限流不足且量測支持時才加入
- Micrometer／Actuator：觀察請求延遲、佇列深度、錯誤率及依賴服務狀態
- k6 或 Gatling：重現並發負載與突發流量
- Docker Compose：提供本機可重現的依賴服務，包含 Python 模型模擬服務 `model-gateway`
- Python（FastAPI 等輕量框架）：模型模擬服務、資料匯入與評測腳本；與 Java 服務以 HTTP 加 JSON 溝通
- GitHub Actions、gitleaks、Trivy、Dependabot、CodeQL 或 Semgrep：CI 與安全掃描（見「DevSecOps 範圍」）
- Spring Security：驗證與授權（見「AppSec 範圍」）

資料庫統一為 PostgreSQL，因為借還車模組要練多個 writer 同時競爭，需要行鎖與交易隔離等級的差異才有意義；單一 SQLite 資料庫同一時間只能有一個 writer，做不到。代價是本機要多維運一個資料庫服務（以 Docker Compose 處理），且測試與 CI 需要啟動 PostgreSQL。壓測結果只代表本機單節點，不宣稱多節點或高寫入的能力。ORM 隔離業務層與資料存取細節，但不同資料庫的鎖定及併發特性仍不同。

## 設計取捨與面試說明

- **為什麼選 PostgreSQL，不用 SQLite？** 借還車模組要練多個 writer 的競爭與鎖策略，SQLite 的單 writer 限制讓這些差異看不出來。專案早期用 SQLite 是為了讓讀取型 RAG 基線容易重現；規劃中的功能統一改用 PostgreSQL，現有 SQLite 示範待遷移。
- **為什麼兩個模組放同一個專案？** 這是練習用的決定：共用 Spring Boot、Docker Compose 與 CI，少一份重複設定；以 package 與 schema 分開，日後要拆成獨立專案時邊界已存在。代價是 README 與資料庫設定要更小心地分區。
- **ORM 是否代表可以無成本換資料庫？** ORM 可讓一般 CRUD 和領域邏輯少依賴特定資料庫，但 FTS 查詢、索引、交易與鎖定語意仍可能不同。以 repository／adapter 隔離差異，換庫時仍需調整實作並重新驗證。
- **為什麼先用 FTS，不先加向量資料庫？** 固定知識庫下，FTS 能提供低依賴、容易重現的檢索基線；它偏向詞彙匹配，語意檢索能力有限。先量測檢索品質，確認需要語意搜尋後，再把檢索 adapter 換成向量方案。
- **為什麼研究 Condition lock？** 自製有界佇列能展示 `ReentrantLock`、`Condition`、`await`／`signal`、虛假喚醒與關閉流程；正式預設使用成熟的 `ArrayBlockingQueue`，並用壓測比較，避免把自製同步原語當成天然更快或更安全。
- **這個佇列能否跨程序或重啟保存工作？** 不能。Condition 佇列是單一 JVM 的記憶體結構，程序結束時工作會消失；本專案先用它學習背壓與執行緒協作，若需求轉為持久化任務，再獨立評估資料庫佇列或訊息系統。
- **高併發優化的證據是什麼？** 同一負載下比較吞吐量、p95/p99、佇列等待、資源使用、資料庫鎖等待及答案引用品質；只在量測顯示改善且正確性不退步時，才保留優化。

目前程式仍是 Spring Boot 起始範本；以上是目標規格與演進路線，尚未代表這些元件已實作。

## 效能與品質驗收

每輪壓測固定文件集、問題集、模型版本、硬體／容器限制、預熱方式和測試時長，記錄：

- 每秒請求數、成功率、超時率及錯誤率
- p50、p95、p99 端到端延遲，以及排隊、檢索、生成各階段耗時
- CPU、記憶體、連線池使用量、佇列深度與最老請求等待時間
- 模型呼叫數、快取命中率及每題成本估算
- 檢索命中品質、引用正確性，以及資料不足時是否正確拒答

先建立可重現的基線，再記錄每項優化前後的數據與代價。不預先捏造吞吐量、延遲或答案品質承諾。效能提升不能以引用錯誤或拒答能力退步為代價。

## 環境設定與部署方式

- **多環境設定檔**：在 `src/main/resources/` 透過 `application.yml` 與 `application-dev.yml`、`application-staging.yml`、`application-prod.yml` 區分各環境設定（概念對應 ASP.NET Core 的 `appsettings.{Environment}.json`）。
- **Build Once, Run Anywhere（單一產物＋外部注入）**：
  - CI 只執行一次 `./gradlew bootJar` 產出**唯一一個**可執行 JAR，包成單一 Docker Image 推至 Image Registry；不在 Gradle 建置腳本中依環境分別打包或改寫 YAML。
  - 機密與環境差異設定（資料庫連線、API Key、timeout 等）不進 Git 也不包進 JAR，部署時由 Kubernetes `ConfigMap`／Secret Manager 或執行環境以環境變數注入（包含 `SPRING_PROFILES_ACTIVE`）。
  - 透過 Kubernetes Rolling Update 滾動更新，並搭配 Spring Boot Actuator（`/actuator/health`）作為 readiness／liveness probe。
- **現況說明**：目前僅保留多環境設定檔結構；Dockerfile、CI 與部署流程尚未建立（見「實作順序」階段 B）。

## 待練習清單：JPA 查詢與 DTO 映射方式

目前範例暫以 `@Query("SELECT new com.flow.one.dto.QuestionDto(q.question) ...")` 直接投影，後續可依情境練習以下三種業界更常見的做法：

1. **Repository 回傳 Entity + Service / MapStruct 轉 DTO（一般 CRUD 主流）**
   - Repository 使用 Spring Data 方法命名查詢（例如 `List<Question> findAllByOrderByQuestionIdAsc(Pageable pageable)`），不手寫 `@Query` 字串。
   - Service 透過 `MapStruct`（編譯期生成轉換程式）或 `QuestionDto.from(entity)` 轉成 DTO，兼顧分層邊界與重構安全。
2. **Spring Data Interface Projection（部分欄位查詢）**
   - 定義投影介面（例如 `interface QuestionView { String getQuestion(); }`），由 Repository 直接回傳，避免撈出整顆 Entity 與無關關聯，也不必在 JPQL 寫死 `new 全路徑(...)`。
3. **QueryDSL / jOOQ（複雜動態條件與多表查詢）**
   - 以型別安全的 Java DSL 組合動態條件與 `Projections.constructor(...)`，適合多條件篩選、跨表 Join 與報表查詢。

## 待練習清單：多執行緒、Connection Pool 與寫入競爭（股價情境）

以**真實 TWSE 股價行情 + 模擬券商帳戶下單**為情境，透過 JUnit 5 整合測試與本機 PostgreSQL（`localhost:5432/one`）練習語法與底層概念（資料表見 [V2__init_stock_tables.sql](src/main/resources/db/migration/V2__init_stock_tables.sql)，匯入腳本見 [import_twse_postgres.py](scripts/import_twse_postgres.py)）：

- **資料設計**：
  - `stocks`、`daily_prices`（TWSE 上市個股與近 3 個月日線行情）：練多執行緒平行讀取與彙總。
  - `trading_accounts`（帳戶餘額 `cash_balance` 與 `version`）：練多執行緒同時扣款買進的寫入競爭。
  - `positions`（帳號持倉 `quantity` 與 `version`）：練多執行緒同時賣出／買賣併發的庫存圈存競爭。
  - `trade_orders`（委託單與 `idempotency_key`）：練冪等性防重試，並用來核對 `初始餘額 - SUM(BUY 金額) == 剩餘餘額`。
- **實驗 1 — HikariCP Connection Pool 排隊與逾時**：
  - 在 `application-dev.yml` 將 `maximum-pool-size` 設小（例如 `3`）、`connection-timeout` 設為 `2000` ms，用 `CountDownLatch` 讓 10 個執行緒同時查詢 `daily_prices`（搭配 `pg_sleep` 模擬慢查詢），觀察連線借用、排隊與 `SQLTransientConnectionException`。
- **實驗 2 — Platform Threads vs Java 25 Virtual Threads**：
  - 比較 `Executors.newFixedThreadPool(...)` 與 `Executors.newVirtualThreadPerTaskExecutor()` 執行同一批 DB I/O，驗證「瓶頸在 Connection Pool 時，增加執行緒不會讓 DB 變快」。
- **實驗 3 — `CompletableFuture` 平行查詢與彙總**：
  - 以 `CompletableFuture.supplyAsync(...)` 同時查詢多檔股票（如 `2330`、`2317`、`0050`）並用 `CompletableFuture.allOf(...)` 合併結果。
- **實驗 4 — 多執行緒寫入競爭（券商風控鎖定兩大情境）**：
  - **真實世界為什麼會發生同帳號搶自己資金／庫存？**
    - **連點與重試**：使用者在 App 按下單，網路抖動轉圈圈又多按幾下，多筆相同請求同毫秒打進券商 API。
    - **多策略／多終端並發**：量化程式交易（同一帳號跑多個策略同時觸發停損）或電腦＋手機同時下單。
    - **成交回報 vs 手動改單**：交易所剛回報部分成交，同一瞬間使用者按下全數賣出。
  - **情境 A — `trading_accounts.cash_balance`（買單搶現金）**：
    - 20 個執行緒同時對 `acc-001` 下 `BUY` 單，讀取並扣減同一列的 `cash_balance`。
    - 無鎖時預期重現 **Lost Update** 或 **餘額超扣成負數**。
  - **情境 B — `positions.quantity`（賣單／買賣併發搶持倉）**：
    - 20 個執行緒同時對 `(acc-001, 2330)` 下 `SELL` 單（或一買一賣同時發生），讀取並扣減同一列的 `quantity`。
    - 無鎖時預期重現 **無券賣超（負數）** 或 **庫存數量更新遺失**。
  - **四種解法對照比較**（實作於同一個下單邏輯並比較吞吐量與正確性）：
    1. **無鎖基線（先查再改）**：證明問題存在，核對 `trade_orders` 總額與帳戶／持倉餘額對不上。
    2. **樂觀鎖（`@Version`）**：在 `TradingAccount` / `Position` 加上 `@Version`，衝突時捕獲 `ObjectOptimisticLockingFailureException` 並重試。
    3. **悲觀鎖（`SELECT ... FOR UPDATE`）**：Repository 使用 `@Lock(LockModeType.PESSIMISTIC_WRITE)` 讓資料庫行鎖排隊，比較鎖等待與重試成本。
    4. **條件式原子更新 + 冪等鍵**：以 `UPDATE ... SET cash_balance = cash_balance - :amt WHERE account_id = :id AND cash_balance >= :amt` 搭配 `trade_orders.idempotency_key`（`UNIQUE`）擋下網路重試。

## 待練習清單：高併發進階防護（寫入鎖、限流 Timeout、Message Queue）

在 Virtual Thread（`spring.threads.virtual.enabled: true`）與 HikariCP Connection Pool 就緒後，高併發實戰還需處理以下三個核心議題（以下為規劃中的練習項目，尚未實作）：

1. **確保併發寫入「不算錯」（鎖與原子操作）**
   - 解決大量請求同時扣款／搶庫存造成的超賣與 Lost Update（對應上方「實驗 4」）。
   - 單機／單 DB 情境優先練習：**資料庫條件式更新**（`WHERE stock > 0`）、**樂觀鎖**（`@Version`）、**悲觀鎖**（`SELECT ... FOR UPDATE`）；跨多台服務實例時，再評估 **Redis 分散式鎖**。
2. **超過極限時保護自己（限流 ＋ Timeout）**
   - **Timeout**：對資料庫查詢、外部 HTTP API 與連線池借用明確設定逾時上限（例如 3～5 秒），避免單一下游變慢拖垮整台服務。
   - **限流（Rate Limiting）**：超出系統負荷的流量在入口直接拒絕並回傳 `429 Too Many Requests`（例如 Bucket4j / Resilience4j / Semaphore），避免雪崩效應。
3. **削峰填谷（Message Queue）**
   - 將「下單／問答完成後的寄信、寫報表、算點數、稽核紀錄」等非即時必要工作抽離 HTTP 主流程，丟進 **Kafka / RabbitMQ** 非同步消化，避免在單一請求內佔用連線與執行緒硬扛尖峰流量。

## 待練習清單：前端工程與前後端整合（規劃／選做）

若後續補上前端介面，可比照後端「逐項實作＋前後量測」的方式練習以下重點（建議優先順序：先站穩後端高併發與鎖策略，再補齊與後端最相關的 **Point 1～3**；以下皆為規劃項目，尚未實作）：

- **Point 1 — 請求競態控制（`AbortController` / TanStack Query）**：
  - **做法**：快速切換查詢關鍵字或股票代號時，取消尚未完成的舊 HTTP 請求，避免「早發晚回」的舊結果覆蓋最新畫面，並加入請求去重與快取失效策略。
  - **驗證**：用 Chrome DevTools Network 模擬慢速網路，快速連切兩次查詢，確認舊請求狀態為 `canceled` 且畫面不被舊資料覆蓋。
- **Point 2 — 防連點與冪等鍵串接（Idempotency-Key ＋ 樂觀更新）**：
  - **做法**：送出下單／借車／昂貴問答前在前端生成 `Idempotency-Key`（UUID）、鎖定按鈕防連點，並練習樂觀更新（Optimistic Update）與失敗回滾，與後端唯一約束聯合驗證不重複扣款。
  - **驗證**：連點送出或重送同一個 `Idempotency-Key`，確認 UI 正確鎖定、失敗能回滾且後端只成立一筆紀錄。
- **Point 3 — 串流與高頻渲染效能（SSE / 節流 / Virtual Scrolling）**：
  - **做法**：處理 RAG 串流（SSE）逐字輸出或大量股價列表（上萬筆資料）時，搭配 `requestAnimationFrame`／節流合併更新與虛擬列表，避免大量 DOM 重繪卡死主執行緒。
  - **驗證**：用 Chrome DevTools Performance 面板錄製 10,000 筆資料捲動或 SSE 高頻更新，對比優化前後的 FPS 與 Long Task 是否消失。
- **Point 4 — 前端安全與認證邊界（XSS / CSP / Token 併發刷新）**：
  - **做法**：渲染 AI 回傳的 Markdown 與引用片段時進行消毒（Sanitize）防範 XSS；並練習當 5 支並行 API 同時回 `401` 時，透過單一 Promise 鎖（Single-flight）只發一次 Refresh Token 請求。
  - **驗證**：刻意同時發出 5 支過期 Token 的 API，確認 Network 面板中僅送出 1 次 `/refresh` 請求。
- **Point 5 — 跨端型別契約與載入優化（OpenAPI Codegen / Lazy Loading / Web Vitals）**：
  - **做法**：由本專案已引入的 `springdoc-openapi` 匯出 API Spec 自動生成前端 TypeScript 型別，搭配路由 Code Splitting 減少初始載入體積。
  - **驗證**：確認後端 DTO 異動時前端型別檢查能編譯報錯，並透過 Lighthouse 檢視 LCP / INP / CLS 指標。

## 架構演進構想：股票交易核心 ＋ 財報 RAG 拆服務方案（草案）

若後續將 RAG 問答題材對齊本專案既有的 TWSE 股價與模擬下單場景，可依真實架構痛點（而非單純依業務名詞硬拆）演進為精簡的 2～3 個微服務（以下為架構構想，尚未實作）：

- **為什麼這樣拆不硬要（三大正當理由）**：
  1. **故障隔離（Blast Radius）**：交易與行情核心要求毫秒級延遲與強一致性（ACID 扣款、鎖與冪等）；RAG 問答屬秒級 LLM 等待且易受外部模型限流／逾時影響。拆開後即使盤中 RAG 被打爆或 OOM 重啟，也絕不拖垮下單與停損流程。
  2. **獨立擴容與負載特性不同**：下單／行情為高頻短連線（重 DB 連線池與行鎖）；RAG 為長連線串流（SSE、重排隊與熔斷），兩者擴容指標完全不同。
  3. **異質技術棧（Polyglot）**：Java（Spring Boot）負責高併發核心 API、風控鎖、限流與熔斷；Python（FastAPI）負責財報 PDF 切塊、模型呼叫／壓測模擬與評測腳本。
- **股票 RAG 知識庫範圍**：
  - 精選 5～10 檔熱門台股（如 `2330` 台積電、`2317` 鴻海、`2454` 聯發科）的公開法說會簡報／年報摘要／公開重訊作為知識庫。
  - 回答財務或展望問題時強制附上來源文件與段落引用；超出資料範圍的問題（例如股價預測）明確拒答，凸顯金融場景的防幻覺與可稽核性。
- **精簡服務邊界（最多 2～3 個服務）**：
  ```text
  1. trading-service (Java / Spring Boot)  # 核心：股價行情、帳戶扣款、持倉鎖、冪等（毫秒級）
  2. rag-service     (Java / Spring Boot)  # 問答：財報檢索、引用驗證、限流熔斷（秒級、可降級）
  3. model-gateway   (Python / FastAPI)    # 下游：財報切塊、LLM 呼叫／壓測延遲模擬
  ```
- **漸進式演進路線（避免過早分散式單體）**：
  - **階段 1**：先維持 Java 模組化單體（以 package 嚴格隔離 `stock` / `trading` 與 `rag`），搭配獨立的 Python `model-gateway`（2 個服務）。
  - **階段 2**：等核心邏輯與壓測穩定後，再透過 Docker Compose 將 `rag` 獨立部署為 `rag-service`，並以實驗驗證「將 `rag-service` 壓垮或關閉時，`trading-service` 下單與行情 API 仍維持毫秒級正常運作」。

## 下一步行動（Next Todo）

1. **Global Exception 全域例外處理**（規劃中，尚未實作）：
   - 於 `src/main/java/com/flow/one/exception/` 建立 `@RestControllerAdvice`（`GlobalExceptionHandler`），集中攔截自訂業務例外、`@Valid` 參數驗證例外（`MethodArgumentNotValidException`）、型別／格式錯誤與未預期系統例外。
   - 統一錯誤回應格式（對齊既有 `com.flow.one.dto.ApiResponse.error(...)` 或採用 Spring Boot 4 內建的 RFC 9457 `ProblemDetail`），明確對應 HTTP 狀態碼（`400` / `401` / `403` / `404` / `409` / `500`），對外隱藏 stack trace 與內部細節，並以 MockMvc 測試涵蓋各錯誤情境。
2. **Log 輸出管理（Structured Logging 與請求追蹤）**（規劃中，尚未實作）：
   - 統一使用 SLF4J（`@Slf4j`）＋ Logback，不混用 `System.out.println`；於 `application-dev.yml`／`application-prod.yml` 分環境控管 log level、輸出格式（本機易讀 vs 正式環境 Spring Boot 內建 Structured Logging JSON）與檔案輪替策略（rolling policy）。
   - 透過 `OncePerRequestFilter` ＋ MDC 注入 `requestId`／`traceId` 串起整條請求鏈路（並於 `finally` 清除、留意 Java 25 Virtual Threads／非同步 context 傳遞）。
   - 規範分級與敏感資料邊界：`4xx` 業務／驗證錯誤記 `WARN`、`5xx` 未預期例外記 `ERROR` 並記錄 stack trace；不記錄密碼、Token 或敏感 payload。
3. **Authorization 權限管理（Spring Security 認證與授權）**（規劃中，尚未實作）：
   - 於 `gradle/libs.versions.toml` 與 `build.gradle.kts` 引入 `spring-boot-starter-security`，建立無狀態（`SessionCreationPolicy.STATELESS`）的 `SecurityFilterChain`，明確區分公開端點（如 `/api/health`、OpenAPI 文件）與受保護 API。
   - 實作認證（JWT Bearer Token 或 API Key Filter）與授權（RBAC 角色／權限控管，搭配 `@EnableMethodSecurity` 與 `@PreAuthorize`，以及資源所有權檢查防止越權存取／IDOR）。
   - 客製 `AuthenticationEntryPoint`（`401`）與 `AccessDeniedHandler`（`403`），讓安全層拒絕回應與全域錯誤格式一致並寫入稽核日誌；以 `spring-security-test` 驗證未登入、權限不足與合法存取情境。
4. **實作與驗證 Race Condition（寫入競爭）**：先寫出無鎖基線重現併發超賣／Lost Update，再逐一實作條件式原子更新、樂觀鎖（`@Version`）與悲觀鎖（`SELECT ... FOR UPDATE`）並確認對帳一致（對應「實驗 4」）。
5. **執行壓力測試**：在固定併發負載下（多執行緒測試／k6），測試不同鎖策略與 Virtual Thread／Connection Pool 設定的表現。
6. **整理前後比對結果**：彙整各方案的正確性（超賣筆數）、吞吐量、p50／p95／p99 延遲、重試率與錯誤率對比表，作為可驗證的實測證據。

## 執行目前範本

需要 Java 25 JDK；使用專案內 Gradle Wrapper：

```powershell
./gradlew.bat bootRun
```

本機指定其他 profile 啟動：

```powershell
./gradlew.bat bootRun --args='--spring.profiles.active=staging'
```

目前範本健康檢查：`GET http://localhost:8080/api/health`。

```powershell
./gradlew.bat test
```

這份 README 描述預定完成的作品集專案。只有在相應功能、壓測和品質檢查實際完成後，才應把它們列為已交付成果。
