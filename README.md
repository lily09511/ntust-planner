# 台科大排課助手

**👉 網站：[https://ntust-planner.pages.dev](https://ntust-planner.pages.dev)**

非官方的台科大排課工具：選科系、年級、班級後自動排入必修，拖曳排課、預覽、課程大綱與網路評價。

- 網站放在 **Cloudflare Pages**（免費），內容就是 `public/` 資料夾。
- 資料由 **GitHub Actions** 每天台灣時間 03:17 自動從台科大課程查詢系統更新，有變動才存回，Cloudflare 會自動重新部署。課程大綱每週日更新一次。

## 資料夾

| 路徑 | 內容 |
|---|---|
| `public/index.html` | 網頁本身 |
| `public/data.json` | 課程、班級課表、體育分配（自動更新） |
| `public/outline.json` | 課程大綱（自動更新） |
| `public/reviews.json` | 網路評價（手動整理，要新增就改這個檔） |
| `scripts/` | 抓資料、整理資料的程式 |
| `.github/workflows/update.yml` | 每天自動更新的排程 |

## 第一次設定

### 1. 放到 GitHub
1. 到 github.com 註冊／登入，右上角「+」→「New repository」。
2. Repository name 填 `ntust-planner`，選 **Private** 或 Public 都可以，按「Create repository」。
3. 在新的 repo 頁面點「uploading an existing file」，把這個資料夾**裡面**的 `public`、`scripts`、`README.md`、`.gitignore` 拖進去，按「Commit changes」。
4. `.github` 是隱藏資料夾，拖曳時可能被略過。請點「Add file」→「Create new file」，檔名打 `.github/workflows/update.yml`，把同名檔案的內容整個貼上，按「Commit changes」。

### 2. 讓 GitHub Actions 能存回資料
repo 的「Settings」→「Actions」→「General」→ 最下面「Workflow permissions」選 **Read and write permissions** → Save。

### 3. 接上 Cloudflare Pages
1. 登入 Cloudflare → 左邊「Workers & Pages」→「Create」→ 選「Pages」分頁 →「Connect to Git」。
2. 授權 GitHub，選 `ntust-planner`。
3. 設定：
   - Framework preset：**None**
   - Build command：**留空**
   - Build output directory：**public**
4. 按「Save and Deploy」。完成後會拿到 `https://ntust-planner.pages.dev` 這類網址，傳給同學就能用。

### 4. 手動跑一次更新（確認排程正常）
repo 的「Actions」分頁 → 左邊「更新課程資料」→「Run workflow」。勾選「也更新課程大綱」會多花約 20 分鐘。跑完是綠色勾勾就代表正常。

## 費用與注意事項
- Cloudflare Pages 免費方案、GitHub Actions 每月免費額度都足夠，這個專案每月大約只用掉 200 分鐘。
- 同學的課表只存在各自的瀏覽器，網站和 GitHub 都不存任何個人資料。
- 如果 repo 很久沒有變動，GitHub 可能會暫停排程並寄信通知，點信裡的連結重新啟用就好。
- 非官方工具，選課請以學校系統為準。

## 群組功能（`group` 分支）
建立群組、輸入代碼加入，就能比對朋友的課表、看大家都有空的時段和一起修的課。後端是 `functions/api/group/`（Cloudflare Pages Functions），資料存在 Cloudflare KV。

第一次使用要在 Cloudflare 設定一次：
1. 左邊「Storage & Databases」→「KV」→「Create」，名稱填 `ntust-groups`。
2. 回到 Pages 專案 →「Settings」→「Bindings」（或「Functions」→「KV namespace bindings」）→「Add」→ 類型選 KV namespace，**Variable name 填 `GROUPS`**，選剛剛建立的 `ntust-groups`。Production 和 Preview 都要加。
3. 到「Deployments」對最新的部署按「Retry deployment」，讓設定生效。

## 帳號同步（`account` 分支）
右上角「登入」可以用暱稱註冊（密碼選填），之後在別的裝置登入就會帶入同一份課表和群組身分。後端是 `functions/api/account/`，跟群組共用同一個 KV（`GROUPS`），不用另外設定。沒設密碼的帳號只要暱稱就能登入；有設的話只存 PBKDF2 雜湊，忘記無法找回。

## 修課紀錄與畢業進度（`transcript` 分支）
右上角「修課紀錄」可以貼上學生資訊系統的歷年成績，計算每學期與歷年 GPA、已修學分、各類別離畢業還差多少，並列出系上必修哪些修過、哪些還沒修。

- `public/reqs.json`：各系四年必修清單，從各年級上、下學期班級課表整理（每天自動更新）。
- `public/grad.json`：各系畢業學分預設值，目前只有工管系；其他系可以在網站上自己填。
- 成績預設只存在自己的裝置；勾選後才會跟帳號同步。
- GPA 以 A+ 4.3、A 4.0、A- 3.7、B+ 3.3、B 3.0、B- 2.7、C+ 2.3、C 2.0、C- 1.7、D 1.0、E/X 0 計算；「通過」只計學分、不計 GPA；不及格計入 GPA 但不給學分。

- 有設定輔系或雙主修的話，修課紀錄裡會另外列出輔系／雙主修的進度，依入學學年度（今年二年級＝114，其他年級往前推）對照教務處公告的應修科目表；算進輔系／雙主修的課不會再計入主修的學分。目前整理了工管、企管、資管、財金學程，資料在 `public/minors.json`。

## 三校聯盟課程、自訂行程

側欄「三校／自訂」分頁可以新增台大、師大的課（自己填課名、老師、學分、時間，可選算在哪一類學分），或打工、社團這類自訂行程（不算學分）。新增後會放進課表、參與衝堂檢查、群組比對，登入的話也會跟帳號同步。

## LINE 分帳單（`/split/`）

跟排課助手分開的獨立小工具，借用同一個 Cloudflare Pages 和 KV（`GROUPS`，鍵的開頭是 `split:`）。網頁在 `public/split/`，後端在 `functions/api/split/`。知道連結的人都能看和修改，資料不會自動過期。

不用任何設定就能把邀請和結算分享到 LINE（手機走 LINE 分享網址，電腦改成複製文字）。想要在 LINE 裡直接選群組傳送、自動帶入 LINE 名稱，需要 LIFF：

1. 到 LINE Developers 建立 Provider 和 LINE Login channel。
2. 在 channel 的「LIFF」分頁按「Add」：Size 選 Full，Endpoint URL 填 `https://ntust-planner.pages.dev/split/`，Scopes 勾 `openid` 和 `profile`，並啟用 shareTargetPicker。
3. 把拿到的 LIFF ID 填進 `public/split/index.html` 的 `LIFF_ID`，並把 channel 設為 Published，朋友才能用。

### 拍照匯入

「按餐點分」可以拍菜單劃記或帳單，自動填好餐點和金額。辨識用 Cloudflare Workers AI（模型寫在 `functions/api/split/[[path]].js` 的 `MODEL`），每天有免費額度，用完當天就不能辨識，手動輸入不受影響。照片不會存下來。

第一次使用要在 Cloudflare 開通：Pages 專案 →「Settings」→「Bindings」→「Add」→ 選 Workers AI，**Variable name 填 `AI`**，Production 和 Preview 都要加，再到「Deployments」對最新的部署按「Retry deployment」。
