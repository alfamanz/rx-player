package com.salz.rxplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salz.rxplayer.RxPlayerApp
import com.salz.rxplayer.data.SearchViewModel
import com.salz.rxplayer.data.VideoItem
import com.salz.rxplayer.data.toFavorite
import com.salz.rxplayer.ui.components.ErrorState
import com.salz.rxplayer.ui.components.LoadMoreFooter
import com.salz.rxplayer.ui.components.PreviewDialog
import com.salz.rxplayer.ui.components.StaleBanner
import com.salz.rxplayer.ui.components.VideoCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenItem: (VideoItem) -> Unit,
    vm: SearchViewModel = viewModel(),
) {
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val app = context.applicationContext as RxPlayerApp
    val favorites by app.favorites.items.collectAsState()
    val favoriteUrls = remember(favorites) { favorites.mapTo(HashSet()) { it.url } }
    var previewTarget by remember { mutableStateOf<VideoItem?>(null) }
    val state = vm.state

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Cari video", fontWeight = FontWeight.Bold) },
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
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = vm.query,
                onValueChange = { vm.onQueryChange(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                placeholder = { Text("Kata kunci, misal: wuwa") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    focusManager.clearFocus()
                    vm.submit()
                }),
                trailingIcon = {
                    IconButton(onClick = {
                        focusManager.clearFocus()
                        vm.submit()
                    }) {
                        Icon(Icons.Default.Search, contentDescription = "Cari")
                    }
                },
            )
            if (state.stale) StaleBanner()
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    state.loading && state.items.isEmpty() -> CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    state.error != null && state.items.isEmpty() -> ErrorState(
                        message = state.error ?: "",
                        onRetry = { vm.submit() },
                        modifier = Modifier.align(Alignment.Center),
                    )
                    vm.searchedTerm != null && state.loaded && state.items.isEmpty() -> Text(
                        text = "Tidak ada hasil untuk \"${vm.searchedTerm}\"",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    )
                    state.items.isEmpty() -> Text(
                        text = "Ketik kata kunci lalu tekan cari.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    else -> LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(state.items) { _, item ->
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
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            LoadMoreFooter(
                                loading = state.loading,
                                hasNext = state.hasNext,
                                error = state.error,
                                loaded = state.loaded,
                                onLoadMore = { vm.loadMore() },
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
}
