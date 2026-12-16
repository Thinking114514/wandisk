package com.panwear.watch.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import com.panwear.watch.data.model.PanCategory
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.ui.screens.AboutScreen
import com.panwear.watch.ui.screens.BackgroundEditorScreen
import com.panwear.watch.ui.screens.ImagePickerScreen
import com.panwear.watch.ui.screens.BrowseScreen
import com.panwear.watch.ui.screens.CapacityScreen
import com.panwear.watch.ui.screens.FavoritesScreen
import com.panwear.watch.ui.screens.FileManagerScreen
import com.panwear.watch.ui.screens.HomeScreen
import com.panwear.watch.ui.screens.HomeEditorScreen
import com.panwear.watch.ui.screens.ShortcutPickerScreen
import com.panwear.watch.ui.screens.LocalFilesScreen
import com.panwear.watch.ui.screens.LegalScreen
import com.panwear.watch.ui.screens.LoginScreen
import com.panwear.watch.ui.screens.PreviewScreen
import com.panwear.watch.ui.screens.RecentsScreen
import com.panwear.watch.ui.screens.SearchScreen
import com.panwear.watch.ui.screens.ShareManageScreen
import com.panwear.watch.ui.screens.ShareOpenScreen
import com.panwear.watch.ui.screens.SettingsScreen
import com.panwear.watch.ui.screens.TransfersScreen
import com.panwear.watch.ui.screens.TrashScreen
import com.panwear.watch.ui.login.WatchWebLoginActivity
import com.panwear.watch.ui.components.RoundToast
import com.panwear.watch.ui.i18n.tx

@Composable
fun PanNavHost(
    navController: NavHostController,
    tileTarget: String? = null,
    onTileTargetConsumed: () -> Unit = {},
) {
    // 系统 Tile 点击进来：等导航图挂好后再跳到目标页，并清掉目标避免重复导航。
    LaunchedEffect(tileTarget) {
        if (tileTarget.isNullOrBlank()) return@LaunchedEffect
        val target = when (tileTarget) {
            "browse" -> Routes.browse("/")
            "search" -> Routes.SEARCH
            "transfers" -> Routes.TRANSFERS
            "capacity" -> Routes.CAPACITY
            else -> Routes.HOME
        }
        navController.navigate(target)
        onTileTargetConsumed()
    }

    // Wear OS 标准返回动画：左边缘右滑页面沿圆弧跟手划走；系统返回键支持预测性滑走过渡
    SwipeDismissableNavHost(navController = navController, startDestination = Routes.login(false)) {
        composable(
            Routes.LOGIN,
            arguments = listOf(navArgument("relogin") { type = NavType.BoolType; defaultValue = false }),
        ) { entry ->
            val ctx = navController.context
            val relogin = entry.arguments?.getBoolean("relogin") ?: false
            LoginScreen(
                relogin = relogin,
                onBack = { navController.navigate(Routes.HOME) { popUpTo(Routes.LOGIN) { inclusive = true } } },
                onOpenLegal = { navController.navigate(Routes.LEGAL) },
                onWebLogin = {
                    // 多数 Wear 固件没有系统 WebView：先探测，避免跳进一个只能「返回」的死页面。
                    val hasWebView = runCatching { android.webkit.WebView.getCurrentWebViewPackage() }
                        .getOrNull() != null
                    if (hasWebView) {
                        ctx.startActivity(Intent(ctx, WatchWebLoginActivity::class.java))
                    } else {
                        RoundToast.show(tx("本机缺少 WebView，请用「粘贴 BDUSS」登录"))
                    }
                },
            )
        }
        composable(Routes.HOME) {
            HomeScreen(
                onBrowse = { navController.navigate(Routes.browse(it)) },
                onSearch = { navController.navigate(Routes.SEARCH) },
                onTransfers = { navController.navigate(Routes.TRANSFERS) },
                onLocalFiles = { navController.navigate(Routes.LOCAL_FILES) },
                onFileManager = { navController.navigate(Routes.FILE_MANAGER) },
                onFavorites = { navController.navigate(Routes.FAVORITES) },
                onRecents = { navController.navigate(Routes.RECENTS) },
                onTrash = { navController.navigate(Routes.TRASH) },
                onShareManage = { navController.navigate(Routes.SHARE_MANAGE) },
                onShareOpen = { navController.navigate(Routes.SHARE_OPEN) },
                onCapacity = { navController.navigate(Routes.CAPACITY) },
                onSettings = { navController.navigate(Routes.SETTINGS) },
                onLogin = { navController.navigate(Routes.login(true)) },
                onOpenShortcut = { item ->
                    if (item.isDir) navController.navigate(Routes.browse(item.path))
                    else navController.navigate(Routes.preview(item.fsId, item.name, item.path, item.isDir, item.category.name, item.size))
                },
                onHomeEditor = { navController.navigate(Routes.HOME_EDITOR) },
            )
        }
        composable(
            Routes.BROWSE,
            arguments = listOf(navArgument("path") { type = NavType.StringType; defaultValue = "/" }),
        ) { entry ->
            val path = Uri.decode(entry.arguments?.getString("path") ?: "/")
            BrowseScreen(
                path = path,
                onBack = { navController.popBackStack() },
                onOpenDir = { navController.navigate(Routes.browse(it)) },
                onPreview = { navController.navigate(Routes.preview(it.fsId, it.name, it.path, it.isDir, it.category.name, it.size)) },
                onSearch = { navController.navigate(Routes.SEARCH) },
                onDownloaded = { navController.navigate(Routes.TRANSFERS) },
            )
        }
        composable(
            Routes.PREVIEW,
            arguments = listOf(
                navArgument("fsId") { type = NavType.StringType },
                navArgument("name") { type = NavType.StringType },
                navArgument("path") { type = NavType.StringType },
                navArgument("dir") { type = NavType.StringType },
                navArgument("cat") { type = NavType.StringType },
                navArgument("size") { type = NavType.StringType },
            ),
        ) { entry ->
            val a = entry.arguments
            val item = PanItem(
                fsId = a?.getString("fsId")?.toLongOrNull() ?: 0L,
                name = Uri.decode(a?.getString("name").orEmpty()),
                path = Uri.decode(a?.getString("path").orEmpty()),
                isDir = a?.getString("dir") == "1",
                size = a?.getString("size")?.toLongOrNull() ?: 0L,
                modifiedAt = 0L,
                category = runCatching { PanCategory.valueOf(a?.getString("cat").orEmpty()) }.getOrDefault(PanCategory.OTHER),
            )
            PreviewScreen(
                item = item,
                onBack = { navController.popBackStack() },
                onDownloaded = { navController.navigate(Routes.TRANSFERS) },
            )
        }
        composable(Routes.SEARCH) {
            SearchScreen(
                onBack = { navController.popBackStack() },
                onOpenItem = { navController.navigate(Routes.preview(it.fsId, it.name, it.path, it.isDir, it.category.name, it.size)) },
            )
        }
        composable(Routes.TRANSFERS) {
            TransfersScreen(
                onBack = { navController.popBackStack() },
                onUpload = { navController.navigate(Routes.FILE_MANAGER) },
            )
        }
        composable(Routes.LOCAL_FILES) {
            LocalFilesScreen(
                onBack = { navController.popBackStack() },
                onUploaded = { navController.navigate(Routes.TRANSFERS) },
                onPickUpload = { navController.navigate(Routes.FILE_MANAGER) },
            )
        }
        composable(Routes.FILE_MANAGER) {
            FileManagerScreen(
                onBack = { navController.popBackStack() },
                onUploaded = { navController.navigate(Routes.TRANSFERS) },
            )
        }
        composable(Routes.SHARE_MANAGE) {
            ShareManageScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.SHARE_OPEN) {
            ShareOpenScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.TRASH) { TrashScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.FAVORITES) {
            FavoritesScreen(
                onBack = { navController.popBackStack() },
                onOpen = { navController.navigate(Routes.preview(it.fsId, it.name, it.path, it.isDir, it.category.name, it.size)) },
            )
        }
        composable(Routes.RECENTS) {
            RecentsScreen(
                onBack = { navController.popBackStack() },
                onOpen = { navController.navigate(Routes.preview(it.fsId, it.name, it.path, it.isDir, it.category.name, it.size)) },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onLogin = { navController.navigate(Routes.login(true)) },
                onAbout = { navController.navigate(Routes.ABOUT) },
                onHomeEditor = { navController.navigate(Routes.HOME_EDITOR) },
                onPickBackground = { navController.navigate(Routes.IMAGE_PICKER) },
                onBackgroundEditor = { navController.navigate(Routes.BACKGROUND_EDITOR) },
            )
        }
        composable(Routes.IMAGE_PICKER) {
            ImagePickerScreen(
                onBack = { navController.popBackStack() },
                // 选完直接进调节页，省掉「返回设置再点调整」这一步。
                onPicked = {
                    navController.navigate(Routes.BACKGROUND_EDITOR) {
                        popUpTo(Routes.IMAGE_PICKER) { inclusive = true }
                    }
                },
            )
        }
        composable(Routes.BACKGROUND_EDITOR) {
            BackgroundEditorScreen(
                onBack = { navController.popBackStack() },
                onPickImage = { navController.navigate(Routes.IMAGE_PICKER) },
            )
        }
        composable(Routes.ABOUT) {
            AboutScreen(
                onBack = { navController.popBackStack() },
                onLegal = { navController.navigate(Routes.LEGAL) },
            )
        }
        composable(Routes.LEGAL) { LegalScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.CAPACITY) { CapacityScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.HOME_EDITOR) {
            HomeEditorScreen(
                onBack = { navController.popBackStack() },
                onPickShortcut = { navController.navigate(Routes.SHORTCUT_PICKER) },
            )
        }
        composable(Routes.SHORTCUT_PICKER) {
            ShortcutPickerScreen(
                onBack = { navController.popBackStack() },
                onPicked = { navController.popBackStack() },
            )
        }
    }
}
