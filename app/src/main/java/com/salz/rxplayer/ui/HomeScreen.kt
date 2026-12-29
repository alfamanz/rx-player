package com.salz.rxplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salz.rxplayer.RxPlayerApp
import com.salz.rxplayer.data.HomeViewModel
import com.salz.rxplayer.data.Settings
import com.salz.rxplayer.data.VideoItem
import com.salz.rxplayer.data.toFavorite
import com.salz.rxplayer.ui.components.ErrorState
import com.salz.rxplayer.ui.components.PreviewDialog
import com.salz.rxplayer.ui.components.SettingsDialog
import com.salz.rxplayer.ui.components.StaleBanner
import com.salz.rxplayer.ui.components.VideoCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenItem: (VideoItem) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenFavorites: () -> Unit,
    vm: HomeViewModel = viewModel(),
) {
    val context = LocalContext.current
    val settings = remember { Settings(context) }
    val app = context.applicationContext as RxPlayerApp
    val favorites by app.favorites.items.collectAsState()
    val history by app.history.snapshot.collectAsState()
    val favoriteUrls = remember(favorites) { favorites.mapTo(HashSet()) { it.url } }
    val hasHistory = history.searches.isNotEmpty() || history.watches.isNotEmpty() || favorites.isNotEmpty()
    var showSettings by remember { mutableStateOf(false) }
    var previewTarget by remember { mutableStateOf<VideoItem?>(null) }
    val state = vm.state

    LaunchedEffect(Unit) { vm.onResume() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("RX Player", fontWeight = FontWeight.Bold)
                        Text(
                            text = if (hasHistory) "Rekomendasi dari riwayat kamu" else "Belum ada riwayat",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenFavorites) {
                        Icon(
                            imageVector = if (favoriteUrls.isEmpty()) Icons.Filled.FavoriteBorder else Icons.Filled.Favorite,
                            contentDescription = "Favorit",
                            tint = if (favoriteUrls.isEmpty()) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(onClick = { vm.load(skipCache = true) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Muat ulang")
                    }
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Default.Search, contentDescription = "Cari")
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Pengaturan")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (state.stale) StaleBanner()
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    state.loading && state.items.isEmpty() -> CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    state.error != null && state.items.isEmpty() -> ErrorState(
                        message = state.error ?: "",
                        onRetry = { vm.load() },
                        modifier = Modifier.align(Alignment.Center),
                    )
                    state.items.isEmpty() && state.loaded -> Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Belum ada rekomendasi",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (hasHistory) {
                                "Riwayat masih sedikit — cari, tonton, atau simpan beberapa video, home akan terisi otomatis."
                            } else {
                                "Cari, tonton, atau simpan video dulu. Home akan terisi otomatis dari riwayat dan favorit kamu."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = onOpenSearch) { Text("Cari video") }
                    }
                    state.items.isEmpty() -> Unit
                    else -> LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(state.items, key = { _, item -> item.url }) { _, item ->
                            VideoCard(
                                title = item.title,
                                image = item.image,
                                previewUrl = item.preview,
                                duration = item.duration,
                                quality = item.quality,
                                views = item.views,
                                rating = item.rating,
                                isFavorite = item.url in favoriteUrls,
                                onToggleFavorite = {
                                    val added = app.favorites.toggle(item.toFavorite())
                                    toast(context, if (added) "Ditambahkan ke favorit" else "Dihapus dari favorit")
                                },
                                onClick = { onOpenItem(item) },
                                onPreview = { previewTarget = item },
                            )
                        }
                    }
                }
            }
        }
    }

    previewTarget?.let { item ->
        val url = item.preview
        if (!url.isNullOrBlank()) {
            PreviewDialog(
                previewUrl = url,
                title = item.title,
                onClose = { previewTarget = null },
                onOpen = {
                    previewTarget = null
                    onOpenItem(item)
                },
            )
        } else {
            previewTarget = null
        }
    }

    if (showSettings) {
        SettingsDialog(
            current = settings.baseUrl,
            onDismiss = { showSettings = false },
            onSave = { url ->
                settings.baseUrl = url
                showSettings = false
                vm.load(skipCache = true)
            },
        )
    }
}
