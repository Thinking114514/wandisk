package com.panwear.watch.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.panwear.watch.data.model.PanCategory
import com.panwear.watch.data.model.PanItem
import com.panwear.watch.ui.screens.BrowseScreen
import com.panwear.watch.ui.screens.CapacityScreen
import com.panwear.watch.ui.screens.FavoritesScreen
import com.panwear.watch.ui.screens.HomeScreen
import com.panwear.watch.ui.screens.LoginScreen
import com.panwear.watch.ui.screens.PreviewScreen
import com.panwear.watch.ui.screens.RecentsScreen
import com.panwear.watch.ui.screens.SearchScreen
import com.panwear.watch.ui.screens.SettingsScreen
import com.panwear.watch.ui.screens.TransfersScreen
import com.panwear.watch.ui.screens.TrashScreen
import com.panwear.watch.ui.login.WatchWebLoginActivity

@Composable
fun PanNavHost(navController: NavHostController) {
    NavHost(navController = navController, startDestination = Routes.LOGIN) {
        composable(Routes.LOGIN) {
            val ctx = navController.context
            LoginScreen(
                onBack = { navController.navigate(Routes.HOME) { popUpTo(Routes.LOGIN) { inclusive = true } } },
                onWebLogin = { ctx.startActivity(Intent(ctx, WatchWebLoginActivity::class.java)) },
            )
        }
        composable(Routes.HOME) {
            HomeScreen(
                onBrowse = { navController.navigate(Routes.browse(it)) },
                onSearch = { navController.navigate(Routes.SEARCH) },
                onTransfers = { navController.navigate(Routes.TRANSFERS) },
                onFavorites = { navController.navigate(Routes.FAVORITES) },
                onRecents = { navController.navigate(Routes.RECENTS) },
                onTrash = { navController.navigate(Routes.TRASH) },
                onCapacity = { navController.navigate(Routes.CAPACITY) },
                onSettings = { navController.navigate(Routes.SETTINGS) },
                onLogin = { navController.navigate(Routes.LOGIN) },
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
            PreviewScreen(item = item, onBack = { navController.popBackStack() })
        }
        composable(Routes.SEARCH) {
            SearchScreen(
                onBack = { navController.popBackStack() },
                onOpenItem = { navController.navigate(Routes.preview(it.fsId, it.name, it.path, it.isDir, it.category.name, it.size)) },
            )
        }
        composable(Routes.TRANSFERS) { TransfersScreen(onBack = { navController.popBackStack() }) }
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
            SettingsScreen(onBack = { navController.popBackStack() }, onLogin = { navController.navigate(Routes.LOGIN) })
        }
        composable(Routes.CAPACITY) { CapacityScreen(onBack = { navController.popBackStack() }) }
    }
}
