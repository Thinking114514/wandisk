package com.panwear.watch.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.panwear.watch.R
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.RoundToast
import com.panwear.watch.ui.i18n.tx
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.PanScreenScaffold
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.util.AppLinks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 四类法律文书：id 对应 assets/legal/{zh,en}/<id>.md。 */
private data class LegalDoc(val id: String, val labelKey: String)

private val LEGAL_DOCS = listOf(
    LegalDoc("terms", "用户服务协议"),
    LegalDoc("privacy", "隐私政策"),
    LegalDoc("copyright", "版权声明"),
    LegalDoc("oss", "开源协议说明"),
)

/**
 * 法律与协议：离线阅读《用户服务协议》《隐私政策》《版权声明》《开源协议说明》。
 *
 * 正文存放于 assets/legal/{zh,en} 目录下的 md 文件，与开源仓库 docs/legal 的网页版同源；
 * 断网也能完整查看（隐私政策/用户协议首次启动强制同意时也是跳到这里看全文）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LegalScreen(
    onBack: () -> Unit,
    initialDoc: String = "terms",
) {
    val context = LocalContext.current
    val listState = rememberScalingLazyListState()
    var doc by remember { mutableStateOf(if (LEGAL_DOCS.any { it.id == initialDoc }) initialDoc else "terms") }
    var english by remember { mutableStateOf(false) }
    val lang = if (english) "en" else "zh"

    // 资源很小（数十 KB），IO 线程读取；切换文书/语言时重新读取。
    val raw by produceState(initialValue = "", lang, doc) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open("legal/$lang/$doc.md").bufferedReader().use { it.readText() }
            }.getOrDefault("")
        }
    }
    val blocks = remember(raw) { parseLegalBlocks(raw) }

    PanScreenScaffold(scrollState = listState, edgeButton = { EdgeBack(onBack) }) { padding ->
        ScalingLazyColumn(
            state = listState,
            contentPadding = padding,
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            // 顶对齐：法律文本很长，默认首项居中会把页面标题推到屏幕外。
            autoCentering = null,
        ) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text(tx("法律与协议"), style = MaterialTheme.typography.titleLarge, color = Lime)
                    Text(tx("离线阅读 · 中英双语"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LEGAL_DOCS.forEach { d ->
                        PanChip(
                            text = tx(d.labelKey),
                            selected = doc == d.id,
                            onClick = { doc = d.id },
                        )
                    }
                }
            }
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PanChip(
                        text = if (english) "中文" else "English",
                        iconRes = R.drawable.ic_win11_globe,
                        selected = english,
                        onClick = { english = !english },
                    )
                    PanChip(
                        text = tx("网页版"),
                        iconRes = R.drawable.ic_win11_link,
                        onClick = {
                            val url = AppLinks.LEGAL_WEB_URL
                            val opened = url.isNotBlank() && runCatching {
                                context.startActivity(
                                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }.isSuccess
                            if (!opened) RoundToast.show("${tx("没有可用的浏览器，请访问")}：$url")
                        },
                    )
                }
            }
            if (blocks.isEmpty()) {
                item {
                    Text(
                        tx("协议加载失败"),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    )
                }
            } else {
                items(blocks.size) { index -> LegalBlockView(blocks[index]) }
            }
            item { LegalFooter(english) }
        }
    }
}

private sealed interface LegalBlock {
    data class H1(val text: String) : LegalBlock
    data class H2(val text: String) : LegalBlock
    data class H3(val text: String) : LegalBlock
    data class Bullet(val text: String) : LegalBlock
    data class Para(val text: String) : LegalBlock
}

/** 极简 Markdown 解析：只识别 # / ## / ### 标题与 "- " 列表，其余按段落渲染（正文不使用其它语法）。 */
private fun parseLegalBlocks(md: String): List<LegalBlock> =
    md.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { line ->
            when {
                line.startsWith("### ") -> LegalBlock.H3(line.removePrefix("### ").trim())
                line.startsWith("## ") -> LegalBlock.H2(line.removePrefix("## ").trim())
                line.startsWith("# ") -> LegalBlock.H1(line.removePrefix("# ").trim())
                line.startsWith("- ") -> LegalBlock.Bullet(line.removePrefix("- ").trim())
                else -> LegalBlock.Para(line)
            }
        }
        .toList()

@Composable
private fun LegalBlockView(block: LegalBlock) {
    when (block) {
        is LegalBlock.H1 -> Text(
            block.text,
            style = MaterialTheme.typography.titleMedium,
            color = Lime,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
        )
        is LegalBlock.H2 -> Text(
            block.text,
            style = MaterialTheme.typography.titleSmall,
            color = Lime,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 8.dp, bottom = 2.dp),
        )
        is LegalBlock.H3 -> Text(
            block.text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 6.dp),
        )
        is LegalBlock.Bullet -> Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Text("·", style = MaterialTheme.typography.bodySmall, color = Lime)
            Spacer(Modifier.width(6.dp))
            Text(block.text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        }
        is LegalBlock.Para -> Text(
            block.text,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        )
    }
}

@Composable
private fun LegalFooter(english: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(
            if (english) "Full web version: ${AppLinks.LEGAL_WEB_URL}"
            else "网页版地址：${AppLinks.LEGAL_WEB_URL}",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
        )
        Text(
            tx("开源仓库：{0}", AppLinks.OPEN_SOURCE_URL),
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
        )
    }
}
