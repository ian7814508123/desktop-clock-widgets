# Wear OS 錶面（`wear-watchface`）樣式優化與待辦追蹤（Watch Stage）

本文件記錄 `wear-watchface`（Watch Face Format, WFF）目前的實作狀態、原廠參考樣式分析，以及後續**複雜功能數據視覺化、獨立配色、背景照片自訂與跨版本向下相容**的完整規劃與待辦清單。

---

## 一、目前進度（Checkpoint）

- [x] **WFF 純資源包架構**：建立 `wear-watchface` 模組（`android:hasCode="false"`），目前採 WFF v1（`minSdk = 33`），相容 Wear OS 4 / 5 / 6。
- [x] **三款 MVP 錶盤主體**：於 `wear-watchface/src/main/res/raw/watchface.xml` 實作 `clock_style` 切換（TK 數位、ABW 經典類比、PP 經典翻頁）與 AOD 低亮度／防烙印處理。
- [x] **6 組複雜功能插槽**：
  - 上方寬膠囊（`slotId="1"`，預設日期）
  - 下方寬膠囊（`slotId="2"`，預設電量）
  - 四角落錶圈弧形插槽（`slotId="3"` 右上、`4` 右下、`5` 左下、`6` 左上），使用 `BoundingArc` 並支援 `RANGED_VALUE`、`SHORT_TEXT`、`LONG_TEXT`、`MONOCHROMATIC_IMAGE`、`SMALL_IMAGE`、`EMPTY`。
- [x] **基礎主題色與多語系**：支援 6 組 `theme_color` 與 `en` / `zh-TW` / `zh-CN` / `ja` 四語系。

---

## 二、視覺現況對比與目標參考

### 目前實作現況（`v2.2.x`）

![目前 deskclock-watch 實作現況](watch-stage/current_watchface_v2.png)

> **已知待改善點**：
> 1. 四角弧形進度條偏細、單色，缺少底槽立體感與漸層／刻度／游標等數據視覺化層次。
> 2. 左上角 5 字元數值（例如 `3,457`）在 `<TextCircular>` 角度區間偏窄時會略微被裁切。
> 3. 時鐘與複雜功能共用單一 `theme_color`，無法獨立配色；尚未支援自訂背景照片與複雜功能粗細／尺寸調整。

### 原廠風格參考（Wear OS 6 / One UI 8 Watch）

| 4 種常用數據視覺化樣式總覽 | 弧形複雜功能選取與細節參考 |
| :---: | :---: |
| ![原廠 4 種數據視覺化樣式參考](watch-stage/ref_oem_complications.png) | ![原廠弧形複雜功能細節參考](watch-stage/ref_oem_highlight.png) |

---

## 三、核心設計原則

1. **依「數據類型」自動對應視覺化樣式（不綁死插槽位置）**
   - 使用者可能在任意角落放步數、電量、UV、心率或每日活動，因此四個弧形插槽不固定綁定單一外觀，而是根據系統送入的 Complication 資料類型自動選用最適合的視覺化樣式。
   - 同時提供**使用者自訂樣式覆寫**選項作為備案（兼容舊版系統或非標準 Provider）。
2. **Wear OS 6 原生體驗＋跨品牌向下相容**
   - 目標主力裝置為 **Wear OS 6（One UI 8 Watch）**，並同步兼顧 **Wear OS 4 / 5** 與 Pixel Watch、TicWatch、OnePlus Watch 等其他 Wear OS 品牌手錶。

---

## 四、4 種複雜功能數據視覺化樣式規格

| # | 樣式名稱 | 參考圖範例 | 自動對應之 Complication 資料類型 | WFF 繪製實作方式 |
| :-: | :--- | :--- | :--- | :--- |
| **1** | **漸層進度** | 步數 `3,457` | `GOAL_PROGRESS`（WFF v2+/v4）或一般進度型 `RANGED_VALUE` | 半透明弧形底槽 + 加粗 `<Arc>` 搭配 `<LinearGradient>`／`<SweepGradient>`，依數值比例動態延伸 `endAngle`，內圈寬角度 `<TextCircular>` 顯示數值（修正裁切問題） |
| **2** | **百分比（分段刻度）** | 電量 `100%` | `RANGED_VALUE`（百分比／一般區間） | 使用 `<Stroke dashIntervals="...">` 繪製暗色刻度底槽 + 上層依比例亮起的高亮分段刻度弧 + 內側百分比文字 |
| **3** | **程度（圓點游標）** | UV `低`、心率／溫度區間 | `RANGED_VALUE` 且 `[COMPLICATION.RANGED_VALUE_TYPE] == "RATING"`（WFF v3+/v4） | 半透明弧形軌道 + 包覆於 `<Group>` 內以中心點旋轉 `<Transform target="angle">` 的亮色圓點 `<Ellipse>` 游標 + 內側程度文字 |
| **4** | **三項數據（長文字）** | 每日活動 `3,457 \| 34 \| 235` | `LONG_TEXT` / `SHORT_TEXT` | 端點圖示 + 大跨度 `<TextCircular>`（底部採用 `COUNTER_CLOCKWISE` 正向閱讀），完整顯示多組數據不截斷 |

> 其餘純圖示類型（`MONOCHROMATIC_IMAGE`、`SMALL_IMAGE`）維持圓形半透明底板＋置中圖示捷徑樣式。

---

## 五、風格與自訂選項規劃（`<UserConfigurations>`）

| 順序 | 設定項目 | 設定 ID | 目標能力 | WFF 版本需求 |
| :-: | :--- | :--- | :--- | :--- |
| **1** | **背景（上傳媒體並編輯）** | `background_photo` / `background_style` | **WFF v4**：使用 `<PhotosConfiguration configType="MULTIPLE">`，支援於手機配對 App 直接上傳單張／多張相簿照片並裁切編輯（AOD 自動隱藏照片防烙印）<br>**WFF v1**：提供純黑與多款內建深色／漸層背景選單 | 原生上傳需 WFF v4；內建背景支援 WFF v1+ |
| **2** | **時鐘類型** | `clock_style` | 對應既有錶盤風格（TK 數位 / ABW 類比指針 / PP 經典翻頁），後續可持續擴充 | WFF v1+（已實作） |
| **3** | **時鐘色彩** | `clock_color` | 獨立 `<ColorConfiguration>`，專責控制時鐘數字／翻頁／指針重點色 | WFF v1+ |
| **4** | **複雜功能色彩** | `complication_color` | 獨立 `<ColorConfiguration>`，專責控制弧形進度條、刻度、圓點游標與圖示著色（由原 `theme_color` 拆分） | WFF v1+ |
| **5** | **複雜功能大小** | `complication_size` | `<ListConfiguration>`（精巧 / 標準 / 放大），同步調整弧形 `<Stroke>` 粗度、圖示尺寸與文字字號 | WFF v1+ |
| **6** | **進度條樣式（覆寫）** | `complication_style` | `<ListConfiguration>`（自動依數據類型［預設］ / 漸層進度 / 分段百分比 / 程度圓點），作為跨版本與非標準 Provider 的自訂備案 | WFF v1+ |

---

## 六、向下相容架構規劃（雙 Flavor 共用資源）

由於 `AndroidManifest.xml` 的 `com.google.wear.watchface.format.version` 為單一整數，建議在 `wear-watchface/build.gradle.kts` 建立兩個 Product Flavors，共用所有 `drawable-nodpi/` 圖片與四語系 `strings.xml`：

- **`wff4`（Wear OS 6+ 主力版）**：
  - `minSdk = 36`、`com.google.wear.watchface.format.version = 4`
  - 啟用 `<PhotosConfiguration>` 相簿背景上傳編輯、`GOAL_PROGRESS`、`RANGED_VALUE_TYPE == "RATING"` 自動辨識。
- **`wff1`（Wear OS 4 / 5 / 6 全品牌相容版）**：
  - `minSdk = 33`、`com.google.wear.watchface.format.version = 1`
  - 完整保留獨立時鐘色彩、獨立複雜功能色彩、複雜功能大小、進度條樣式切換與內建背景。
- **CI/CD 產物命名建議**：
  - 手機端：`deskclockwidgets.apk`
  - 手錶端（Wear OS 6+）：`deskclockwidgets-watch-wff4.apk`
  - 手錶端（Wear OS 4/5 相容）：`deskclockwidgets-watch-wff1.apk`

---

## 七、分階段待辦清單（TODO）

### Stage 1：基礎設定拆分與弧形排版修正
- [x] 將 `watchface.xml` 的 `theme_color` 拆分為獨立的 `clock_color`（時鐘色彩）與 `complication_color`（複雜功能色彩）。
- [x] 修正四角落弧形插槽（特別是左上角 `slotId="6"`）`<TextCircular>` 角度跨度與內圈半徑，解決 5 位數（如 `3,457`）與長文字（`3,457 | 34 | 235`）裁切問題，並修正進度條運算式為標準 `[COMPLICATION.RANGED_VALUE_VALUE]`。
- [x] 新增 `complication_size`（精巧 / 標準 / 放大），動態切換弧形底槽粗度、圖示大小與字體大小。
- [x] 補齊 `en`、`zh-TW`、`zh-CN`、`ja` 四語系新增設定項目字串。

### Stage 2：4 種數據視覺化樣式實作
- [x] 實作「漸層進度」弧形模板（底槽 + `<LinearGradient>` 加粗弧線 + 內圈文字）。
- [x] 實作「百分比（分段刻度）」弧形模板（`<Stroke dashIntervals>` 底層暗刻度 + 上層高亮刻度）。
- [x] 實作「程度（圓點游標）」弧形模板（半透明弧形軌道 + 依比例旋轉的圓點 `<Ellipse>`）。
- [x] 優化「三項數據／長文字」弧形模板（端點圖示 + 寬角度正向文字）。
- [x] 新增 `complication_style`（自動 / 漸層 / 分段百分比 / 程度圓點），讓四個角落插槽皆支援自動匹配與手動覆寫。

### Stage 3：雙 Flavor 向下相容與背景照片（WFF v4 + WFF v1）
- [x] 於 `wear-watchface/build.gradle.kts` 建立 `wff4`（`minSdk = 36`, WFF v4）與 `wff1`（`minSdk = 33`, WFF v1）兩個 Product Flavors。
- [x] 在 `wff4` 版 `watchface.xml` 加入 `<PhotosConfiguration configType="MULTIPLE">` 支援相簿照片上傳、裁切編輯與 AOD 隱藏；並啟用 `GOAL_PROGRESS` 與 `RANGED_VALUE_TYPE == "RATING"` 自動視覺化切換。
- [x] 在 `wff1` 版 `watchface.xml` 加入 `background_style` 內建多款深色／漸層底圖。
- [x] 更新 `.github/workflows/android-ci-release.yml`，於 Release Tag 自動編譯並上傳 `deskclockwidgets-watch-wff4.apk` 與 `deskclockwidgets-watch-wff1.apk`。

### Stage 4：實機驗收清單
- [ ] **Samsung Galaxy Watch（Wear OS 6 / One UI 8）**：驗證 `wff4` 在 Galaxy Wearable 中可正常上傳並編輯背景照片、獨立切換時鐘色彩與複雜功能色彩、切換複雜功能大小。
- [ ] **數據類型自動匹配驗證**：將步數（`GOAL_PROGRESS`）、電量（`RANGED_VALUE` 百分比）、UV／心率（`RATING`）、每日活動（`LONG_TEXT` 三項數據）任意互換到不同角落插槽，確認視覺化樣式皆隨資料類型正確切換且不裁切。
- [ ] **AOD 防烙印驗證**：確認息屏模式自動隱藏背景照片、降低文字／弧線透明度且符合 WFF 低像素比例規範。
- [ ] **跨品牌／舊版相容驗證**：確認 `wff1` 版本可於 Wear OS 4 / 5 模擬器與其他品牌手錶正常安裝並切換所有設定項目。
