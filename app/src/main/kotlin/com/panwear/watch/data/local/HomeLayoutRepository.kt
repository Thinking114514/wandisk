package com.panwear.watch.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.panwear.watch.data.model.DefaultHomeTiles
import com.panwear.watch.data.model.HomeTile
import com.panwear.watch.data.model.HomeTileKind
import com.panwear.watch.data.model.HomeTileShape
import com.panwear.watch.data.model.HomeTileSize
import com.panwear.watch.data.model.HomeTileSpan
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

private val Context.homeLayoutDataStore: DataStore<Preferences> by preferencesDataStore("pan_home_layout")

/**
 * 主页自定义布局的持久化。
 * - customEnabled：是否在设置里选开自定义（默认关，关闭时主页用固定默认布局）。
 * - tilesJson：卡片列表（顺序=位置，含显示/大小/形状/快捷方式指向）。
 */
@Singleton
class HomeLayoutRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val customEnabled = booleanPreferencesKey("home_custom_enabled")
        val tilesJson = stringPreferencesKey("home_tiles_json")
    }

    data class Layout(
        val customEnabled: Boolean = false,
        val tiles: List<HomeTile> = DefaultHomeTiles.build(),
    )

    val layout: Flow<Layout> = context.homeLayoutDataStore.data.map { p ->
        val enabled = p[Keys.customEnabled] ?: false
        val raw = p[Keys.tilesJson]
        val tiles = if (raw.isNullOrBlank()) DefaultHomeTiles.build() else runCatching { decode(raw) }
            .getOrDefault(DefaultHomeTiles.build())
        Layout(customEnabled = enabled, tiles = tiles)
    }

    suspend fun setCustomEnabled(value: Boolean) = context.homeLayoutDataStore.edit {
        it[Keys.customEnabled] = value
    }

    suspend fun saveTiles(tiles: List<HomeTile>) = context.homeLayoutDataStore.edit {
        it[Keys.tilesJson] = encode(tiles)
    }

    /** 恢复默认布局：清空自定义列表（下次读取回落到默认），但保留开关状态。 */
    suspend fun resetTiles() = context.homeLayoutDataStore.edit {
        it.remove(Keys.tilesJson)
    }

    private fun encode(tiles: List<HomeTile>): String {
        val arr = JSONArray()
        tiles.forEach { t ->
            val o = JSONObject().apply {
                put("id", t.id)
                put("kind", t.kind.name)
                put("label", t.label)
                put("subtitle", t.subtitle)
                put("iconRes", t.iconRes)
                put("accentHex", t.accentHex)
                put("actionKey", t.actionKey)
                put("visible", t.visible)
                put("size", t.size.name)
                put("shape", t.shape.name)
                put("span", t.span.name)
                put("fsId", t.fsId)
                put("path", t.path)
                put("isDir", t.isDir)
                put("cat", t.cat)
                put("fileSize", t.fileSize)
            }
            arr.put(o)
        }
        return arr.toString()
    }

    private fun decode(raw: String): List<HomeTile> {
        val arr = JSONArray(raw)
        val out = mutableListOf<HomeTile>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out += HomeTile(
                id = o.optString("id"),
                kind = runCatching { HomeTileKind.valueOf(o.optString("kind")) }.getOrDefault(HomeTileKind.ACTION),
                label = o.optString("label"),
                subtitle = o.optString("subtitle"),
                iconRes = o.optInt("iconRes"),
                accentHex = o.optString("accentHex", "#D7FF3F"),
                actionKey = o.optString("actionKey"),
                visible = o.optBoolean("visible", true),
                size = runCatching { HomeTileSize.valueOf(o.optString("size")) }.getOrDefault(HomeTileSize.NORMAL),
                shape = runCatching { HomeTileShape.valueOf(o.optString("shape")) }.getOrDefault(HomeTileShape.ROUNDED),
                span = runCatching { HomeTileSpan.valueOf(o.optString("span", "FULL")) }.getOrDefault(HomeTileSpan.FULL),
                fsId = o.optLong("fsId"),
                path = o.optString("path"),
                isDir = o.optBoolean("isDir"),
                cat = o.optString("cat", "OTHER"),
                fileSize = o.optLong("fileSize"),
            )
        }
        return out
    }
}
