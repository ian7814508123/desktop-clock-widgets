# 專案重塑進度與待辦事項（Stage Tracker）

本文件記錄專案從「摺疊機專用 APP」重塑為「手機桌面 Widgets 為主＋保留摺疊機支援」的已完成里程碑，以及尚未執行之後續工作與實作方法。

---

## 一、已完成項目（Checkpoint）

- [x] **清理舊元素與重構入口**：移除原 `InitialScreen`、舊作者資訊、社群按鈕、非摺疊機彩蛋與舊 GitHub 更新檢查；APP 開啟直接進入全螢幕時鐘（保留摺疊機半摺自動切換外螢幕能力）。
- [x] **統一 Greeting 引導清單**：整合桌面小工具教學、手勢操作指南、版面說明，以及條件式直立小摺疊／Android 12 以下提示（[GreetingChecklistDialog.kt](app/src/main/java/com/ian/deskclockwidgets/ui/GreetingChecklistDialog.kt)）。
- [x] **閒置自動關閉螢幕滑軌改版**：1 分鐘～3 小時藍色連續實線滑軌＋右側橘色虛線離群 `∞` 檔位（[TimeoutSliderSection.kt](app/src/main/java/com/ian/deskclockwidgets/ui/TimeoutSliderSection.kt)）。
- [x] **資料驅動錶盤註冊表**：建立 [ClockFaceRegistry.kt](app/src/main/java/com/ian/deskclockwidgets/clock/ClockFaceRegistry.kt) 統一管理 3 大類 8 款錶盤。
- [x] **獨立多實例 Widget 設定與手勢預覽編輯器**：
  - 依 `appWidgetId` 獨立儲存設定（[WidgetPreferencesRepository.kt](app/src/main/java/com/ian/deskclockwidgets/data/WidgetPreferencesRepository.kt)），與 APP 完全隔離。
  - 手勢即時預覽編輯器（[WidgetConfigActivity.kt](app/src/main/java/com/ian/deskclockwidgets/ui/WidgetConfigActivity.kt)），支援 `0~100%` 背景透明度、Material 3 動態主題色、模擬桌布預覽底圖、獨立任務返回桌面（不回跳 APP）。
- [x] **4 種預設尺寸入口與響應式桌面渲染**：
  - 提供 `4×2`、`4×1`、`2×2`、`2×1` 四種預設小工具入口（皆支援自由縮放與 `reconfigurable`）。
  - `2×2` / `2×1` 自動偵測並於預覽上方提供「純時鐘 / 純小工具（日曆/天氣）」二選一。
  - 離屏繪製 8 款錶盤（無秒數）、電池圖示＋充電閃電、側邊天氣與迷你月曆（[ClockFaceBitmapRenderer.kt](app/src/main/java/com/ian/deskclockwidgets/widget/ClockFaceBitmapRenderer.kt)、[SideToolBitmapRenderer.kt](app/src/main/java/com/ian/deskclockwidgets/widget/SideToolBitmapRenderer.kt)）。
- [x] **樣式與響應式佈局開發規範**：建立 [WIDGET_STYLE_GUIDE.md](WIDGET_STYLE_GUIDE.md)。

---

## 二、尚未實作項目（TODO）

### 1. 新增作者資訊與品牌設定
已完成 [AuthorConfig.kt](app/src/main/java/com/ian/deskclockwidgets/config/AuthorConfig.kt) 設定與完整 Package 重構（`com.ian.deskclockwidgets`）：

```kotlin
// app/src/main/java/com/ian/deskclockwidgets/config/AuthorConfig.kt
object AuthorConfig {
    const val AUTHOR_NAME: String = "Ian"
    const val AUTHOR_SUBTITLE: String = "DeskClockWidgets"
    const val GITHUB_REPO: String = "ian7814508123/desktop-clock-widgets"
    const val THEME_MANIFEST_URL: String = ""

    val LINKS: List<AuthorLink> = listOf(
        AuthorLink(label = "GitHub", url = "https://github.com/ian7814508123/desktop-clock-widgets"),
    )
}
```

- [x] 填入 `AuthorConfig.kt` 作者名稱、Repo 與連結。
- [x] 更新 `app/build.gradle.kts` 的 `applicationId` / `namespace` 與專案程式碼路徑為 `com.ian.deskclockwidgets`（`ic_launcher` 圖示將於 1-3 更新）。


---
### 1-2. 更改README.md說明
- [x] 更新 [README.md](README.md) 為新品牌 `DeskClockWidgets`、以桌面 Widgets 為主力的三語介紹文案，並新增致謝前作者段落。

### 1-3. 新的icon
- [x] 設計並套用全新 Bento 桌面小工具風格 Icon：原始向量 [docs/app_icon.svg](docs/app_icon.svg)、預覽圖 [docs/app_icon.png](docs/app_icon.png)、Android Adaptive Icon（含 Android 13+ Monochrome 主題圖示）與全解析度 `mipmap` / Play Store 512×512 PNG。

---

### 2. 簽章檔生成與 CI/CD 自動建置發佈流程（GitHub Actions）
專案內不含前作者的簽章檔，發佈 Release APK 前需自行生成並設定以下完整流程：

- **一般 Push / PR 至 `main`**：自動執行 `./gradlew assembleDebug testDebugUnitTest`，確保每次提交皆可編譯通過。
- **推送版本 Tag（如 `git tag v2.0.0 && git push origin v2.0.0`）**：自動編譯簽章 Release APK 並建立 GitHub Release 上傳產物。

#### 完整實作步驟：

**Step 1：本機生成 Release Keystore（切勿提交至 Git）**
```powershell
keytool -genkey -v -keystore release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias deskclock
```
> **安全提醒**：請將 `release.jks` 與密碼離線備份，並確認根目錄 `.gitignore` 包含：
> ```gitignore
> *.jks
> *.keystore
> ```
> 若打算以全新獨立 APP 發佈（不與原版衝突），建議同步修改 `app/build.gradle.kts` 的 `applicationId`（例如改為 `com.yourname.deskclockwidgets`）。

**Step 2：將簽章檔轉為 Base64 並設定 GitHub Secrets**
```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("release.jks")) | Set-Clipboard
```
至 GitHub Repository → **Settings → Secrets and variables → Actions** 新增 4 個 Secret：
- `KEYSTORE_BASE64`（貼上剛剛複製的 Base64 字串）
- `KEYSTORE_PASSWORD`（Keystore 密碼）
- `KEY_ALIAS`（例如 `deskclock`）
- `KEY_PASSWORD`（Key 密碼）

**Step 3：於 `app/build.gradle.kts` 加入 `signingConfigs`（本機與 CI 共用）**
```kotlin
android {
    // ...
    signingConfigs {
        create("release") {
            val keystoreFile = file("release.jks")
            if (keystoreFile.exists()) {
                storeFile = keystoreFile
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (file("release.jks").exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
}
```

**Step 4：建立 `.github/workflows/android-ci-release.yml`**
```yaml
name: Android CI & Release

on:
  push:
    branches: [ main ]
    tags: [ 'v*' ]
  pull_request:
    branches: [ main ]

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: 17
      - uses: gradle/actions/setup-gradle@v4

      - name: Build Debug & Test
        run: ./gradlew assembleDebug testDebugUnitTest

      - name: Build Signed Release APK (on Tag)
        if: startsWith(github.ref, 'refs/tags/v')
        env:
          KEYSTORE_BASE64: ${{ secrets.KEYSTORE_BASE64 }}
          KEYSTORE_PASSWORD: ${{ secrets.KEYSTORE_PASSWORD }}
          KEY_ALIAS: ${{ secrets.KEY_ALIAS }}
          KEY_PASSWORD: ${{ secrets.KEY_PASSWORD }}
        run: |
          echo "$KEYSTORE_BASE64" | base64 -d > app/release.jks
          ./gradlew assembleRelease

      - name: Publish GitHub Release
        if: startsWith(github.ref, 'refs/tags/v')
        uses: softprops/action-gh-release@v2
        with:
          files: app/build/outputs/apk/release/*.apk
          generate_release_notes: true
```

- [x] 本機生成 `release.jks`（`*.jks`、`*.keystore` 已加入 `.gitignore`）。
- [x] 至 GitHub Repository 設定 4 組 Actions Secrets（`KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`）。
- [x] 更新 `app/build.gradle.kts` 的 `signingConfigs`（已完成 `applicationId` 更換為 `com.ian.deskclockwidgets`）。
- [x] 建立根目錄 `.github/workflows/android-ci-release.yml`（推送 `v*` Tag 即可自動編譯簽章並建立 GitHub Release）。
- [x] （選填）於設定頁接回新版 `AuthorConfig.GITHUB_REPO` 的版本更新檢查按鈕（已於 `AppUpdateSection.kt` 實作並於 `MainActivity.kt` 啟用）。

---

### 3. 桌面 Widget 每分鐘精準刷新機制
目前 `DeskClockGlanceWidget` 透過離屏 Bitmap 呈現 8 款自訂錶盤，但 Android `appwidget-provider` 的 `updatePeriodMillis` 最小間隔為 30 分鐘。
- [ ] 實作精準整分刷新排程（已完成 `WidgetClockScheduler.kt` 的 `AlarmManager` 整分對齊 + `ClockTickReceiver` 監聽時間／時區／日期／開機／套件更新；尚缺 `ACTION_SCREEN_ON` 螢幕喚醒補刷）。
- [ ] 監聽電量與充電狀態變化，在開啟「顯示電量」的 Widget 上即時刷新電池圖示。

---

### 4. 未來新增錶盤與 GitHub Tags 動態資源包（OTA）
- [ ] **內建擴充**：依 [WIDGET_STYLE_GUIDE.md](WIDGET_STYLE_GUIDE.md) 檢核清單，在 `ClockFaceRegistry.kt` 與 `ClockFaceBitmapRenderer.kt` 註冊新錶盤。
- [ ] **OTA 動態錶盤包（可選進階）**：
  - 在 GitHub Repo 維護 `themes/manifest.json` 與各錶盤 `.zip`（內含 `0-9`、`:`、`AM/PM` 向量/PNG 與 `style.json`）。
  - 實作下載管理員將錶盤包解壓至 `context.filesDir/themes/<id>/`，並由 `ClockFaceRegistry` 動態載入至主 APP 與桌面 Widget。

---

### 5. 程式碼瘦身與細節清理
- [ ] 將 `MainActivity.kt` 中仍殘留的內嵌天氣／日曆查詢函式統一改為呼叫 `WeatherRepository` 與 `CalendarRepository`，消除重複程式碼。
- [ ] 將 `MainActivity.kt`（目前仍超過 5,000 行）依職責拆分為 `ui/clock/`、`ui/side/`、`ui/settings/` 等獨立檔案。
- [ ] 修正 4 份 `strings.xml` 中 `layout_dual_left` / `layout_dual_right` 的 `formatted="false"` 編譯警告。
- [x] 清理不再使用的舊社群圖示資源（`ic_youtube`、`ic_facebook`、`ic_instagram`、`ic_github`、`ic_bilibili`）。

---

### 6. 實機驗收測試清單
- [ ] **多實例獨立性**：桌面上同時放置 `4×2`、`4×1`、`2×2`、`2×1`，各自設定不同錶盤、透明度（含 `0%` 全透明）、M3 動態主題色與鎖定狀態，確認彼此不互相干擾。
- [ ] **鎖定與重設**：鎖定後確認桌面點擊不會開啟編輯器，且可透過系統長按 `reconfigurable` 入口重新解鎖編輯。
- [ ] **摺疊機測試**：驗證外螢幕 ↔ 展開大螢幕切換時 Widget 自動自適應重繪，且半摺帳篷模式仍可正常觸發全螢幕桌面時鐘。
