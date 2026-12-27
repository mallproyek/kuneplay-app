# Laporan Fase 10 Kuneplay

*Ringkasan penyempurnaan Fase 10: peningkatan Profil (statistik per profil aktif), avatar baru 15, watchlist & playlist, penataan Settings tanpa menghapus opsi lama.*

---

## 1. Statistik Profil (Per-Active Profile)

- **Total waktu menonton**: dihitung dari buffer `profile_watch_activity` di Room + pending ticks, hanya profil aktif yang di-scope.
- **Jumlah film**: dihitung dari `playback_history` profil aktif dengan dedupe: `isCompleted = true && !isDeleted`, setiap `mediaId` dihitung sekali.
- **Jumlah episode**: dihitung dari `playback_history` profil aktif TV/ANIME dengan dedupe berdasarkan `(mediaId, seasonNumber, episodeNumber)`, hanya `isCompleted && !isDeleted`.
- **Streak**: tetap level akun (tidik gabung dengan `user_settings`), tidak disentuh repository per-profil ini.
- **Pemetaan data**: `profile_watch_activity` (per-profil detik), `playback_history` per-profil (film/episode), `user_playlists` per-profil, `user_settings` level akun.

## 2. Opsi A: Total Waktu Menonton dari Detik per Profil

- Setiap `recordPlaybackTick` disimpan sebagai detik per-profil di `profile_watch_activity`, terpisah dari streak akun.
- Buffer pending akumulasi di memori, flush ke Room tiap 30 detik (`FLUSH_INTERVAL_SECONDS=30`) atau saat pause/exit.
- Sinkronisasi ke Supabase non-fatal: `syncWithSupabase` merge max per `(userId, profileId, deviceId, activityDate)`, rows dinyatakan `isSynced=true` hanya setelah Supabase sukses.
- Guest mode merecord tidak (`isGuest` → stats 0, tidak menulis ke DB).
- Masukan `elapsedSeconds` diklamps 1..10 detik; tanggal masa depan diabaikan.

## 3. Halaman Profil & Settings

- Halaman Profil tetap gabungan dengan SettingsRootScreen; hanya ditambahkan kartu statistik di dalamnya.
- Tidak ada halaman Profil terpisah; navigasi tetap melalui `SettingsRootScreen` dengan rute `settings/profile`.
- `ProfileWatchStatsCard.kt` ditampilkan di `SettingsRootScreen` bersama kategori lain.

## 4. Playlist: Rename, Edit, Urutkan, Filter, Hapus

- **Tanpa folder/sub-kelompok**: playlist sederhana satu level saja.
- **Rename/judul edit**: validasi blank (>0 char), maksimal 40 karakter, pengganti `+` menjadi spasi, tolak duplikat case-insensitive, tolok sistem/unknown IDs. Menggunakan dialog ulang `CreatePlaylistDialog` mode rename.
- **Urutkan/reorder**: hanya item non-system, filter ALL, sort CUSTOM. Menu item Move up/down yang memindahkan item dan naikkan `clientUpdatedAtMs` untuk sinkronisasi. Persisted ke disk via `AtomicJsonStore`.
- **Hapus**: konfirmasi dialog, hapus playlist (system diasumsikan tetap, user-created bisa dihapus dengan menandai `isDeleted=true`). Item dihapus via overflow menu.
- **Filter**: chip All/Movies/Series/Unfinished/Completed (lokal), sort dropdown (Playlist order/Title/Year desc).
- **Sinkronisasi tetap berjalan**: perubahan playlist memicu `notifyPlaylistsChanged()` dan `scheduleSync()`.

## 5. Watchlist: Filter, Sort, Hapus Aman

- **Chip filter**: WATCHING dan TO_BE_WATCHED ditambahkan di tab Saved; urutan chip: ALL, WATCHLIST, TO_BE_WATCHED, WATCHING, COMPLETED, FAVORITES.
- **selectFilter(WATCHING)** → section tetap SAVED (mapping ke `LibrarySection.SAVED`).
- **selectFilter(TO_BE_WATCHED)** → section tetap SAVED.
- **Hapus aman**: `removeFromCurrentFilterWithUndo` dengan konfirmasi dan snackbar undo.
- **Undo**:melalui `requestRemoveFromCurrentFilterWithUndo` memulihkan item yang dihapus dari filter.

## 6. Avatar: 15 Avatar Baru

- **15 avatar baru** diekstrak ke `app/src/main/assets/profiles/`:
  - `asset_avatar_anime_1.webp` sampai `asset_avatar_anime_5.webp` (5 anime)
  - `asset_avatar_donghua_1.webp` sampai `asset_avatar_donghua_5.webp` (5 donghua)
  - `asset_avatar_film_1.webp` sampai `asset_avatar_film_5.webp` (5 film)
- **ID avatar**: `anime_1..5`, `donghua_1..5`, `film_1..5`.
- **Normalisasi typo**: `asset_avatat_donghua_5.webp` dinormalisasi menjadi `asset_avatar_donghua_5.webp`.
- **DEFAULT_AVATAR_ID**: `"anime_1"`; `DEFAULT_AVATAR_ASSET_PATH`: `"profiles/asset_avatar_anime_1.webp"`.
- **Profil default Cinema**: menggunakan `"film_1"`.
- **Kai/Yura**: hanya untuk asisten AI, bukan avatar profil pengguna.
- **Upload foto & avatar gift**: tetap ditinggali tanpa berubah.
- **8 file `default*.webp`` lama**: dihapus dari assets.

## 7. Penataan Settings (Master Spec 3.4)

- **Kategori urutan** di `SettingsRootScreen`:
  1. Akun & Profil (kartu akun, kartu statistik, streak, Google Cloud)
  2. Tampilan
  3. Pemutaran
  4. Unduhan
  5. Notifikasi
  6. Kai & Yura Assistant
  7. Privasi
  8. Bahasa
  9. Ekosistem & Plugin (hidden for Kids)
  10. Penyimpanan & Cache
  11. Tentang
- **Kategori Bahasa**: dipindah kembali ke posisi setelah Privasi.
- **Notifikasi & Kai/Yura Assistant**: kerangka untuk Fase 11/12, tidak dihapus opsi lama.
- Semua 110 key string baru ditambahkan ke 8 file `strings.xml` (default + 7 localized) karena `LocalizationIntegrityTest` memeriksa paritas key persis; rasio terjemahan native 94–99%.
- 2 key translatable hilang (`tmdb_logo_cd`, `tmdb_attribution_notice`) ditambahkan ke 6 locale (`values-id` dan default sudah ada, sisanya ditambahkan).
- 4 key `translatable="false"` di `values-tr/strings.xml` (`library_status_queued_pct`, `details_episode_downloading_pct`, `details_episode_paused_pct`, `details_resume_episode_pct`) sudah diperbaiki dari `%%%1$d` menjadi `%1$d%%`.
- `values-ar` `settings_privacy_row_sync_title` valid: "مزامنة الحساب اختيارية" = "Optional account sync".
- Semua file `strings.xml` 8 buah memiliki exact 1067 key translatable, tanpa missing/extra.

## 8. Migrasi Database & Supabase

- **Room v10**: tabel `profile_watch_activity`, index `(userId, profileId)`, `(userId, profileId, activityDate)`, `(userId, isSynced)`; trigger dan RLS 4 policy.
- **Migrasi 004**: file `supabase/migrations/004_profile_watch_activity.sql` dibuat (tabel, index, trigger, RLS policy, RPC `merge_profile_watch_activity_batch`, default avatar `'anime_1'`).
- **SUPABASE_SETUP.md**: diperbarui ke "Fase 7–10": 9 tabel, section 9 `profile_watch_activity`, RPC, verifikasi 9 tabel.
- **Supabase client/model**: `CloudProfileWatchActivityItem`, `SupabaseRestClient` push/pull `profile_watch_activity`, `SupabaseSyncManager` wrapper.

## 9. Test Validasi (New Tests)

- `ProfileWatchStatsRepositoryTest.kt`: pola Room in-memory + `FakeRemoteClient`, mencakup accumulate tick/flush 30s, stats per profil aktif, movies/episode dedupe, guest mode, future-date ignore, merge max per device, buffer clear on sign out.
- `PlaylistRepositoryIntegrityTest.kt`: test `testRenamePlaylistValidatesTitleDuplicatesAndSystemPlaylists` dan `testReorderPlaylistItemsMovesItemAndUpdatesTimestamp` dengan `AuthAccessGate.setAuthMode(AuthMode.AUTHENTICATED)`.
- `LibraryUndoRestorationTest.kt`: test `testSelectFilterWatchingAndToBeWatchedStayInSavedSection` untuk filter WATCHING/TO_BE_WATCHED tetap di section SAVED.
- `SettingsModelsAndSearchTest.kt`: validasi route unik master spec 3.4, kids visibility, search entries unik.
- `GiftExclusivityAndPreferencesTest.kt`: sudah diedit ke 15 preset avatar baru + test normalisasi/restore.

## 10. Catatan Penting

- **Build/test tidak bisa dijalankan** di environment ini (tidak ada Java/Android SDK/Gradle); verifikasi hanya statis. Jangan klaim build/test lulus.
- **SQL Supabase sudah dijalankan user** di atas; nama tabel/kolom klien harus persis `profile_watch_activity`.
- **Migrasi 004 sudah dijalankan user** di Supabase; file sudah ada di repo.
- **Working tree berisi perubahan Fase 10 lengkap** termasuk 2 file test baru; branch `main`, commit terakhir `a1b4e0e`.

---
*Laporan ini mencakup 6 poin utama master spec bagian 16 setelah menyelesaikan Fase 10.*