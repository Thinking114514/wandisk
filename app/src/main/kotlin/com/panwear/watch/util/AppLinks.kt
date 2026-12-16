package com.panwear.watch.util

/** 项目相关外链，集中维护。 */
object AppLinks {
    /** GitHub 开源仓库主页（关于页「开源仓库」按钮跳转地址）。 */
    const val OPEN_SOURCE_URL = "https://github.com/Thinking114514/wandisk"
    /** GitHub Releases 最新版页面。 */
    const val RELEASES_URL = "https://github.com/Thinking114514/wandisk/releases/latest"
    /**
     * 法律协议网页版基地址：GitHub 直接渲染仓库里的 Markdown（docs/legal/{zh,en}/<doc>.md），
     * 无需额外托管、任何网络环境能开 GitHub 就能看。
     * 拼法：LEGAL_WEB_BASE + "/" + lang + "/" + doc + ".md"
     */
    const val LEGAL_WEB_BASE = "https://github.com/Thinking114514/wandisk/blob/master/docs/legal"

    fun legalWebUrl(lang: String, doc: String): String = "$LEGAL_WEB_BASE/$lang/$doc.md"
}
