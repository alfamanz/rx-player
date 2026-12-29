package com.salz.rxplayer.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.salz.rxplayer.RxPlayerApp
import com.salz.rxplayer.data.DetailResponse
import com.salz.rxplayer.data.DetailViewModel
import com.salz.rxplayer.data.DownloadOption
import com.salz.rxplayer.data.Downloader
import com.salz.rxplayer.data.FavoriteEntry
import com.salz.rxplayer.data.RelatedItem
import com.salz.rxplayer.data.downloadOptions
import com.salz.rxplayer.data.isSignedUrlExpired
import com.salz.rxplayer.data.sourceOptions
import com.salz.rxplayer.data.toFavorite
import com.salz.rxplayer.ui.components.ErrorState
import com.salz.rxplayer.ui.components.StaleBanner
import com.salz.rxplayer.ui.components.VideoPlayer
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    onBack: () -> Unit,
    onOpenRelated: (String) -> Unit,
    vm: DetailViewModel = viewModel(),
) {
    val detail = vm.detail
    val error = vm.error
    val loading = vm.loading
    val context = LocalContext.current
    val app = context.applicationContext as RxPlayerApp
    val favorites by app.favorites.items.collectAsState()
    val favoriteUrls = remember(favorites) { favorites.mapTo(HashSet()) { it.url } }
    val scope = rememberCoroutineScope()
    var pendingDownload by remember { mutableStateOf<DownloadOption?>(null) }

    val startDownload: (DownloadOption) -> Unit = { option ->
        scope.launch {
            val url = vm.resolveFreshUrl(option)
            if (url.isBlank()) {
                toast(context, "Tautan download tidak tersedia")
            } else {
                val ok = Downloader.enqueue(
                    context = context,
                    url = url,
                    title = detail?.title ?: "Video",
                    label = option.label,
                    id = detail?.id.orEmpty(),
                )
                toast(context, if (ok) "Download dimulai — cek notifikasi" else "Gagal memulai download")
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val option = pendingDownload
        pendingDownload = null
        if (granted && option != null) {
            startDownload(option)
        } else if (!granted) {
            toast(context, "Izin penyimpanan diperlukan untuk download")
        }
    }
    val requestDownload: (DownloadOption) -> Unit = { option ->
        val needsLegacyPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        if (needsLegacyPermission) {
            pendingDownload = option
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            startDownload(option)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = detail?.title?.takeIf { it.isNotBlank() } ?: "RX Player",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    if (detail != null) {
                        val isFav = detail.url in favoriteUrls
                        IconButton(onClick = {
                            val added = app.favorites.toggle(detail.toFavorite())
                            toast(context, if (added) "Ditambahkan ke favorit" else "Dihapus dari favorit")
                        }) {
                            Icon(
                                imageVector = if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = if (isFav) "Hapus dari favorit" else "Tambah ke favorit",
                                tint = if (isFav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                    IconButton(onClick = { vm.load(skipCache = true) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Muat ulang")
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
            if (vm.stale) StaleBanner()
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    loading && detail == null -> CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    error != null && detail == null -> ErrorState(
                        message = error,
                        onRetry = { vm.load() },
                        modifier = Modifier.align(Alignment.Center),
                    )
                    detail != null -> DetailContent(
                        detail = detail,
                        favoriteUrls = favoriteUrls,
                        downloadSizes = vm.downloadSizes,
                        onToggleFavorite = { entry ->
                            val added = app.favorites.toggle(entry)
                            toast(context, if (added) "Ditambahkan ke favorit" else "Dihapus dari favorit")
                        },
                        onOpenRelated = onOpenRelated,
                        onProbeSizes = { options -> vm.probeSizes(options) },
                        onDownload = requestDownload,
                        onRefresh = { vm.load(skipCache = true) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DetailContent(
    detail: DetailResponse,
    favoriteUrls: Set<String>,
    downloadSizes: Map<String, Long>,
    onToggleFavorite: (FavoriteEntry) -> Unit,
    onOpenRelated: (String) -> Unit,
    onProbeSizes: (List<DownloadOption>) -> Unit,
    onDownload: (DownloadOption) -> Unit,
    onRefresh: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val options = remember(detail.url, detail.video) { detail.sourceOptions() }
    var selectedIndex by remember(detail.url) { mutableStateOf(0) }
    val safeIndex = if (options.isEmpty()) 0 else selectedIndex.coerceIn(0, options.lastIndex)
    val source = options.getOrNull(safeIndex)?.url
    val downloadOptions = remember(detail.url, detail.video, detail.downloads, detail.quality) {
        detail.downloadOptions()
    }
    var showDownloads by remember { mutableStateOf(false) }
    var lastRefreshSource by remember { mutableStateOf<String?>(null) }
    val sourceExpired = source != null && isSignedUrlExpired(source)

    // Signed URL is past its 3h window: refetch the detail once for this URL
    // and swap in the fresh source (the player keeps its position).
    LaunchedEffect(source, sourceExpired) {
        if (source != null && sourceExpired && lastRefreshSource != source) {
            lastRefreshSource = source
            onRefresh()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item {
            VideoPlayer(
                source = if (sourceExpired) null else source,
                onExpired = onRefresh,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
            )
        }

        item {
            if (options.isEmpty()) {
                Text(
                    text = "Tidak ada sumber video",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(12.dp),
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Resolusi",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    options.forEachIndexed { index, option ->
                        FilterChip(
                            selected = index == safeIndex,
                            onClick = { selectedIndex = index },
                            label = { Text(option.label) },
                        )
                    }
                }
            }
        }

        item {
            Column(modifier = Modifier.padding(horizontal = 12.dp)) {
                Text(
                    text = detail.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))

                val chips = buildList {
                    detail.duration?.takeIf { it.isNotBlank() }?.let { add(it) }
                    detail.quality?.takeIf { it.isNotBlank() }?.let { add(it) }
                    formatViews(detail.views).takeIf { it.isNotBlank() }?.let { add("$it views") }
                    formatRating(detail.rating).takeIf { it.isNotBlank() }?.let { add("★ $it") }
                    detail.votes?.let { if (it.up + it.down > 0) add("${it.up} / ${it.down}") }
                    (detail.uploaderName ?: detail.uploader)?.takeIf { it.isNotBlank() }?.let { add("by $it") }
                    detail.uploadDate?.take(10)?.takeIf { it.length == 10 }?.let { add(it) }
                    detail.categories.forEach { add(it) }
                    detail.tags.take(10).forEach { add("#$it") }
                }
                if (chips.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        chips.forEach { MetaChip(it) }
                    }
                }

                val description = detail.description?.trim().orEmpty()
                if (description.isNotBlank() && !description.equals(detail.title, ignoreCase = true)) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (detail.downloads.isNotEmpty() || downloadOptions.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { showDownloads = true },
                            enabled = downloadOptions.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Download")
                        }
                        if (!source.isNullOrBlank()) {
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(onClick = {
                                clipboard.setText(AnnotatedString(source))
                                toast(context, "Tautan disalin")
                            }) {
                                Text("Salin tautan")
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Pilih resolusi di dialog download. HLS hanya untuk streaming.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (detail.related.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "Related",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        items(detail.related) { item ->
            RelatedRow(
                item = item,
                isFavorite = item.url in favoriteUrls,
                onToggleFavorite = { onToggleFavorite(item.toFavorite()) },
                onClick = { onOpenRelated(item.url) },
            )
        }
    }

    if (showDownloads) {
        DownloadDialog(
            options = downloadOptions,
            sizes = downloadSizes,
            onProbe = onProbeSizes,
            onDismiss = { showDownloads = false },
            onPick = { option ->
                showDownloads = false
                onDownload(option)
            },
        )
    }
}

/** Resolution picker for downloads: one row per direct MP4 file, size probed via HEAD. */
@Composable
private fun DownloadDialog(
    options: List<DownloadOption>,
    sizes: Map<String, Long>,
    onProbe: (List<DownloadOption>) -> Unit,
    onDismiss: () -> Unit,
    onPick: (DownloadOption) -> Unit,
) {
    LaunchedEffect(options) { onProbe(options) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Download — pilih resolusi") },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPick(option) }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(option.label, fontWeight = FontWeight.SemiBold)
                            val size = sizes[option.url]
                            Text(
                                text = if (size != null) "MP4 · ${formatBytes(size)}" else "MP4 · ukuran dicek…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        },
    )
}

@Composable
private fun RelatedRow(
    item: RelatedItem,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(150.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (!item.image.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(item.image)
                        .crossfade(true)
                        .build(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (!item.duration.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.7f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = item.duration ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            val meta = listOfNotNull(
                formatViews(item.views).takeIf { it.isNotBlank() },
                formatRating(item.rating).takeIf { it.isNotBlank() }?.let { "★ $it" },
                (item.uploaderName ?: item.uploader)?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = if (isFavorite) "Hapus dari favorit" else "Tambah ke favorit",
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MetaChip(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
