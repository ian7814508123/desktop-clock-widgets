# 桌面小工具（Widgets）樣式與響應式佈局開發規範

本規範依據 Android AppWidget / Jetpack Glance 設計原則與本專案產品定位制定，確保日後新增任何錶盤、側邊小工具或調整桌面尺寸（包含一般手機與摺疊機展開／收合切換）時，介面維持一致且不跑版、不截斷、不變形。

---

## 一、尺寸分級與能力矩陣（Size Capability Matrix）

本專案採用 `SizeMode.Responsive` 定義 5 組響應式斷點，涵蓋直立手機與摺疊機內外螢幕：

| 層級 | 對應格數 | 參考斷點 (`DpSize`) | 允許版面 | 可顯示資訊 |
| :--- | :--- | :--- | :--- | :--- |
| **Small Bar** | `2×1` | `110dp × 56dp` | **二選一**（純時鐘 **或** 純小工具） | 僅核心主資訊（時鐘時間 / 當前溫度與城市 / 今日日期），**隱藏電池與角落日期** |
| **Small Square** | `2×2` | `130dp × 130dp` | **二選一**（純時鐘 **或** 純小工具） | 完整時鐘（可選電池與角落日期）或 完整單一工具卡片（天氣／月曆與最多 2 筆行程） |
| **Medium Bar** | `4×1` | `240dp × 68dp` | 單區塊 **或** 精簡雙區塊（70% / 30%） | 時鐘（可選左上電池，隱藏角落日期）+ 精簡側邊欄（僅溫度或今日日期，隱藏多小時預報與行程列表） |
| **Large Desk** | `4×2` | `240dp × 148dp` | 單區塊 **或** 完整雙區塊（左7右3 / 右7左3） | 完整 8 款錶盤 + 電池 + 角落日期 + 側邊完整天氣（含未來預報）或 日曆近期行程 |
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
3. **電池預設值**：桌面 Widget 預設 `showBattery = false`（因手機狀態列已顯示電量），由使用者自行決定是否於左上角開啟。

---

## 四、新增錶盤與小工具檢核清單（維護指南）

日後透過 `ClockFaceRegistry`（或未來 GitHub Tags 動態資源包）新增錶盤時，請依序確認：
1. 在 `ClockFaceRegistry.kt` 註冊 `ClockFaceSpec` 與對應資源解析邏輯（不需改動編輯器或手勢程式碼）。
2. 在 `ClockFaceBitmapRenderer.kt` 確認該分類能正確等比繪製無秒數版本。
3. 實測 **4 種極端比例**（`2×1`、`2×2`、`4×1`、`4×2`）皆無裁切、無重疊、無文字折行跑版。
4. 確認摺疊機「收合外螢幕 ↔ 展開內螢幕」切換時，Widget 能自動依 `LocalSize` 重繪且不丟失設定。
