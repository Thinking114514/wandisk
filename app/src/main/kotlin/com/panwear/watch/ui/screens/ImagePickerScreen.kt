package com.panwear.watch.ui.screens

import android.Manifest
import com.panwear.watch.ui.i18n.tx
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import coil.compose.AsyncImage
import com.panwear.watch.R
import com.panwear.watch.ui.components.PanChip
import com.panwear.watch.ui.components.rememberControlGlass
import com.panwear.watch.ui.components.PanLoadingIndicator
import com.panwear.watch.ui.theme.Lime
import com.panwear.watch.ui.theme.PanScreenScaffold
import com.panwear.watch.ui.theme.TextMuted
import com.panwear.watch.ui.viewmodel.BackgroundViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 自研图片选择器。
 *
 * Wear OS 没有系统文档选择器（多数固件连 DocumentsUI 都没有，ACTION_OPEN_DOCUMENT 会直接抛
 * ActivityNotFoundException），所以这里直接查 MediaStore 的图片表，用缩略图列出来让用户点。
 * 选中后复制进应用私有目录（见 BackgroundImageStore），不依赖长期 URI 授权。
 */
@Composable
fun ImagePickerScreen(
    onBack: () -> Unit,
    onPicked: () -> Unit = onBack,
    vm: BackgroundViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val listState = rememberScalingLazyListState()

    var granted by remember { mutableStateOf(hasImageReadPermission(context)) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok -> granted = ok }

    var images by remember { mutableStateOf<List<GalleryImage>?>(null) }
    // 没相册权限也照常查：下载目录部分免权限可读，标题下方会提示相册需要授权。
    LaunchedEffect(granted) {
        images = null
        images = withContext(Dispatchers.IO) {
            queryGallery(context, com.panwear.watch.transfer.DownloadPaths.root(context))
        }
    }

    val busy = vm.busy

    PanScreenScaffold(
        scrollState = listState,
        edgeButton = { EdgeBack(onBack) },
    ) { padding ->
        ScalingLazyColumn(
            state = listState,
            contentPadding = padding,
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Text(
                        tx("选择背景图"),
                        style = MaterialTheme.typography.titleSmall,
                        color = Lime,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        tx("取手表相册里的图片。选好后可再调位置、大小、旋转、亮度、模糊。"),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                }
            }

            if (!granted) {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        PanChip(
                            tx("允许访问相册"),
                            iconRes = R.drawable.ic_win11_theme,
                            selected = true,
                            onClick = { launcher.launch(imageReadPermission()) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            tx("未授权时只列出已下载到腕盘的图片；授权后能看到手表相册里的全部图片。"),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }
                }
            }

            if (busy) {
                item {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PanLoadingIndicator()
                        Spacer(Modifier.height(6.dp))
                        Text(tx("正在处理图片…"), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                }
            } else if (images == null) {
                item { PanLoadingIndicator() }
            } else if (images!!.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        Text(tx("手表相册里没有图片"), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            tx("先用腕盘下载一张图片，或把图片同步到手表相册后再回来选。相册授权了仍为空，通常是手表固件没有媒体索引。"),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }
                }
            } else {
                items(images!!.size) { index ->
                    val img = images!![index]
                    GalleryRow(
                        image = img,
                        onClick = {
                            when (val model = img.model) {
                                is Uri -> vm.pick(model) { onPicked() }
                                is java.io.File -> vm.pickFile(model) { onPicked() }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun GalleryRow(image: GalleryImage, onClick: () -> Unit) {
    val cardShape = CardDefaults.shape
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .then(rememberControlGlass(cardShape, solid = MaterialTheme.colorScheme.surfaceContainer)),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = image.model,
                contentDescription = image.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    image.name.ifBlank { tx("图片") },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(tx("点一下设为背景"), style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1)
            }
        }
    }
}

/** 可选的一张图：相册里的 content Uri，或下载目录里的文件。 */
private data class GalleryImage(val model: Any, val name: String)

private fun imageReadPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_IMAGES
    else Manifest.permission.READ_EXTERNAL_STORAGE

private fun hasImageReadPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, imageReadPermission()) == PackageManager.PERMISSION_GRANTED

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "heif")

/**
 * 两个来源合并：
 *  1. 应用下载目录（网盘下载的图，免权限直读，排在前面，用户最可能想用这个）；
 *  2. MediaStore 相册（系统相机/同步进来的图）。
 * 相册部分失败（没权限、固件无媒体索引）只影响这一半，不会让整页变空。
 */
private fun queryGallery(context: Context, downloadRoot: java.io.File): List<GalleryImage> {
    val result = ArrayList<GalleryImage>()

    runCatching {
        if (downloadRoot.exists()) {
            downloadRoot.walkTopDown()
                .maxDepth(3)
                .filter { it.isFile && it.extension.lowercase() in IMAGE_EXTENSIONS }
                .take(60)
                .forEach { result += GalleryImage(it, it.name) }
        }
    }

    runCatching {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
        )
        context.contentResolver.query(
            collection,
            projection,
            null,
            null,
            "${MediaStore.Images.Media.DATE_ADDED} DESC",
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            var added = 0
            while (cursor.moveToNext() && added < 200) {
                val id = cursor.getLong(idCol)
                result += GalleryImage(
                    ContentUris.withAppendedId(collection, id),
                    cursor.getString(nameCol) ?: "",
                )
                added++
            }
        }
    }

    return result
}
