package com.ian.deskclockwidgets.config

/**
 * 作者與專案資訊設定預留區。
 * 未來需要顯示作者資訊、社群連結或透過 GitHub Tags / Releases 推播更新與新錶盤時，
 * 僅需於此處填入對應欄位，設定頁與更新模組將自動啟用。
 */
data class AuthorLink(
    val label: String,
    val url: String
)

object AuthorConfig {
    /** 作者顯示名稱（留空則在設定頁顯示預留狀態） */
    const val AUTHOR_NAME: String = "Ian"

    /** 專案說明或副標題（選填） */
    const val AUTHOR_SUBTITLE: String = "DeskClockWidgets"

    /** GitHub Repository（格式："owner/repo"，留空則停用 GitHub Tags 檢查） */
    const val GITHUB_REPO: String = "ian7814508123/desktop-clock-widgets"

    /** 未來動態錶盤包 manifest.json 路徑（相對於 GitHub Tag / Release，留空則僅使用內建錶盤） */
    const val THEME_MANIFEST_URL: String = ""

    /** 外部連結清單（留空則不顯示連結按鈕） */
    val LINKS: List<AuthorLink> = listOf(
        AuthorLink(label = "GitHub", url = "https://github.com/ian7814508123/desktop-clock-widgets"),
    )

    val hasAuthorInfo: Boolean
        get() = AUTHOR_NAME.isNotBlank() || LINKS.isNotEmpty()

    val hasGithubRepo: Boolean
        get() = GITHUB_REPO.isNotBlank()
}
