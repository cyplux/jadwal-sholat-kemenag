# Widget Jadwal Sholat Android (Kemenag RI)

Aplikasi & Home Screen Widget Android native untuk menampilkan jadwal sholat resmi dari **SIHAT Bimas Islam Kemenag RI** langsung tanpa perlu hosting `api.php` sendiri.

## Fitur

- **Home Screen Widget 2×4** yang menampilkan 8 waktu sholat hari ini (Imsak, Subuh, Terbit, Dhuha, Dzuhur, Ashar, Maghrib, Isya) dengan sorotan otomatis pada sholat wajib berikutnya.
- **Tampilan Adaptif Light & Dark Mode** mengikuti tema HP Android.
- **Data Langsung dari SIHAT Kemenag RI** dengan cache lokal:
  - Daftar provinsi & kabupaten/kota disimpan 7 hari.
  - Jadwal bulanan disimpan 30 hari (tetap berjalan saat offline dan tidak membebani server Kemenag).
- **Dukungan 38 Provinsi & Semua Kab/Kota** beserta zona waktu otomatis (**WIB / WITA / WIT**).
- **Deteksi Lokasi Otomatis (Opsional)** menggunakan koordinat kasar + OpenStreetMap Nominatim (tanpa ketergantungan Google Play Services).
- **Satu Ketukan Pasang Widget** ke Home Screen (Android 8.0+).

## Cara Build APK Sendiri

Pastikan JDK 17+ dan Android SDK (API 35) terpasang, lalu jalankan di folder `android-widget/`:

```bash
gradle assembleDebug
```

File APK hasil build berada di:
`android-widget/app/build/outputs/apk/debug/app-debug.apk`

## Cara Pasang di HP Android

1. Salin/unduh file `jadwal-sholat-kemenag.apk` ke HP Android.
2. Buka file APK dan izinkan pemasangan dari sumber tidak dikenal (*Install unknown apps*) jika diminta.
3. Buka aplikasi **Jadwal Sholat Kemenag**, pilih Provinsi & Kabupaten/Kota (atau tekan **Deteksi Lokasi**), lalu tekan **Simpan & Muat**.
4. Tekan tombol **Pasang Widget ke Layar Utama (Home Screen)**, atau tekan lama di layar utama HP → **Widget** → **Jadwal Sholat Kemenag**.
