package com.salz.rxplayer.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.salz.rxplayer.data.FavoriteEntry
import com.salz.rxplayer.data.VideoItem

@Composable
fun RxApp() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            HomeScreen(
                onOpenItem = { item: VideoItem -> nav.navigate("detail/${Uri.encode(item.url)}") },
                onOpenSearch = { nav.navigate("search") },
                onOpenFavorites = { nav.navigate("favorites") },
            )
        }
        composable("search") {
            SearchScreen(
                onBack = { nav.popBackStack() },
                onOpenItem = { item: VideoItem -> nav.navigate("detail/${Uri.encode(item.url)}") },
            )
        }
        composable("favorites") {
            FavoritesScreen(
                onBack = { nav.popBackStack() },
                onOpenItem = { entry: FavoriteEntry -> nav.navigate("detail/${Uri.encode(entry.url)}") },
            )
        }
        composable(
            route = "detail/{url}",
            arguments = listOf(navArgument("url") { type = NavType.StringType }),
        ) {
            DetailScreen(
                onBack = { nav.popBackStack() },
                onOpenRelated = { url -> nav.navigate("detail/${Uri.encode(url)}") },
            )
        }
    }
}
