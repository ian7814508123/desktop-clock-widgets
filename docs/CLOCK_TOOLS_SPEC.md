# 功能新增規格書：鬧鐘、計時器、碼錶與桌面 Widget 多情境狀態連動

> **文件版本**：v1.1  
> **適用專案**：`DeskClockWidgets`（`com.ian.deskclockwidgets`）  
> **範圍**：主 APP 工具中心（漢堡選單 4 分頁與分類收合設定）、Android 通知列快捷狀態、桌面 Glance Widget 右下角自適應狀態膠囊／Icon 與後續 Widget 互動演進方案

---

## 一、功能概述與設計目標

為 `DeskClockWidgets` 補齊日常最常用的三項計時工具——**鬧鐘（Alarm）**、**計時器（Timer）**、**碼錶（Stopwatch）**，並將其與現有的桌面時鐘 Widgets 深度整合，打造「全螢幕桌面時鐘 × 即時工具中心 × 桌面動態狀態指示」的一體化體驗。

### 核心設計原則
1. **功能與操作邏輯對齊 Google Clock**：降低學習成本，僅保留高頻使用的「鬧鐘、計時器、碼錶」（**不納入**世界時鐘與就寢時間）。
2. **保留品牌視覺風格**：沿用本專案深色極簡介面（`#0E0E12` / `#1A1A22` 表面層、天青 `#81C7D4` 主色、薄荷綠 `#5DAC81` 強調色）。
3. **主 APP 全螢幕手勢不變**：主畫面的上下滑動／雙指換款式／防誤觸鎖定維持原樣，工具中心收斂在右上角**漢堡選單（`☰`）**。
4. **桌面 Widget 多情境即時連動**：單一工具運作時於時鐘右下角展開為「**Icon＋時間**」膠囊；多項工具同時運作時自動收合為並排圓形 Icon，且皆支援**獨立點擊直達對應工具**與**外觀自訂**。

---

## 二、主 APP 入口與導覽架構

### 1. 右上角控制列調整（`MainActivity.kt`）
- 左側：保留現有「鎖定／解鎖」圓形按鈕。
- 右側：原「設定齒輪按鈕」改為 **漢堡選單按鈕（`☰`）**。

### 2. 工具中心 4 分頁容器
點開漢堡選單後開啟全螢幕／大卡片面板，頂部固定分段標籤列：

| 分頁索引 | 名稱 | 內容 |
| :---: | :--- | :--- |
| `0` | **鬧鐘** | 鬧鐘卡片列表、新增／編輯、星期重複、鈴聲與震動設定 |
| `1` | **計時器** | 多組倒數計時器、快捷數字鍵盤、圓環倒數與 `+1 分鐘` |
| `2` | **碼錶** | 毫秒級大字體計時、開始／停止、重設、單圈紀錄（Laps） |
| `3` | **設定** | 整合現有 APP 設定對話框全部項目（含新增的通知／聲音／鬧鐘權限管理） |

### 3. Deep Link 跳轉規格（供桌面 Widget 與通知列使用）
`MainActivity` 支援接收額外參數直接開啟指定分頁：
- `Intent Extra`：`EXTRA_OPEN_TOOL_TAB: String`（`"alarm"` / `"timer"` / `"stopwatch"` / `"settings"`）
- 支援 `onNewIntent` 與冷啟動，點擊 Widget 右下角對應 Icon 或通知欄主體時，立即展開漢堡選單並切換至目標分頁。

---

## 三、三大核心工具功能規格

### 1. 鬧鐘（Alarm）
- **主畫面列表**：
  - 每張鬧鐘卡片顯示：重複星期（如「週一到週五」／「僅一次」）、大字體時間（如 `08:30`）、右側開關 `Switch`；右下角提供浮動 `+` 新增按鈕。
- **展開／編輯介面**：
  - **時間選擇**：Material 3 `TimePicker`（支援圓盤拖曳與鍵盤輸入切換）。
  - **重複星期**：`日 一 二 三 四 五 六` 圓形多選按鈕；未勾選任何星期時為單次鬧鐘。
  - **暫停鬧鐘（Skip / Pause）**：支援跳過下一次響鈴或自訂暫停日期區間。
  - **鬧鐘名稱**：自訂標籤文字（響鈴畫面與通知列同步顯示）。
  - **鈴聲選擇**：透過系統 `RingtoneManager` 挑選鬧鐘鈴聲（支援靜音選項）。
  - **震動開關**：獨立控制該鬧鐘是否震動。
  - **操作按鈕**：底部提供「刪除」與「儲存」。
- **排程與響鈴機制**：
  - 使用 `AlarmManager.setAlarmClock(...)` 註冊（系統最高優先級，不受 Doze 省電模式限制，並自動在系統狀態列顯示鬧鐘圖示）。
  - **前 30 分鐘預告通知**：於響鈴前 30 分鐘觸發靜音預告通知（顯示鬧鐘時間與名稱），附帶「**提前關閉**」快捷動作鈕。
  - **到點響鈴**：啟動前景響鈴服務（播放鈴聲＋漸強音量＋震動），並透過 `Full-Screen Intent` 於鎖屏狀態直接彈出全螢幕響鈴介面（提供「貪睡」與「關閉」）。
  - **重開機／改時區恢復**：`BOOT_COMPLETED`、`TIME_SET`、`TIMEZONE_CHANGED` 廣播自動重算並重排所有啟用中的鬧鐘。

### 2. 計時器（Timer）
- **新增與管理**：
  - 支援同時建立與運行**多組獨立倒數計時器**（各自可設定名稱與倒數時長）。
  - 倒數基準採用單調時鐘 `SystemClock.elapsedRealtime() + remainingMillis`，避免切換背景或手動修改系統時間造成倒數偏差。
- **操作控制**：
  - 圓形進度環＋大字體剩餘時間顯示。
  - 提供「開始／暫停」、「`+1:00` 加一分鐘」、「重設」、「刪除」。
- **到點與通知列**：
  - 運行中於通知列顯示進行中通知（原生倒數 `Chronometer`，零耗電即時跳秒），附帶「暫停／繼續」、「`+1 分鐘`」、「重設」快捷按鈕。
  - 倒數歸零時由 `AlarmManager` 準時喚醒響鈴與震動，通知列與全螢幕提示提供「停止」與「`+1 分鐘`」。

### 3. 碼錶（Stopwatch）
- **畫面與操作**：
  - 大字體 `MM:SS.cc`（或 `H:MM:SS.cc`）毫秒顯示。
  - 品牌配色大型膠囊主按鈕：**「開始」**（天青／薄荷）↔ **「停止」**（珊瑚紅）。
  - 次要膠囊按鈕：**「重設」**、**「單圈計時（Lap）」**。
  - 單圈紀錄列表：顯示圈次編號、單圈耗時與累計時間。
- **計時與通知列**：
  - 僅持久化 `startElapsedRealtime`、`accumulatedMillis`、`isRunning` 與 `laps`；前景開啟畫面時高頻刷新毫秒，退到背景停止 UI 迴圈以省電。
  - 運行／暫停期間於通知列顯示原生正數 `Chronometer`，並提供「**暫停／開始**」、「**重設**」（或「單圈」）快捷按鈕，不需打開 APP 即可直接操作。

---

## 四、通知列狀態、權限與背景執行規範

### 1. 權限清單（`AndroidManifest.xml`）
| 權限 | 適用版本 | 用途與防呆策略 |
| :--- | :--- | :--- |
| `POST_NOTIFICATIONS` | Android 13+ | 顯示碼錶／計時器進行中通知、鬧鐘前 30 分預告與響鈴通知；首次啟用工具時引導授權 |
| `VIBRATE` | 全部 | 鬧鐘與計時器到點震動 |
| `USE_EXACT_ALARM` / `SCHEDULE_EXACT_ALARM` | Android 12+ | 確保計時器與每分鐘 Widget 準時觸發；未授權時安全降級不閃退 |
| `USE_FULL_SCREEN_INTENT` | Android 10+ (14+ 需檢查) | 鎖屏狀態下全螢幕顯示響鈴畫面；Android 14+ 若未授予則於設定頁提供快速前往授權入口 |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK` / `SPECIAL_USE` | Android 14+ | 響鈴播放鈴聲時維持前景服務不被系統回收 |
| `RECEIVE_BOOT_COMPLETED` | 全部（已有） | 裝置重開機後自動恢復已啟用之鬧鐘與倒數計時器 |

### 2. 通知頻道（Notification Channels）
| Channel ID | 重要性 | 行為說明 |
| :--- | :--- | :--- |
| `channel_alarm_ringing` | `IMPORTANCE_HIGH` | 鬧鐘／計時器到點響鈴（支援 Full-Screen Intent、繞過靜音／震動） |
| `channel_alarm_upcoming` | `IMPORTANCE_DEFAULT` | 鬧鐘前 30 分鐘靜音預告通知（附帶「提前關閉」按鈕） |
| `channel_ongoing_tools` | `IMPORTANCE_LOW` | 碼錶／計時器進行中常駐狀態列（靜音、不打擾，含快捷控制按鈕） |

### 3. 設定頁權限與聲音設定區塊
於漢堡選單第 4 分頁「設定」新增「**鬧鐘、通知與聲音**」區塊：
- 通知權限狀態檢查與一鍵開啟系統設定
- 精準鬧鐘／鎖屏全螢幕權限檢查（Android 14+）
- 預設鬧鐘鈴聲、貪睡時長（預設 10 分鐘）、漸強音量秒數、計時器鈴聲與震動開關

---

## 五、桌面 Widget 右下角「多情境自適應狀態膠囊／Icon」規格

### 1. 自適應顯示規則（對應設計草圖）
在 [`DeskClockGlanceWidget.kt`](../app/src/main/java/com/ian/deskclockwidgets/widget/DeskClockGlanceWidget.kt) 時鐘區塊**右下角**（與左下角日期對稱）新增狀態區：

| 啟用中工具數量 | 顯示形態 | 內容細節 |
| :---: | :--- | :--- |
| **0 項** | 隱藏 | 不佔用任何空間，維持純淨時鐘畫面 |
| **僅 1 項** | **展開膠囊（Pill）**：`[Icon] 時間` | - **鬧鐘**：顯示「響鈴時間（如 `07:00`）」或「剩餘時間（如 `-1:30`）」二選一<br>- **計時器**：顯示倒數剩餘時間（透過原生倒數 `Chronometer` 每秒零耗電跳動）<br>- **碼錶**：顯示累計時間（透過原生正數 `Chronometer` 每秒零耗電跳動，精準至秒 `MM:SS`） |
| **2 項以上** | **收合圓形 Icon 列**：`[Icon1] [Icon2] ...` | 空間有限時自動收合為並排圓形 Icon，各工具以預設辨識色或自訂色區分 |

### 2. 獨立點擊跳轉行為
- 每個膠囊與每顆收合後的圓形 Icon 皆綁定獨立 `actionStartActivity`（帶入對應 `EXTRA_OPEN_TOOL_TAB`）。
- 即使該 Widget 開啟了 `isLocked = true`（鎖定防誤開 Widget 編輯器），**點擊右下角工具膠囊／Icon 仍可直接開啟 APP 跳轉對應工具**。

### 3. 響應式尺寸相容（對齊 [WIDGET_STYLE_GUIDE.md](../WIDGET_STYLE_GUIDE.md)）
- `2×1`（Small Bar）：空間過窄，**自動隱藏**右下角狀態區。
- `2×2`（Small Square）、`4×1`（Medium Bar）：支援單項精簡膠囊與多項收合 Icon。
- `4×2`（Large Desk，含單區塊與雙區塊 70% 時鐘區）與摺疊機展開大尺寸：完整支援「單項膠囊 / 多項收合 Icon」。

### 4. Widget 外觀編輯器可自訂項目
於 [`WidgetConfigActivity.kt`](../app/src/main/java/com/ian/deskclockwidgets/ui/WidgetConfigActivity.kt) 的「**外觀調整**」模式新增目標節點 **`工具狀態`**（對應 [`WidgetInstanceConfig`](../app/src/main/java/com/ian/deskclockwidgets/data/WidgetPreferencesRepository.kt) 新欄位）：

| 欄位名稱 | 預設值 | 說明 |
| :--- | :--- | :--- |
| `showToolStatusBadge` | `true` | 是否於桌面 Widget 右下角顯示鬧／計／碼狀態 |
| `toolBadgeColorMode` | `SEMANTIC` | `SEMANTIC`（鬧紅／計綠／碼藍等預設區分色）／`FOLLOW_TEXT`（跟隨日期字體色）／`CUSTOM`（自訂調色盤） |
| `toolBadgeCustomColorArgb` | `0` | 自訂顏色模式下的 ARGB 色碼（支援 HSV 調色盤） |
| `toolBadgeBgOpacity` | `35` | 膠囊／圓形底板透明度（`0% ~ 100%`） |
| `toolBadgeScalePercent` | `100` | 膠囊與 Icon 縮放倍率（`80% ~ 130%`） |
| `alarmBadgeDisplayMode` | `RING_TIME` | 鬧鐘膠囊時間顯示方式：`RING_TIME`（響鈴時間 `07:00`）或 `REMAINING`（剩餘時間 `-1:30`） |

---

## 六、資料架構與模組規劃

### 系統資料流
```mermaid
flowchart LR
    UI["主 APP 漢堡選單 4 分頁<br/>(鬧鐘 / 計時器 / 碼錶 / 設定)"] --> Repo["ClockToolsRepository<br/>(持久化狀態與清單)"]
    Notif["通知列快捷按鈕<br/>(ToolActionReceiver)"] --> Repo
    AlarmMgr["AlarmManager<br/>(準點響鈴 / 前30分預告)"] --> Service["ToolAlertService<br/>(鈴聲 / 震動 / 全螢幕響鈴)"]
    Repo --> AlarmMgr
    Repo --> NotifMgr["ToolNotificationManager<br/>(通知列 Chronometer 與預告)"]
    Repo --> Widget["DeskClockGlanceWidget<br/>(右下角自適應膠囊 / Icon)"]
    Widget -->|點擊獨立 Icon| UI
```

### 預計新增與修改檔案清單
- **資料與核心邏輯（新增）**：
  - `data/ClockToolsModels.kt`：`AlarmItem`、`TimerItem`、`StopwatchState`、`ActiveToolsSummary` 資料模型
  - `data/ClockToolsRepository.kt`：以 DataStore / JSON 持久化所有鬧鐘、計時器、碼錶狀態，並提供 `Flow<ActiveToolsSummary>` 供 Widget 訂閱
  - `tools/ToolNotificationManager.kt`：管理 3 個通知頻道、碼錶／計時器進行中 `Chronometer` 通知、鬧鐘前 30 分預告通知
  - `tools/ToolActionReceiver.kt`：處理通知欄快捷按鈕（開始／暫停／重設／+1 分鐘／提前關閉）與系統重開機恢復
  - `tools/ToolAlarmScheduler.kt`：封裝 `AlarmManager.setAlarmClock`（鬧鐘）與 `setExactAndAllowWhileIdle`（前 30 分預告、計時器到點）
  - `tools/ToolAlertService.kt` + `ui/AlarmRingingActivity.kt`：前景響鈴服務（鈴聲＋漸強＋震動）與鎖屏全螢幕響鈴畫面
- **UI 面板（新增）**：
  - `ui/tools/ClockToolsDrawerDialog.kt`：漢堡選單 4 分頁主容器（`鬧鐘｜計時器｜碼錶｜設定`）
  - `ui/tools/AlarmTabScreen.kt`：鬧鐘列表與編輯彈窗（含 M3 `TimePicker`）
  - `ui/tools/TimerTabScreen.kt`：多組倒數計時器介面
  - `ui/tools/StopwatchTabScreen.kt`：碼錶與單圈計時介面
- **現有檔案修改**：
  - `MainActivity.kt`：右上角改漢堡選單 `☰`、處理 `EXTRA_OPEN_TOOL_TAB` Deep Link、將現有設定內容嵌入第 4 分頁
  - `data/WidgetPreferencesRepository.kt`：新增狀態膠囊／Icon 外觀自訂欄位
  - `widget/ClockFaceBitmapRenderer.kt`：新增膠囊／圓形 Icon 離屏繪製函式
  - `widget/DeskClockGlanceWidget.kt`：右下角疊加自適應狀態膠囊（含原生 `Chronometer`）與多項收合獨立點擊 Icon
  - `ui/WidgetAppearanceInspector.kt`：於「外觀調整」模式新增「工具狀態」可調項目與預覽標記
  - `AndroidManifest.xml`：宣告權限、Receiver、Service 與 `AlarmRingingActivity`

---

## 七、分階段開發計畫與驗收標準

### Phase 1：漢堡選單 4 分頁外殼 ＋ 碼錶 ＋ 桌面自適應狀態列架構
- [x] 主 APP 右上角設定鈕改為漢堡選單 `☰`，實作 4 分頁容器（`鬧鐘｜計時器｜碼錶｜設定`），既有設定無損遷移至第 4 分頁。
- [x] 完成 `ClockToolsRepository` 與通知權限檢查引導。
- [x] 完成 **碼錶**（開始／停止／重設／單圈計時、背景原生 `Chronometer` 通知與「開始／暫停／重設」快捷按鈕）。
- [x] 完成 **桌面 Widget 右下角自適應狀態區**（單項碼錶膠囊即時跳秒、點擊直達碼錶分頁，預留多項收合 Icon 架構與外觀編輯器自訂選項）。

### Phase 2：計時器（Timer）與多項收合聯動
- [x] 完成多組倒數計時器（建立、標籤、圓環倒數、暫停／繼續、`+1 分鐘`、重設、刪除）。
- [x] 實作通知列倒數 `Chronometer` 快捷控制與到點響鈴＋震動前景服務。
- [x] 接通桌面 Widget 計時器狀態：單獨運行時顯示倒數膠囊，與碼錶同時運行時自動收合為「計時器＋碼錶」雙圓形 Icon 且各自可點擊跳轉。

### Phase 3：鬧鐘（Alarm）完整體驗與全螢幕響鈴
- [x] 完成鬧鐘列表與編輯面板（M3 `TimePicker`、星期重複、暫停／跳過、名稱、系統鈴聲選擇、震動開關）。
- [x] 實作 `AlarmManager.setAlarmClock` 排程、重開機恢復、**前 30 分鐘預告通知（含提前關閉）**與鎖屏全螢幕響鈴介面（貪睡／關閉）。
- [x] 接通桌面 Widget 鬧鐘狀態：單項時依設定顯示「響鈴時間」或「剩餘時間」膠囊，多項時自動收合為圓形 Icon 列。
- [x] 更新 `WIDGET_STYLE_GUIDE.md` 與全尺寸（`2×1`、`2×2`、`4×1`、`4×2`、摺疊機展開）回歸測試清單準備完成（待實機／CI 整合驗證）。

---

## 八、已完成進度總覽、目前前提與桌面 Widget 互動演進方案（Phase 4 規劃）

### 1. 先前已完成項目總覽
- **Phase 1～3 三大工具與桌面狀態連動已全數落地**：
  - 主 APP 漢堡選單 `☰` 4 分頁容器（`鬧鐘｜計時器｜碼錶｜設定`）與 `EXTRA_OPEN_TOOL_TAB` Deep Link（冷啟動／熱啟動皆支援）。
  - **鬧鐘**：Material 3 `TimePicker`（圓盤 ↔ 鍵盤切換）、星期重複、跳過／多日暫停、系統鈴聲（含靜音）、震動、`AlarmManager.setAlarmClock` 排程、開機／時區恢復、**前 30 分鐘靜音預告通知（附提前關閉）**與鎖屏全螢幕響鈴介面（`AlarmRingingActivity`）。
  - **計時器**：多組獨立倒數計時器、數字鍵盤與常用分鐘快捷、圓形進度環、`+1:00`、通知列原生倒數 `Chronometer` 與 `ToolAlertService` 前景響鈴＋漸強音量＋震動服務。
  - **碼錶**：毫秒顯示、開始／停止／重設／單圈紀錄、直橫向自適應版面與通知列原生正數 `Chronometer` 快捷控制。
  - **桌面 Widget 右下角自適應狀態區**：`2×1` 自動隱藏；單項運作展開為即時跳動膠囊（鬧鐘支援「響鈴時間／剩餘時間」切換）；2～3 項自動收合為並排獨立點擊圓形 Icon；外觀編輯器新增「工具狀態」6 項自訂欄位與即時預覽切換。
- **主 APP 設定頁「7 大分類收合卡片」重構完成**：
  - 以共用 `SettingsCollapsibleCard` 將設定頁所有項目整理為獨立收合區塊，預設全收合並於收合列顯示即時摘要：
    1. **權限管理**（通知／精準鬧鐘／鎖屏全螢幕，附綠點／紅點授權狀態提示）
    2. **鬧鐘與計時器音效**（預設震動、鬧鐘／計時器預設鈴聲、貪睡時長、漸強音量秒數）
    3. **螢幕區塊版面**（單區塊／雙區塊左大右小／雙區塊右大左小）
    4. **時鐘與側邊顯示**（12/24 小時制、電量、角落日期、轉軸角度、天氣與 °C/°F、行事曆行程）
    5. **螢幕保護與電源**（防烙印、180° 反轉、挖孔延伸、手動亮度＋滑桿、螢幕關閉逾時滑桿）
    6. **語言設定**（跟隨系統／繁中／簡中／日文／English）
    7. **指南、版本與作者**（快速上手與手勢說明、版本與線上更新、作者資訊）

### 2. 目前系統前提與待解互動痛點
1. **Android 原生重新設定入口已就緒**：所有 4 種尺寸之 `desk_clock_widget_info*.xml` 皆已宣告 `android:widgetFeatures="reconfigurable"`，使用者在任何狀態下皆可透過**長按桌面 Widget → 點選系統編輯／設定圖示**開啟 `WidgetConfigActivity` 調整外觀。
2. **現行點擊行為現況**：
   - `isLocked = false`（未鎖定）：點擊 Widget 時鐘區 → 開啟 `WidgetConfigActivity`（樣式與外觀編輯器）。
   - `isLocked = true`（已鎖定）：點擊 Widget 時鐘區 → 無動作；僅右下角有活躍工具時，點擊膠囊／圓形 Icon 可直達對應工具分頁。
3. **待解痛點**：當 **0 項工具運作中** 時，桌面 Widget 右下角維持純淨隱藏，使用者無法從桌面 Widget 直接開啟鬧鐘／計時器／碼錶；同時必須確保「調整外觀」與「操作工具」兩條路徑皆直覺不衝突。
4. **平台技術邊界**：Android `AppWidget` / Jetpack Glance 不支援桌面滑動手勢，但支援同一 Widget 內多個獨立點擊區域（`actionStartActivity` 與不開 APP 直接背景執行的 `actionRunCallback`）。

### 3. 桌面 Widget「同時兼顧外觀設定與工具使用」候選方案

| 方案 | 核心互動設計 | 優點 | 權衡點 |
| :--- | :--- | :--- | :--- |
| **方案 A：鎖定態點擊行為設定化（推薦）** | 新增 `lockedTapAction` 設定。**未鎖定**時點時鐘調整外觀；**鎖定後**點時鐘可自選：<br>1. **開啟工具中心**（推薦預設：0 項工具時也能一鍵進鬧鐘／計時／碼錶）<br>2. **開啟全螢幕桌面時鐘**<br>3. **完全停用（防誤觸）**<br>改外觀則隨時透過**長按 Widget → 系統編輯鈕**進入。 | 畫面維持 100% 極簡無額外按鈕；調好外觀鎖定後自然切換為「日常使用模式」。 | 需讓使用者知道「長按 Widget 可隨時重新編輯外觀」（可於鎖定提示文字說明）。 |
| **方案 B：可選常駐微縮工具入口 ＋ 桌面零跳轉操作** | 1. 新增開關 `alwaysShowToolLauncher`：開啟後即使 0 項工具運作，右下角常駐低調半透明微縮鈕（`☰` 或 `+`），點擊直達工具中心。<br>2. 單項計時器／碼錶運作時，膠囊旁附 1 顆迷你「暫停／開始」按鈕（透過 Glance `ActionCallback` 在桌面直接暫停／繼續，免開 APP）。 | 未鎖定時仍可點時鐘改外觀、點右下角用工具；桌面即可直接控制計時器與碼錶。 | 開啟常駐入口時右下角會多一顆常駐小圖示；`2×1` 等窄尺寸需維持隱藏。 |
| **方案 C：編輯器與工具中心雙向一鍵互轉** | 於 `WidgetConfigActivity` 頂部控制列新增「開啟鬧鐘／計時工具」快捷鈕；反之在主 APP 工具中心亦可引導管理桌面小工具。 | 不論點擊 Widget 進入哪個畫面，皆可一步切到另一功能，降低走錯入口的挫敗感。 | 需多一次點擊才能到達目標，適合做為輔助而非唯一入口。 |

#### 採用組合（Phase 4 已實作）
已採用並完成實作 **「方案 A（鎖定後預設支援點時鐘開啟工具中心，並提示長按可改外觀）＋ 方案 B（可選常駐微縮入口 & 桌面膠囊直接暫停／繼續）＋ 方案 C（編輯器頂部一鍵跳工具）」**：
- [x] 已補齊 `WidgetInstanceConfig` 欄位（`lockedTapAction`、`alwaysShowToolLauncher`、`enableWidgetQuickToggle`）、`WidgetPreferencesRepository` 持久化、Glance `ToggleWidgetToolAction`（`ActionCallback`）與編輯器／設定頁／外觀預覽整合。

## 優化小工具編輯器（已完成）

- [x] **移除重複陰影開關**：移除「日期與電量」中的重複「文字對比陰影」，統一保留於「底板」全域控制。
- [x] **工具狀態 5 分頁情境分組與預覽連動**（`通用`／`鬧鐘`／`計時`／`碼錶`／`空閒`）：
  - **個別自訂配色**：四種按鈕（鬧鐘／計時／碼錶／空閒）新增獨立自訂色欄位（`alarmBadgeColorArgb`、`timerBadgeColorArgb`、`stopwatchBadgeColorArgb`、`launcherBadgeColorArgb`），於各自分頁挑選即自動套用並即時預覽。
  - **設定情境分組與計時器顯示模式**：`通用` 集中配色模式／透明度／縮放；`鬧鐘` 與 `計時` 各自獨立設定膠囊顯示方式（新增 `TimerBadgeDisplayMode`：`剩餘倒數 04:30`／`結束時間 14:35`）；`計時`／`碼錶` 提供桌面暫停繼續開關；`空閒` 管理常駐微縮入口 (`☰`)。