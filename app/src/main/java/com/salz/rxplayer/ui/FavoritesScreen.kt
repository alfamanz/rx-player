package com.salz.rxplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import com.salz.rxplayer.RxPlayerApp
import com.salz.rxplayer.data.FavoriteEntry
import com.salz.rxplayer.ui.components.PreviewDialog
import com.salz.rxplayer.ui.components.VideoCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    onBack: () -> Unit,
    onOpenItem: (FavoriteEntry) -> Unit,
) {
    val context = LocalContext.current
    val app = remember { context.applicationContext as RxPlayerApp }
    val items by app.favorites.items.collectAsState()
    var previewTarget by remember { mutableStateOf<FavoriteEntry?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Favorit", fontWeight = FontWeight.Bold)
                        Text(
                            text = "${items.size} video tersimpan",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (items.isEmpty()) {
                Text(
                    text = "Belum ada video favorit.\nTekan ikon hati di kartu video untuk menyimpannya.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(items, key = { _, entry -> entry.url }) { _, entry ->
                        VideoCard(
                            title = entry.title,
                            image = entry.image,
                            previewUrl = entry.preview,
                            duration = entry.duration,
                            quality = entry.quality,
                            views = entry.views,
                            rating = entry.rating,
                            isFavorite = true,
                            onToggleFavorite = {
                                app.favorites.remove(entry.url)
                                toast(context, "Dihapus dari favorit")
                            },
                            onClick = { onOpenItem(entry) },
                            onPreview = { previewTarget = entry },
                        )
                    }
                }
            }
        }
    }

    previewTarget?.let { entry ->
        val url = entry.preview
        if (!url.isNullOrBlank()) {
            PreviewDialog(
                previewUrl = url,
                title = entry.title,
                onClose = { previewTarget = null },
                onOpen = {
                    previewTarget = null
                    onOpenItem(entry)
                },
            )
        } else {
            previewTarget = null
        }
    }
}
