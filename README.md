# RX Player — Android video player

Aplikasi video player native (Kotlin + Jetpack Compose + Media3 ExoPlayer) untuk katalog video lewat API JSON.

## Fitur

- **Home** — kosong saat pertama buka sampai ada riwayat atau favorit. Setelah itu home terisi otomatis dengan feed rekomendasi gaya YouTube yang dihitung lokal:
  - **Seeds** dari riwayat + simpanan: kata kunci search (frekuensi + recency), judul & tag video yang ditonton, token judul, dan item favorit (judul + uploader).
  - **Kandidat** = hasil endpoint search untuk tiap seed, digabung dan dedupe per URL.
  - **Ranking** = popularitas (views, rating, kualitas 4K/1080p/720p) + kecocokan seed + afinitas riwayat/favorit (uploader sama, overlap token judul, dibobot recency dan watch count); item favorit dinaikkan, video yang sudah ditonton diturunkan skornya.
  - Feed teratas (maks 40) disimpan ke cache disk → buka app berikutnya langsung tampil dari cache, lalu di-rebuild di belakang saat riwayat atau favorit berubah.
- **Search** — endpoint search per halaman, grid 2 kolom, infinite scroll (`hasNext`), kata kunci otomatis dicatat ke riwayat.
- **Detail + Player** — endpoint detail per URL video:
  - Player Media3 ExoPlayer (MP4 + HLS) 16:9 di atas, dengan controller.
  - **Pilihan resolusi** di bawah player: chip `HLS`, `High · <quality>`, `Low` — dibentuk dari `video.hls/high/low`, duplikat URL dibuang; ganti resolusi mempertahankan posisi playback.
  - **URL bertanda tangan kedaluwarsa ~3 jam** (`secure=<sig>,<epoch>`): detail yang di-cache tidak pernah dipakai kalau epoch-nya lewat — cache dilewati, detail di-refetch; kalau URL yang sedang diputar ternyata kadaluarsa (dicek sebelum play) atau CDN balas 403/401, detail otomatis di-fetch ulang dan playback lanjut dari posisi terakhir.
  - **Download dengan pilihan resolusi** — tombol `Download` membuka dialog berisi opsi MP4 dari `downloads` (label dari API + ukuran file via HEAD), HLS/m3u8 tidak ditawarkan karena playlist bukan file video; file diunduh lewat system DownloadManager ke `Download/RX Player/` dengan notifikasi progres. Kalau URL opsi sudah kadaluarsa, detail di-refresh dulu sebelum enqueue. Tombol `Salin tautan` menyalin URL sumber terpilih.
  - **Related** di bawah player: list kartu (thumbnail 16:9, durasi, judul, views, rating, uploader) dengan tombol favorit; klik membuka detail video tersebut.
  - Meta chip (durasi, kualitas, views, rating, votes, uploader, tanggal, kategori, tag), deskripsi.
- **Preview video** — tombol play di pojok kiri bawah kartu memutar `preview` (MP4) fullscreen (muted, loop). Klip di-cache lokal di `cacheDir/preview_cache` (LRU 200 MB) dan di-prefetch diam-diam saat kartu muncul, jadi buka ulang tidak load lagi dari CDN.
- **Favorit** — tombol hati di setiap kartu dan di top bar detail; layar Favorit via ikon hati di top bar Home. Disimpan lokal (SharedPreferences JSON), offline dan lintas restart.
- **Session lokal / cache**:
  - API JSON (search per query+page, detail per URL, feed home) → `filesDir/rx_cache/*.json`, stale-while-revalidate.
  - Thumbnail → Coil memory cache 25% heap + disk cache 128 MB (`cacheDir/image_cache`).
  - Preview MP4 → `cacheDir/preview_cache`.
  - Riwayat search + tonton → `SharedPreferences` `rx_history`.
  - Favorit → `SharedPreferences` `rx_favorites`.
- **Pengaturan** — base URL API bisa diganti (default diisi saat build).

## Konfigurasi endpoint

Host dan path API tidak ada di source. Nilainya di-inject saat build lewat environment variable (di GitHub Actions dibaca dari repository secrets):

| Secret | Isi |
| --- | --- |
| `RX_API_BASE` | base URL API, mis. `https://host.example` |
| `RX_SEARCH_PATH` | path endpoint search, mis. `/api/v1/search` |
| `RX_DETAIL_PATH` | path endpoint detail, mis. `/api/v1/detail` |

Build lokal tanpa env memakai placeholder `https://example.invalid`; base URL tetap bisa diubah dari dialog Pengaturan di app.

## Build (GitHub Actions)

Workflow: `.github/workflows/android.yml`

- Trigger: push ke `main`, pull request, manual `workflow_dispatch`.
- Runner: `ubuntu-latest`, JDK 17 (temurin), Gradle 8.9, Android SDK platform 35.
- Output:
  - Artifact `rx-player-debug-apk` di tab Actions.
  - Release `latest` → asset `rx-player-debug.apk`:
    `https://github.com/alfamanz/rx-player/releases/latest`

## Stack

- Kotlin 2.0.21, AGP 8.7.3, compileSdk/targetSdk 35, minSdk 24, package `com.salz.rxplayer`
- Jetpack Compose (BOM 2024.12.01, Material 3), Navigation Compose 2.8.5
- Media3 ExoPlayer 1.5.1 (`media3-exoplayer`, `media3-exoplayer-hls`, `media3-ui`)
- OkHttp 4.12.0 + kotlinx.serialization 1.7.3
- Coil 2.7.0
