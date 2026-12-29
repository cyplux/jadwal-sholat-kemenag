# Widget Jadwal Sholat Android (Kemenag RI)

Aplikasi & Home Screen Widget Android native bergaya **minimalis** untuk menampilkan jadwal sholat resmi dari **SIHAT Bimas Islam Kemenag RI** langsung tanpa perlu hosting `api.php` sendiri.

## Fitur

- **Home Screen Widget Minimalis 4×2** — menampilkan 5 waktu sholat wajib (Subuh, Dzuhur, Ashar, Maghrib, Isya) dengan sorotan lembut pada sholat berikutnya, nama kota ringkas di kiri bawah, dan **Tanggal Hijriah** (Umm al-Qura) di kanan bawah.
- **5 Pilihan Tema Widget** (dengan live preview langsung di aplikasi):
  1. **Senja Islami** — ilustrasi senja hangat & siluet masjid
  2. **Malam Islami** — langit malam & bulan sabit emas
  3. **Zamrud Islami** — nuansa zamrud & kubah masjid
  4. **Minimalis Dark** — kartu gelap matte bersih
  5. **Minimalis Light** — kartu terang bersih
- **Mode Aplikasi Terang / Gelap / Otomatis** — tombol cepat untuk mengganti tampilan aplikasi ke Light atau Dark mode.
- **Data Langsung dari SIHAT Kemenag RI** dengan cache lokal:
  - Daftar provinsi & kabupaten/kota disimpan 7 hari.
  - Jadwal bulanan disimpan 30 hari (tetap berjalan saat offline dan tidak membebani server Kemenag).
- **Dukungan 38 Provinsi & Semua Kab/Kota** beserta zona waktu otomatis (**WIB / WITA / WIT**).
- **Deteksi Lokasi Otomatis (Opsional)** menggunakan koordinat kasar + OpenStreetMap Nominatim (tanpa ketergantungan Google Play Services).

## Cara Build APK Sendiri

Pastikan JDK 17+ dan Android SDK (API 35) terpasang, lalu jalankan di folder `android-widget/`:

```bash
gradle assembleDebug
```

File APK hasil build berada di:
`android-widget/app/build/outputs/apk/debug/app-debug.apk`
