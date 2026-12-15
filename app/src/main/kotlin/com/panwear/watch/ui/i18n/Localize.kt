package com.panwear.watch.ui.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 运行时多语言。
 *
 * 设计要点：**中文原文本身就是 key**。这样两件事变得很轻：
 *  - 迁移代码时不用给几百条文案起 key，`"登录"` 直接变成 `tx("登录")`；
 *  - 某种语言漏翻某一条时，[tx] 自动回退中文原文，界面永远不会出现空白或 key 本身。
 *
 * [currentLanguage] 是 Snapshot 状态：Composable 里调 [tx] 会读到它，
 * 因此切换语言时所有读过文案的地方会自动重组，不需要手动刷新。
 */
var currentLanguage by mutableStateOf(AppLang.ZH_HANS)
    private set

/** 由 MainActivity 在设置变化时调用。 */
fun setUiLanguage(lang: AppLang) {
    if (currentLanguage != lang) currentLanguage = lang
}

/** 当前语言对应的翻译表。简体中文即 key 本身，不需要表。 */
private fun tableOf(lang: AppLang): Map<String, String> = when (lang) {
    AppLang.ZH_HANS -> emptyMap()
    AppLang.ZH_HANT -> ZH_HANT
    AppLang.EN -> EN
    AppLang.JA -> JA
    AppLang.KO -> KO
    AppLang.ES -> ES
    AppLang.PT -> PT
    AppLang.RU -> RU
    AppLang.AR -> AR
}

/**
 * 取当前语言的文案。
 *
 * @param key 中文原文；译文表里没有这一条时原样返回。
 * @param args 模板参数，按 `{0}` `{1}` 顺序替换。用占位符而不是格式化串，
 *        是因为翻译后语序会变，参数位置必须能在译文里自由调整。
 */
fun tx(key: String, vararg args: Any?): String {
    val template = tableOf(currentLanguage)[key] ?: key
    if (args.isEmpty()) return template
    var out = template
    args.forEachIndexed { index, arg ->
        out = out.replace("{$index}", arg?.toString() ?: "")
    }
    return out
}
