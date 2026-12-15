package com.panwear.watch.ui.i18n

/**
 * 界面语言。文案表见同包的 Str*.kt，键是中文原文，缺条目自动回退中文。
 */
enum class AppLang(val tag: String, val nativeName: String) {
    ZH_HANS("zh-CN", "简体中文"),
    ZH_HANT("zh-TW", "繁體中文"),
    EN("en", "English"),
    JA("ja", "日本語"),
    KO("ko", "한국어"),
    ES("es", "Español"),
    PT("pt", "Português"),
    RU("ru", "Русский"),
    AR("ar", "العربية");

    val isRtl: Boolean get() = this == AR

    companion object {
        /** 九宫格顺序：按行优先，与列表索引一一对应。 */
        val grid: List<AppLang> = entries

        fun of(tag: String?): AppLang = when (tag) {
            // v2.4.41 起意大利语槽位改为俄语，老用户的选择平滑迁移过来。
            "it" -> RU
            else -> entries.firstOrNull { it.tag == tag } ?: ZH_HANS
        }
    }
}
