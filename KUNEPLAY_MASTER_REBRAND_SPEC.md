# KUNEPLAY --- Master Rebrand & Development Specification

**Status:** Working master specification\
**Source project:** Euthopiar Android application\
**Target brand:** Kuneplay\
**Package / namespace:** `com.kuneplay.app`\
**Distribution:** Private APK through a private GitHub repository and
GitHub Actions\
**Primary language:** Bahasa Indonesia

> Dokumen ini menggabungkan instruksi awal `KUNEPLAY_REBRAND.md` dengan
> keputusan branding dan produk yang telah dikonfirmasi. Kerjakan
> bertahap. Jangan menganggap keputusan yang berstatus "belum
> ditentukan" sebagai izin untuk memilih sendiri.

------------------------------------------------------------------------

## 1. Prinsip kerja yang wajib diikuti

1.  Kerjakan **satu fase per giliran**. Selesaikan implementasi fase
    tersebut, jalankan build dan pemeriksaan yang relevan, laporkan file
    yang berubah serta hasil build, lalu tunggu instruksi berikutnya.
2.  Jangan mengubah, menghapus, atau merombak fitur dan struktur di luar
    ruang lingkup fase.
3.  **Pertahankan seluruh fitur asli Euthopiar** selama proses rebrand.
    Jangan menghapus atau mengubah perilaku fitur kecuali pengguna
    secara eksplisit meminta atau perubahan diperlukan untuk
    keamanan/kompatibilitas dan disetujui.
4.  Rebrand bukan redesign total. Pertahankan susunan dan perilaku UI
    Euthopiar dengan penyempurnaan visual seperlunya.
5.  Jangan menambahkan scraper, sumber video, atau integrasi konten
    tanpa dasar penggunaan dan izin/lisensi yang sesuai. Jangan
    mengarang URL, API key, endpoint, akun, maupun kredensial.
6.  Gunakan placeholder pada `.env.example` atau konfigurasi lokal untuk
    nilai yang belum tersedia. Jangan pernah menanam secret privat di
    APK atau repository.
7.  Pertahankan lisensi, atribusi, dan kredit pihak ketiga. Referensi
    `Euthopiar`, `sehgal`, atau `TheARC` boleh tetap ada bila memang
    diwajibkan sebagai kredit/lisensi.
8.  Jangan menimpa seluruh `MainActivity.kt` hanya untuk mengubah splash
    screen. Lakukan perubahan sekecil mungkin.
9.  Jangan mengklaim build berhasil sebelum benar-benar menjalankan
    build.
10. Jika ada konflik antara instruksi ini dan struktur nyata source
    code, periksa implementasi terlebih dahulu dan laporkan konflik
    sebelum melakukan perubahan destruktif.

## 2. Identitas merek Kuneplay

### 2.1 Nama dan posisi merek

-   Nama produk: **Kuneplay**
-   Brand lockup: **Kuneplay** dengan descriptor **STREAMING** di
    bawahnya.
-   Karakter: premium, minimalis, elegan, modern, dan tetap ramah.
-   Produk: platform hiburan untuk film, serial/TV, anime, dan donghua,
    dengan Kai dan Yura sebagai duo AI assistant yang dikembangkan
    bertahap.
-   Bahasa awal: Bahasa Indonesia. Bahasa lain tidak ditampilkan sebagai
    pilihan untuk saat ini, tetapi file terjemahan yang sudah ada jangan
    dihapus dan arsitektur tetap memungkinkan penambahan bahasa kelak.
-   Mode tampilan: **dark mode saja**, tidak mengikuti mode terang/gelap
    sistem Android. Jangan membuat light mode.

### 2.2 Slogan

Kuneplay **tidak memakai slogan**. Jangan menambahkan slogan di splash,
onboarding, halaman Tentang, atau tempat lain.

### 2.3 Logo dan aset resmi

Pengguna telah memberikan aset logo, ikon, dan animasi pembuka. Aset
tersebut adalah sumber resmi dan harus dipertahankan.

Ketentuan wajib: - Pertahankan monogram **K** sesuai bentuk asli. -
Monogram K **harus putih**. Jangan recolor menjadi emas, ungu, atau
warna lain. - Pertahankan wordmark **Kuneplay**. - Pertahankan tulisan
**STREAMING** di bawah wordmark. - Pertahankan komposisi, proporsi, dan
karakter tipografi dari artwork asli. - Versi utama menggunakan monogram
putih pada latar hitam. - Jangan membuat ulang logo dengan AI,
menggambar ulang, mengganti font secara sembarang, mengubah geometri,
memberi efek yang mengubah bentuk, atau mengganti animasi tanpa
persetujuan pengguna. - Variasi teknis ukuran, resolusi, density,
format, atau safe area diperbolehkan selama desain dan warna monogram
tidak berubah. - Gunakan ikon monogram K untuk launcher/app icon sesuai
aset yang diberikan. - Simbol aplikasi ditampilkan kecil hanya pada
lokasi yang memang diperlukan seperti header beranda, onboarding, dan
halaman Tentang; jangan menambahkan logo besar berulang-ulang di seluruh
UI. - Pertahankan animasi splash yang diberikan. 

Semua aset ada di `KUNEPLAY_ASSETS.zip`. Gunakan file ini, jangan membuat pengganti:

| Path di dalam zip | Kegunaan |
|---|---|
| `logo/kuneplay_logo_lengkap.png` | Logo, wordmark, dan STREAMING |
| `logo/kuneplay_ikon.png` | Monogram K |
| `logo/kuneplay_splash.mp4` | Animasi splash asli (1080x1920, 60fps) |
| `maskot/Yura.png`, `maskot/Kai.png` | Maskot, PNG transparan |
| `kode/app/` | Ikon launcher siap pakai, `KuneplaySplash.kt`, layout, video splash, nama aplikasi, warna latar |

Catatan pemasangan `kode/app/`: isinya masih memakai paket `com.euthopiar`, jadi sesuaikan `package` dan `import` ke `com.kuneplay.app`. Gabungkan hanya perubahan yang perlu pada `MainActivity.kt`, `strings.xml`, dan `colors.xml`; jangan menimpa seluruh file bila proyek sudah berubah.

### 2.4 Sistem visual aplikasi

-   Pertahankan basis visual minimalis Euthopiar dengan sentuhan liquid
    glass yang halus.
-   **Ikuti palet asli Euthopiar.** Jangan mengganti nilai warna di
    `ui/theme` (`Color.kt`, `Theme.kt`, token glass).
    -   Background: `#0B0B0F` (mode AMOLED, bawaan aktif: `#000000`)
    -   Surface: `#14141A`, `#1C1C24`, `#26262F`
    -   Accent: `#E50914`
    -   Emas `#D4AF37`: hanya di tempat yang sudah memakainya
    -   Teks: `#FFFFFF`, `#B3B3BD`, `#8A8A96`
-   Pertahankan opsi AMOLED, blur, gaya glass (bawaan Liquid), dan aksen
    dinamis yang sudah ada.
-   Logo utama tetap hitam-putih.
-   Hindari penggunaan warna aksen berlebihan, glow kuat, gradient
    ramai, dan ornamen yang mengurangi kesan premium.
-   Animasi harus halus, ringan, dan tidak mengganggu playback atau
    performa.
-   Tipografi: sans-serif modern, mudah dibaca, hierarki jelas.
    Pertahankan wordmark sebagai aset gambar/vector resmi, bukan teks
    yang dibuat ulang secara asal.

## 3. Keputusan produk yang sudah dikonfirmasi

### 3.1 Fitur asli

-   Semua fitur asli Euthopiar dipertahankan.
-   Jangan menghapus fitur yang tidak disebutkan dalam fase tertentu.
-   Fitur lama yang bergantung pada server pihak ketiga boleh
    dinonaktifkan secara aman bila endpoint/credential tidak tersedia,
    tetapi jangan menghapus implementasinya.
-   Fitur yang tidak kompatibel harus dilaporkan beserta alasan dan
    alternatif sebelum perubahan.

### 3.2 Home dan navigasi

-   Pertahankan layout beranda Euthopiar, dengan penyempurnaan kecil.
-   Jangan merancang ulang navigasi tanpa persetujuan.
-   Pertahankan fungsi pencarian, detail konten, library, player,
    download, dan seluruh alur lama yang memang tersedia.
-   Bahasa UI utama Indonesia.

### 3.3 Onboarding

-   Buat onboarding interaktif yang memperkenalkan Kuneplay, jenis
    konten, Kai dan Yura, serta pilihan login.
-   Gunakan logo resmi.
-   Gunakan gambar Kai/Yura dari `maskot/`.

### 3.4 Profil, watchlist, playlist, dan pengaturan

-   Profil memuat avatar, informasi akun, statistik dasar, streak,
    aktivitas, preferensi, dan pengaturan akun.
-   Pilihan avatar: avatar bawaan, unggah foto, Kai, atau Yura.
-   Statistik yang diminta: total waktu menonton serta jumlah film dan
    episode. Jangan menambahkan dashboard statistik kompleks yang tidak
    diminta.
-   Pertahankan watchlist dan playlist yang sudah ada; tingkatkan
    kemudahan pengelolaan.
-   Playlist mendukung buat, edit, hapus, pengelompokan konten, dan
    sinkronisasi akun jika layanan tersedia. Tindakan penghapusan harus
    meminta konfirmasi.
-   Susun kategori Settings tanpa menghapus opsi lama: akun/profil,
    tampilan, playback, download, notifikasi, Kai & Yura Assistant,
    privasi, bahasa, storage/cache, dan Tentang.

### 3.5 Notifikasi

Dukungan kategori notifikasi yang diinginkan: 1. Notifikasi sistem:
download selesai, error, dan informasi aplikasi. 2. Streak: pengingat,
pencapaian, dan milestone. 3. Pembaruan konten/episode bila sumber data
mendukung. 4. Rekomendasi berdasarkan preferensi/riwayat. 5. Sapaan atau
informasi kontekstual dari Kai/Yura. 6. Informasi akun.

Ketentuan: - Pengguna dapat mengaktifkan/menonaktifkan setiap
kategori. - Hindari notifikasi berulang atau berlebihan. - Jangan kirim
pengingat streak bila target hari itu sudah tercapai. - Sediakan
pengaturan jadwal pengingat jika implementasinya memungkinkan. - Hormati
izin notifikasi Android. - FCM atau layanan push lain hanya digunakan
setelah konfigurasi dan kredensial resmi tersedia.

## 4. Kai & Yura Duo Assistant --- implementasi bertahap

### 4.1 Identitas dan perilaku

-   Kai: maskot laki-laki, tenang, logis, informatif.
-   Yura: maskot perempuan, ceria, ekspresif, ramah.
-   Kai dan Yura selalu hadir sebagai **satu duo assistant**, bukan dua
    assistant terpisah.
-   Satu AI brain dengan dua persona/karakter komunikasi.
-   Peran dapat bergantian sesuai konteks:
    -   Kai cenderung memimpin penjelasan teknis dan navigasi.
    -   Yura cenderung memimpin rekomendasi, sapaan, dan percakapan
        santai.
    -   Keduanya boleh saling menanggapi, tetapi tidak harus berbicara
        pada setiap giliran.
-   Assistant bersifat opsional dan dipanggil oleh pengguna. Jangan
    otomatis membuka panel assistant tanpa tindakan pengguna.
-   Floating entry point dapat digunakan sebagai rancangan awal, tetapi
    penempatan final mengikuti evaluasi UI dan tidak boleh mengganggu
    navigasi/player.

### 4.2 Tampilan dan interaksi

-   Panel mendukung mode mini dan full-screen.
-   Animasi/ekspresi mendukung idle, listening, thinking, dan talking
    sesuai aset yang tersedia.
-   Kai dan Yura memiliki suara berbeda jika voice engine yang dipilih
    mendukungnya.
-   Pengguna dapat mengatur suara melalui Settings.
-   Mendukung text-to-speech (TTS) dan speech-to-text (STT); izin
    mikrofon diminta saat fitur suara digunakan.
-   Jangan menggunakan aset placeholder atau mengganti desain maskot
    sebelum gambar resmi diterima.
-   Desain maskot harus konsisten dengan aset yang disetujui; jangan
    mengubah wajah, kostum, proporsi, atau ekspresi antar aset tanpa
    arahan.

### 4.3 Kemampuan yang direncanakan

Implementasikan secara bertahap: 1. Sapaan dan percakapan dasar. 2.
Menjelaskan fitur dan membantu navigasi aplikasi. 3. Pencarian konten
berdasarkan judul, genre, aktor, tahun, atau suasana. 4. Rekomendasi
film, serial, anime, dan donghua berdasarkan katalog, preferensi,
watchlist, dan riwayat menonton. 5. Informasi konten populer bila
metadata tersedia. 6. Direct App Action untuk membuka
halaman/fitur/detail yang diminta secara jelas. 7. Konteks halaman aktif
dan aktivitas pengguna, sesuai izin. 8. Interaksi suara STT/TTS dan
pilihan suara.

Contoh tindakan: - "Buka watchlist" → navigasi ke halaman watchlist. -
"Buka pengaturan" → navigasi ke Settings. - "Cari Solo Leveling" →
lakukan pencarian judul. - "Buka detail \[judul\]" → buka detail hanya
bila hasilnya cukup pasti.

Keamanan tindakan: - Gunakan action router/allowlist yang eksplisit. -
Validasi hak akses dan status akun sebelum menjalankan tindakan. -
Navigasi aman dapat dilakukan langsung. - Perubahan data yang sensitif
(misalnya menghapus data, menghapus playlist, logout, atau mengubah
pengaturan penting) harus meminta konfirmasi. - Jangan pernah membiarkan
model menjalankan kode arbitrer atau memanggil endpoint bebas.

### 4.4 Offline, riwayat, dan privasi

-   Saat offline, assistant tetap dapat membantu navigasi lokal dan
    menjawab informasi fitur yang tersimpan di aplikasi.
-   Fitur AI online dan rekomendasi yang membutuhkan server tidak
    tersedia saat offline; tampilkan penjelasan yang ramah.
-   Riwayat percakapan disimpan lokal secara default.
-   Sediakan pengaturan penyimpanan otomatis, masa retensi, hapus
    percakapan individual, dan hapus seluruh riwayat.
-   Jangan sinkronkan riwayat percakapan ke cloud kecuali pengguna
    menyetujuinya kelak.
-   Provider AI dapat dikonfigurasi/diganti; provider awal belum
    ditentukan.
-   Jangan memilih Gemini/OpenAI atau voice provider secara permanen
    tanpa keputusan pengguna.
-   Secret provider disimpan di backend/VPS, bukan APK.

### 4.5 Prioritas implementasi

Fitur Kai/Yura masuk master plan, tetapi **implementasinya bertahap**.
Jangan membangun semua fitur assistant sekaligus. Mulai dari fondasi UI
duo dan interaksi dasar, lalu lanjutkan ke AI gateway, rekomendasi, App
Action, TTS/STT, dan personalisasi pada fase terpisah.

## 5. Login, akun, dan mode tamu

-   Metode akun: Google, email/password melalui Supabase Auth, dan
    Guest.
-   Sediakan daftar, masuk, keluar, dan lupa password.
-   Guest menggunakan penyimpanan lokal saja.
-   Guest hanya boleh melihat beranda, pencarian, dan detail konten.
-   Guest tidak boleh memutar video atau trailer, mengunduh, atau
    mengubah watchlist, playlist, profil, pengaturan, maupun plugin.
-   Pembatasan harus diterapkan pada UI, ViewModel/domain/repository,
    dan deep link, bukan hanya menyembunyikan tombol.
-   Jangan otomatis menggabungkan data guest ke akun terdaftar kecuali
    alur merge dirancang dan disetujui.
-   Profil terdaftar: Supabase sebagai sumber data utama dan local cache
    untuk pengalaman aplikasi.
-   Terapkan Supabase RLS, validasi sesi, serta pengelolaan
    perangkat/sesi.
-   Project Supabase sudah dimiliki pengguna; jangan membuat project
    baru atau mengarang kredensial.

## 6. Streak menonton

-   Satu hari dihitung jika pengguna menonton minimal **5 menit total**
    pada satu tanggal kalender lokal.
-   Durasi dapat terakumulasi dari beberapa sesi pada hari yang sama.
-   Hitung film, serial/drama, anime, dan donghua yang diputar melalui
    player Kuneplay.
-   Trailer tidak dihitung.
-   Hanya waktu playback aktual yang valid yang dihitung. Waktu pause
    tidak dihitung; jangan mengandalkan posisi seek atau durasi yang
    diminta.
-   Hindari double-counting.
-   Hari berurutan menambah current streak. Jika satu hari terlewat,
    current streak kembali ke 0. Longest streak tetap disimpan.
-   Guest tidak memiliki streak.
-   Ikon api di header menyala jika target hari ini sudah tercapai.
-   Profil menampilkan current streak dan longest streak.
-   Catat secara local-first saat online maupun offline; sinkronkan
    ketika koneksi tersedia.
-   Tandai event terkirim hanya setelah Supabase menerima/menyetujui
    event.
-   Gabungkan event berdasarkan tanggal menonton antar perangkat dan
    buat sinkronisasi idempotent.
-   Tolak tanggal masa depan dan terapkan validasi yang wajar terhadap
    manipulasi jam/timezone.
-   Definisi tanggal lokal dan kebijakan perubahan timezone perlu
    dipastikan dalam implementasi; jangan mengasumsikan aturan yang
    belum ditentukan.

## 7. Backend, Supabase, dan VPS

### 7.1 Pembagian tanggung jawab

-   Supabase tetap menjadi layanan autentikasi dan database utama.
-   VPS yang sudah dimiliki pengguna dimasukkan ke arsitektur resmi
    Kuneplay, tetapi **implementasi VPS ditunda** sampai fase rebrand
    utama selesai.
-   VPS direncanakan untuk:
    -   Kuneplay Backend API;
    -   AI Gateway/orchestrator Kai & Yura;
    -   background worker;
    -   layanan notifikasi atau tugas terjadwal;
    -   pengelolaan secret server-side.
-   VPS bukan pengganti Supabase.
-   Jangan menyimpan file video streaming di VPS sebagai bagian dari
    rencana ini.
-   Jangan menggunakan VPS untuk scraping atau menyediakan sumber video
    tanpa izin/lisensi.
-   APK tetap dibangun melalui GitHub Actions.

-   Domain yang direncanakan: `kuneplay.my.id` (akses HTTPS).

### 7.2 Detail yang belum diputuskan

Jangan mengunci pilihan berikut tanpa konfirmasi: - paket VPS final; -
penyedia dan versi OS; - framework/backend language; -
Docker/Compose atau metode deployment; - AI provider dan model; -
voice/TTS/STT provider; - layanan push notification.

Paket VPS yang pernah dibandingkan adalah opsi 1 vCPU/2 GB/20 GB, 2
vCPU/2 GB/20 GB, dan 2 vCPU/4 GB/15 GB. Opsi 2 vCPU/4 GB/15 GB pernah
direkomendasikan, tetapi belum dikonfirmasi sebagai paket yang
dibeli/dipilih.

## 8. Integrasi lama dan pemutusan endpoint pembuat asli

Ganti endpoint/konfigurasi lama dengan nilai milik pengguna dari `.env`
atau backend. Jika kosong, fitur terkait dinonaktifkan dengan aman tanpa
crash. Jangan menghapus kode fitur.

Endpoint/referensi lama yang harus diaudit: -
`euthopiar-gifts.sehgalvansh716.workers.dev` -
`euthopiar-vault.sehgalvansh716.workers.dev` -
`thearcreactorguy.github.io/Euthopiar` -
`thearcreactorguy.github.io/Euthopiar-Catalogs` termasuk alur login
Trakt - `raw.githubusercontent.com/TheARCreactorGUY/Plugins` --- jangan
jadikan plugin bawaan. - `AppUpdateManager` --- matikan pemeriksaan
update otomatis karena repository privat. - Parameter `agent=Euthopiar`
pada API pihak ketiga perlu ditinjau dan diganti bila relevan.

Jangan menanam GitHub token dalam APK. Jangan mengarang endpoint
pengganti.

## 9. Donasi dan tautan lama

-   Sembunyikan dialog donasi, gift, dan banner melalui satu feature
    flag/configuration flag.
-   Jangan menghapus implementasi kecuali pengguna meminta.
-   Sembunyikan tautan Ko-fi, Buy Me a Coffee, GitHub Sponsors,
    Telegram, dan laporan bug lama yang tidak lagi digunakan.

## 10. API key dan konfigurasi

Siapkan `.env.example` beserta panduan pengisian untuk: - TMDB; -
SubDL; - Trakt; - Simkl; - Supabase; - Google Web Client ID; - Gemini
(hanya jika kelak dipilih); - release keystore.

Ketentuan: - Bedakan public/client key dengan secret server-side. - API
key yang harus rahasia ditempatkan di backend/VPS atau GitHub Secrets. -
Client-side key yang memang harus ada di APK harus dibatasi sesuai
kemampuan provider. - Jangan commit `.env`, token, password, keystore,
atau credential. - Bila nilai belum ada, gunakan placeholder yang jelas
dan jelaskan cara mendapatkannya.

## 11. Maskot Kai dan Yura

-   Aset Kai dan Yura tersedia di `maskot/`. Ekspresi tambahan belum ada; jangan membuatnya sendiri.
-   Gunakan aset untuk onboarding, assistant, pilihan avatar, empty
    state, dan error state yang relevan.
-   Pertahankan konsistensi karakter dan jangan mengubah desain maskot
    secara sepihak.
-   Duo assistant harus tampil sebagai satu pengalaman terpadu.

## 12. Performa, kualitas, dan penanganan error

-   Seimbangkan performa dan animasi; jangan mengorbankan playback.
-   Gunakan lifecycle-aware components dan hindari pekerjaan berat di
    main thread.
-   Sediakan pengaturan kualitas gambar/konten, data saver, cache, dan
    pengelolaan storage yang lebih lengkap.
-   Terapkan cache dengan batas dan kebijakan yang jelas.
-   Error harus ramah pengguna, memiliki tombol coba lagi bila relevan,
    dan dapat dibantu Kai/Yura jika assistant tersedia.
-   Jangan tampilkan stack trace, secret, token, atau detail internal
    kepada pengguna.
-   Pastikan aplikasi tetap stabil ketika API key opsional kosong atau
    jaringan offline.

## 13. GitHub Actions dan distribusi APK

-   Buat `.github/workflows/build-apk.yml`.
-   Gunakan JDK 17 sesuai kebutuhan proyek.
-   `debug.keystore` tidak ada di proyek. Pada fase 1, sesuaikan `signingConfig`
    debug agar build berjalan tanpa file tersebut.
-   Build APK release dan unggah sebagai workflow artifact.
-   Keystore release (Base64), password, dan API key diambil dari GitHub
    Secrets.
-   Jangan pernah commit keystore, password, token, atau `.env`.
-   Dokumentasikan daftar GitHub Secrets yang perlu diisi dan cara
    mendaftarkan SHA-1 keystore untuk Google Sign-In.
-   Repository tetap private dan distribusi melalui APK pribadi, bukan
    Play Store untuk saat ini.

## 14. Rencana fase implementasi

Satu fase dikerjakan per giliran. Urutan dapat disesuaikan hanya jika
ada ketergantungan teknis yang terbukti; laporkan alasannya.

1.  **Audit source dan baseline build** --- petakan modul, fitur,
    package, endpoint, dan kondisi build sebelum perubahan.
2.  **Package dan identitas aplikasi** --- migrasi `com.euthopiar` ke
    `com.kuneplay.app`, namespace, manifest, tests, ProGuard, Gradle,
    Room schemas, dan project name.
3.  **Brand assets dan tema** --- integrasikan logo, ikon, splash
    animation, wordmark/STREAMING, dark theme, dan warna asli Euthopiar tanpa
    redesign total.
4.  **Bahasa dan UI copy** --- Bahasa Indonesia sebagai default dan
    satu-satunya pilihan saat ini; pertahankan file bahasa lain.
5.  **Audit dan isolasi endpoint lama** --- konfigurasi `.env`, feature
    flags, pemutusan endpoint lama yang tidak dipakai, tanpa menghapus
    fitur.
6.  **Donasi dan tautan lama** --- sembunyikan melalui flag.
7.  **Supabase dan konfigurasi API** --- siapkan konfigurasi, RLS,
    session validation, dan secret handling.
8.  **Login dan Guest** --- Google, email/password, guest, gate akses di
    seluruh lapisan, deep link.
9.  **Streak** --- pencatatan playback aktual, local-first, sinkronisasi
    idempotent, UI header/profil.
10. **Profil, watchlist, playlist, dan Settings** --- pertahankan fitur
    lama dan tingkatkan pengelolaan.
11. **Onboarding dan notifikasi** --- onboarding interaktif, kategori
    notifikasi, izin Android, dan kontrol pengguna.
12. **Kai & Yura tahap dasar** --- fondasi UI duo, panel
    mini/full-screen, ekspresi dari aset resmi, percakapan dasar.
13. **VPS deployment** --- dilakukan setelah rebrand utama;
    implementasikan hanya setelah detail provider/domain/stack
    dikonfirmasi.
14. **Kai & Yura tahap lanjutan** --- AI Gateway, konteks, rekomendasi,
    App Action, privasi riwayat, TTS/STT.
15. **Performa, keamanan, dan QA** --- regression test seluruh fitur
    asli, offline, empty config, akses guest, dan error states.
16. **GitHub Actions dan distribusi** --- build release, artifact,
    secrets, dokumentasi APK pribadi.

## 15. Pemeriksaan akhir / acceptance criteria

-   [ ] Semua fitur asli Euthopiar tetap tersedia dan berfungsi, kecuali
    perubahan yang secara eksplisit disetujui.
-   [ ] Package/namespace menjadi `com.kuneplay.app`.
-   [ ] Pencarian `euthopiar`, `sehgal`, dan `TheARC` hanya menyisakan
    referensi yang memang diperlukan untuk lisensi/kredit atau
    dokumentasi migrasi.
-   [ ] Logo K, wordmark Kuneplay, dan tulisan STREAMING sesuai aset
    resmi.
-   [ ] Monogram K tetap putih; tidak ada recolor.
-   [ ] Splash menggunakan animasi/aset resmi dan tidak menampilkan
    slogan.
-   [ ] UI dark mode saja dan Bahasa Indonesia sebagai pilihan awal.
-   [ ] Login Google/email/Guest berfungsi sesuai batas akses.
-   [ ] Guest tidak dapat memutar video/trailer, mengunduh, atau
    mengubah data terproteksi.
-   [ ] Streak menghitung minimal 5 menit playback aktual per hari,
    tidak menghitung trailer/pause, dan tidak double-count.
-   [ ] Watchlist, playlist, profil, player, download, library, dan
    navigasi lama lolos regression test.
-   [ ] Fitur yang memerlukan konfigurasi opsional tidak menyebabkan
    crash saat nilai kosong.
-   [ ] Tidak ada secret/token/keystore di APK atau repository.
-   [ ] Build debug dan release berhasil.
-   [ ] GitHub Actions menghasilkan APK artifact.
-   [ ] Semua file yang berubah dan hasil pengujian dilaporkan setelah
    setiap fase.

------------------------------------------------------------------------

## 16. Format laporan setiap fase

Setelah menyelesaikan satu fase, laporkan: 1. Tujuan fase dan pekerjaan
yang dilakukan. 2. Daftar file yang dibuat/diubah/dihapus. 3. Fitur lama
yang diuji untuk memastikan tidak rusak. 4. Perintah build/test yang
dijalankan dan hasil sebenarnya. 5. Konfigurasi atau credential yang
masih dibutuhkan pengguna. 6. Risiko, batasan, dan pekerjaan yang belum
selesai.

Setelah laporan, **berhenti dan tunggu instruksi pengguna** sebelum
memulai fase berikutnya.
