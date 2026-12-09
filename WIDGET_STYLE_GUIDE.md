# 桌面小工具（Widgets）樣式與響應式佈局開發規範

本規範依據 Android AppWidget / Jetpack Glance 設計原則與本專案產品定位制定，確保日後新增任何錶盤、側邊小工具或調整桌面尺寸（包含一般手機與摺疊機展開／收合切換）時，介面維持一致且不跑版、不截斷、不變形。

---

## 一、尺寸分級與能力矩陣（Size Capability Matrix）

本專案採用 `SizeMode.Responsive` 定義 5 組響應式斷點，涵蓋直立手機與摺疊機內外螢幕：

| 層級 | 對應格數 | 參考斷點 (`DpSize`) | 允許版面 | 可顯示資訊 |
| :--- | :--- | :--- | :--- | :--- |
| **Small Bar** | `2×1` | `110dp × 56dp` | **二選一**（純時鐘 **或** 純小工具） | 僅核心主資訊（時鐘時間 / 當前溫度與城市 / 今日日期），**隱藏電池、角落日期與右下角工具狀態** |
| **Small Square** | `2×2` | `130dp × 130dp` | **二選一**（純時鐘 **或** 純小工具） | 完整時鐘（可選電池、角落日期與右下角工具狀態膠囊／Icon）或 完整單一工具卡片（天氣／月曆與最多 2 筆行程） |
| **Medium Bar** | `4×1` | `240dp × 68dp` | 單區塊 **或** 精簡雙區塊（70% / 30%） | 時鐘（可選左上電池與右下角工具狀態，隱藏角落日期）+ 精簡側邊欄（僅溫度或今日日期，隱藏多小時預報與行程列表） |
| **Large Desk** | `4×2` | `240dp × 148dp` | 單區塊 **或** 完整雙區塊（左7右3 / 右7左3） | 完整 8 款錶盤 + 電池 + 角落日期 + 右下角自適應工具狀態（單項膠囊／多項收合 Icon）+ 側邊完整天氣或日曆近期行程 |
| **Fold Expanded** | `4×3+` / 摺疊機展開 | `340dp × 200dp` | 單區塊 **或** 完整雙區塊（比例自動延伸） | 同 Large Desk，畫布依實際 dp × density 動態提高解析度，文字與邊距維持等比不失真 |

> **核心防呆原則**：凡寬度小於 `240dp`（即 `2×1`、`2×2`）一律不硬塞雙區塊，自動切換為使用者於編輯器中選擇的「純時鐘 / 純小工具」二選一模式。

---

## 二、防跑版佈局與縮放規範

### 1. 禁止寫死寬度，採用比例與下限保護
- 雙區塊分配一律以主區 `defaultWeight()` + 側邊區動態比例（約 `30%~32%`，並加上 `coerceAtLeast(72.dp / 88.dp)` 下限），確保在極端窄螢幕（如摺疊機外螢幕）或展開寬螢幕都不會擠壓側邊文字。
- 所有 `Text` 元件必須明確設定 `maxLines = 1`（或固定上限），避免長地名、長行程標題換行撐爆卡片高度。

### 2. 等比縮放與安全內距（Aspect-Ratio Safe Rendering）
- 所有透過 `ClockFaceBitmapRenderer` 繪製的自訂錶盤 Bitmap：
  - 畫布四邊保留 **Safe Padding（水平 ≥ 7%～8%、垂直 ≥ 12%）**，防止字體外框或類比刻度貼邊被裁切。
  - 在 Glance `Image` 中**一律使用 `ContentScale.Fit`**，嚴禁使用 `ContentScale.FillBounds` 造成數字或圓形錶盤被拉扁。
  - Bitmap 輸出尺寸上限鎖定在 `1200×900 px` 以內，避免超過 Android `RemoteViews` Binder 交易記憶體上限導致小工具閃退或無法更新。

### 3. 同心圓角規範（Android 12+ Concentric Corners）
- 外框容器統一設定 `cornerRadius(20.dp)` 與 `padding(8.dp)`。
- 內層分區卡片（時鐘區、側邊工具區）圓角統一為 `cornerRadius(14.dp)`（約等於 `外框圓角 - 內距`），在各種 Launcher 與摺疊機展開狀態下視覺皆對齊協調。

### 4. 秒數與耗電規範
- **全螢幕 APP 模式**：允許顯示秒數與每秒重繪（由使用者單指雙擊切換）。
- **桌面 Widgets**：一律**捨棄秒數**（僅顯示至分鐘），降低電量消耗並避免被 Android 系統限流。

---

## 三、APP 與 Widget 獨立性與鎖定互動規範

1. **實例隔離（`appWidgetId`）**：每個桌面小工具透過 `WidgetPreferencesRepository` 以 `w_<appWidgetId>_*` 獨立儲存設定；刪除小工具時由 `DeskClockGlanceWidgetReceiver.onDeleted` 回收設定。
2. **鎖定行為**：
   - `isLocked = false`：桌面點擊 Widget 直接開啟 `WidgetConfigActivity`（帶入該 `appWidgetId`）進行手勢即時預覽編輯。
   - `isLocked = true`：桌面點擊停用（防誤觸）；使用者仍可透過系統長按 Widget 呼出 `reconfigurable` 設定入口解鎖編輯。
   - **右下角工具狀態區例外**：無論是否鎖定，點擊右下角展開膠囊或收合後的單顆圓形 Icon，皆透過獨立 `deskclock://tool/<tab>` Intent 直達主 APP 對應分頁（鬧鐘／計時器／碼錶）。
3. **電池預設值**：桌面 Widget 預設 `showBattery = false`（因手機狀態列已顯示電量），由使用者自行決定是否於左上角開啟。

---

## 四、主題與可自訂外觀開發規範

為確保未來新增錶盤主題、翻頁樣式或側邊小工具時，能直接相容 Widget 外觀自訂系統且不出現「預覽正常、桌面失效」或「淺色桌布看不清」的問題，開發時請遵守以下規範：

### 1. 向量素材（VectorDrawable）著色規範
- **單色數字／符號（類比與一般數位）**：XML 內的 `<path>` 一律使用單一純色（建議 `#FFFFFF` 或 `#000000`），避免混入多餘底色或漸層，以便 `ClockFaceBitmapRenderer` 透過 `PorterDuffColorFilter(SRC_IN)` 精準換色。
- **雙色素材（如 `RAFM` 描邊字、翻頁卡片 `PP` / `FFT`）**：
  - 若底色與數字位於同一向量檔，兩者**亮度差須大於 100（0–255 區間）**，確保雙色 `ColorMatrix` 濾鏡能穩定將「底色」與「字體色」分離替換且保留反鋸齒邊緣。
  - 若新主題超過雙色（例如多層漸層或三色以上），請將「卡片底板」與「數字前景」拆分為獨立繪製層（Canvas 畫底＋單色向量畫字），避免整張染色失真。
- **所有動態取用的 `Drawable` 必須先呼叫 `.mutate()`**，避免修改 `colorFilter` 後汙染同資源的其他實例。

### 2. 主 APP 與桌面 Widget 視覺同步原則
- 新增或修改任何時鐘款式時，**主 APP（`MainActivity.kt`）與桌面離屏渲染器（`ClockFaceBitmapRenderer.kt`）必須同步更新**（包含刻度形狀、四方位數字 tint、指針配色與尾段比例），禁止只改預覽而漏改離屏渲染器。
- Widget 編輯器的「外觀調整」模式一律直接呼叫 `ClockFaceBitmapRenderer` 與 `SideToolBitmapRenderer` 進行 WYSIWYG 渲染；日後新增可調項目時，只要在離屏渲染器實作即可同時反映於預覽與實際桌面。

### 3. 主 APP 與 Widget 編輯器互動隔離
- **主 APP 全螢幕模式**：維持純手勢操作，不介入 Widget 外觀編輯器邏輯。
- **Widget 編輯器（`WidgetConfigActivity`）**：採用顯式模式切換（`樣式切換` ｜ `外觀調整`），將「滑動／雙指換款式」與「點選元件調整外觀」完全隔離，避免手勢衝突。
- **預設值哨兵規範**：所有新增的自訂顏色欄位皆以 `WIDGET_COLOR_DEFAULT (0)` 表示「使用款式預設配色」，縮放倍率預設為 `100`（%），確保舊實例自動向後相容，並於面板提供「重設此項」。

### 4. 各類元素可自訂欄位對應表（`WidgetInstanceConfig`）

| 元件分類 | 對應欄位 | 用途說明 |
| :--- | :--- | :--- |
| **全域底板** | `backgroundOpacity`、`useDynamicTheme`、`customBgColorArgb`、`textShadowEnabled` | 底板背景色、透明度、M3 動態色與全域文字／圖形對比陰影 |
| **指針式（Analog）** | `clockPrimaryColorArgb`、`clockSecondaryColorArgb`、`clockScalePercent` | 主色（數字與主指針）、輔色（刻度與輔助指針）、錶盤縮放（`70%~120%`） |
| **數位式（Digital）** | `clockPrimaryColorArgb`、`clockSecondaryColorArgb`、`clockScalePercent` | 主色（數字字體）、輔色（12 小時制 AM/PM）、字體縮放（`70%~120%`） |
| **翻頁式（Flip）** | `clockPrimaryColorArgb`、`clockSecondaryColorArgb`、`clockScalePercent` | 主色（翻頁數字／冒號／AM-PM）、輔色（翻頁卡片底色）、卡片縮放（`70%~120%`） |
| **角落日期與電量** | `dateTextColorArgb`、`dateScalePercent` | 日期與電量文字／外框顏色、縮放倍率（`80%~140%`），以離屏 Bitmap 支援陰影 |
| **工具狀態（鬧／計／碼）** | `showToolStatusBadge`、`toolBadgeColorMode`、`toolBadgeCustomColorArgb`、`toolBadgeBgOpacity`、`toolBadgeScalePercent`、`alarmBadgeDisplayMode` | 右下角自適應膠囊／多項收合 Icon：顯示開關、語意／跟隨日期／自訂調色盤、底板透明度（`0%~100%`）、縮放（`80%~130%`）與鬧鐘響鈴／剩餘時間切換 |
| **側邊小工具** | `sideTextColorArgb`、`sideAccentColorArgb`、`sideScalePercent`、`weatherMonochromeIcon` | 主要文字色、日曆強調色、字體縮放（`80%~120%`）、天氣單色圖示模式 |

### 5. 淺色桌布與低透明度對比度規範
- 當使用者設定 `backgroundOpacity = 0%` 並置於淺色桌布時，純白文字與白色雲朵圖示極易難以辨識。
- 凡於 Canvas 繪製的文字、數字、指針與小工具圖示，皆須支援 `textShadowEnabled` 繪製柔和暗色陰影；天氣等彩色圖示元件亦須支援單色跟隨字體色（`weatherMonochromeIcon`），讓使用者在淺色桌布上可一鍵切換深色高對比風格。

---

## 五、新增錶盤與小工具檢核清單（維護指南）

日後透過 `ClockFaceRegistry`（或未來 GitHub Tags 動態資源包）新增錶盤與主題時，請依序確認：
1. 在 `ClockFaceRegistry.kt` 註冊 `ClockFaceSpec` 與對應資源解析邏輯（不需改動編輯器或手勢程式碼）。
2. 在 `MainActivity.kt` 與 `ClockFaceBitmapRenderer.kt` **同步實作**該款式，並確認桌面離屏渲染結果（無秒數版本）與預覽完全一致。
3. 驗證該款式在 `WIDGET_COLOR_DEFAULT`（預設配色）與自訂主色／輔色、縮放 `70%~120%` 下的顯示皆無跑版或染色異常。
4. 測試 **淺色桌布＋背景透明度 `0%`** 情境，確認開啟 `textShadowEnabled` 或切換深色字體後具備足夠對比度。
5. 實測 **4 種極端比例**（`2×1`、`2×2`、`4×1`、`4×2`）皆無裁切、無重疊、無文字折行跑版。
6. 確認摺疊機「收合外螢幕 ↔ 展開內螢幕」切換時，Widget 能自動依 `LocalSize` 重繪且不丟失設定。
