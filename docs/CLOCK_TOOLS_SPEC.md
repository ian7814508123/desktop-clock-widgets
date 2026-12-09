# 功能新增規格書：鬧鐘、計時器、碼錶與桌面 Widget 多情境狀態連動

> **文件版本**：v1.0  
> **適用專案**：`DeskClockWidgets`（`com.ian.deskclockwidgets`）  
> **範圍**：主 APP 工具中心（漢堡選單 4 分頁）、Android 通知列快捷狀態、桌面 Glance Widget 右下角自適應狀態膠囊／Icon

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
