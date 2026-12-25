# Jadwal Sholat Resmi Kemenag RI — PHP + API JSON

Skrip PHP untuk mengambil **jadwal sholat resmi** dari Sistem Informasi Hisab Rukyat (SIHAT)
Bimas Islam Kementerian Agama RI ([bimasislam.kemenag.go.id/jadwal-sholat](https://bimasislam.kemenag.go.id/jadwal-sholat)),
lalu menyajikannya sebagai:

- **halaman demo** dengan pilihan provinsi, kabupaten/kota, dan tombol deteksi lokasi;
- **API JSON** yang bisa dipanggil web atau aplikasi lain;
- **widget** jadwal hari ini yang bisa ditempel di situs mana pun, dengan deteksi lokasi otomatis.

Mendukung 38 provinsi dan seluruh kabupaten/kota yang tersedia di SIHAT, dengan zona waktu WIB/WITA/WIT.

> **Catatan versi:** situs Bimas Islam diperbarui pada 2026, sehingga skrip lama
> `jadwalshalat.php` (2023) tidak lagi berfungsi dan sudah dihapus. Versi ini memakai API baru
> `/api/sihat/...` yang digunakan oleh halaman resmi tersebut.

---

## Isi folder `jadwal-sholat/`

| Berkas | Fungsi |
|---|---|
| `config.php` | Semua pengaturan: lokasi bawaan, lama cache, batas unduhan, CORS |
| `KemenagSihat.php` | Kelas inti: mengambil data dari SIHAT, menyimpan cache, menangani galat |
| `api.php` | Endpoint JSON publik |
| `tes.php` | Halaman demo (pilih wilayah + deteksi lokasi) |
| `widget.js` | Widget jadwal hari ini (bisa mendeteksi lokasi pengunjung) |
| `lokasi.js` | Logika deteksi lokasi, dipakai bersama oleh `tes.php` dan `widget.js` |
| `contoh-widget.html` | Contoh pemasangan widget |
| `cache/` | Dibuat otomatis; dikunci dengan `.htaccess` |

Kebutuhan: PHP 8.1 atau lebih baru dengan ekstensi cURL (tersedia di hampir semua hosting cPanel).

---

## Pemasangan

### Cara A — cPanel Git Version Control (disarankan, bisa dari HP)

1. cPanel → **Git™ Version Control** → **Create**.
2. *Clone URL*: `https://github.com/cyplux/jadwal-sholat-kemenag`
   *Repository Path*: `repositories/jadwal-sholat-kemenag` (di luar `public_html`, agar folder `.git` tidak terbuka untuk publik).
3. **Manage** → tab **Pull or Deploy** → **Deploy HEAD Commit**.

Berkas `.cpanel.yml` akan menyalin isi `jadwal-sholat/` ke `public_html/jadwalsholat/`.
Untuk memperbarui: **Update from Remote** lalu **Deploy HEAD Commit**.

### Cara B — unggah manual

Unggah folder `jadwal-sholat/` ke `public_html` lewat File Manager, lalu buka
`https://domain-anda/jadwal-sholat/tes.php`.

---

## API JSON (`api.php`)

Semua permintaan memakai metode `GET`. Parameter `prov` dan `kabko` yang tidak diisi
memakai lokasi bawaan di `config.php`. Nama wilayah ditulis seperti di Kemenag
(huruf besar/kecil bebas), misalnya `KABUPATEN BONDOWOSO`, `KOTA SURABAYA`.
Ejaan lama seperti `KAB. BONDOWOSO` dan `DKI JAKARTA` tetap diterima.

| Permintaan | Hasil |
|---|---|
| `api.php?aksi=provinsi` | Daftar nama provinsi |
| `api.php?aksi=kabko&prov=JAWA TIMUR` | Daftar kabupaten/kota dalam provinsi |
| `api.php?aksi=harian&prov=JAWA TIMUR&kabko=KOTA SURABAYA` | Jadwal hari ini (menurut zona waktu daerah) |
| `api.php?aksi=harian&tgl=2026-12-05` | Jadwal tanggal tertentu |
| `api.php?aksi=jadwal&bln=12&thn=2026` | Jadwal satu bulan |

Contoh balasan `aksi=harian`:

```json
{
  "status": "ok",
  "data": {
    "provinsi": "JAWA TIMUR",
    "kabko": "KABUPATEN BONDOWOSO",
    "lintang": "7° 54' 45.64\" S",
    "bujur": "113° 49' 15.17\" E",
    "sumber": "SIHAT Bimas Islam Kemenag RI — https://bimasislam.kemenag.go.id/jadwal-sholat",
    "zona": "WIB",
    "tanggal": "2026-12-05",
    "waktu": {
      "imsak": "03:26", "subuh": "03:36", "terbit": "04:55", "dhuha": "05:24",
      "dzuhur": "11:19", "ashar": "14:44", "maghrib": "17:35", "isya": "18:51"
    }
  }
}
```

Jika gagal, balasannya `{"status":"galat","pesan":"..."}` dengan kode HTTP:
`400` masukan salah, `404` wilayah/tanggal tidak ada, `429` batas unduhan tercapai,
`502` server Kemenag bermasalah, `500` kesalahan lain.

Tahun yang bisa diminta: tahun berjalan ± `rentang_tahun` (bawaan 1).

---

## Widget

Tempel di halaman mana pun (termasuk blok *Custom HTML* di WordPress):

```html
<div class="jadwal-sholat-widget"
     data-api="https://domain-anda/jadwalsholat/api.php"
     data-prov="JAWA TIMUR"
     data-kabko="KABUPATEN BONDOWOSO"
     data-lokasi="otomatis"></div>
<script src="https://domain-anda/jadwalsholat/widget.js" defer></script>
```

| Atribut | Keterangan |
|---|---|
| `data-api` | Alamat `api.php`. Wajib bila widget dipasang di domain lain. |
| `data-prov`, `data-kabko` | Lokasi awal/cadangan. Kosong = lokasi bawaan `config.php`. |
| `data-lokasi` | `tombol` (bawaan): ada tombol 📍 untuk memakai lokasi pengunjung. `otomatis`: izin lokasi diminta saat halaman dibuka. `mati`: selalu memakai `data-prov`/`data-kabko`. |

Widget menampilkan delapan waktu hari ini dan menyorot sholat wajib berikutnya
(dihitung dengan jam daerah tersebut). Lokasi pengunjung yang ditemukan disimpan di
browser pengunjung (`localStorage`) selama 7 hari, sehingga izin tidak diminta setiap kunjungan.
Deteksi lokasi hanya berjalan di halaman HTTPS; jika ditolak atau gagal, widget tetap
menampilkan lokasi cadangan. Satu halaman boleh berisi beberapa widget.

---

## Halaman demo dan cara kerja deteksi lokasi

`tes.php` menampilkan jadwal sebulan, kartu "hari ini", serta pilihan provinsi,
kabupaten/kota, bulan, dan tahun. Tombol **Deteksi Lokasi Saya**:

1. meminta izin lokasi dari browser (hanya muncul jika halaman dibuka lewat **HTTPS**);
2. membulatkan koordinat ke sekitar 100 meter;
3. menanyakan nama wilayah ke [OpenStreetMap Nominatim](https://nominatim.org/) langsung dari browser pengunjung;
4. mencocokkan hasilnya dengan daftar resmi Kemenag, lalu menampilkan jadwal.

Koordinat tidak dikirim ke atau disimpan di server Anda. Jika wilayah tidak dikenali,
pengunjung tetap dapat memilih secara manual.

---

## Etika pemakaian dan pengaman

API `/api/sihat/...` adalah API internal halaman Bimas Islam, **bukan API publik resmi**,
dan dapat berubah sewaktu-waktu. Skrip ini dirancang agar tidak membebani server Kemenag:

- **Cache:** daftar wilayah disimpan 7 hari, jadwal 30 hari; jika server Kemenag gagal,
  data cache lama tetap dipakai.
- **Batas unduhan:** paling banyak 30 unduhan baru per menit ke Kemenag (`maks_unduh_per_menit`).
- **Identitas jujur:** skrip memperkenalkan diri dengan User-Agent sendiri, bukan menyamar sebagai browser.
- **Masukan disaring:** nama wilayah hanya boleh berisi huruf, angka, dan tanda baca nama; nama yang
  salah ditolak tanpa menghubungi Kemenag.
- **Keluaran aman:** semua data ditampilkan dengan `htmlspecialchars` (PHP) atau `textContent` (JavaScript).

Tetap cantumkan sumber data "SIHAT Bimas Islam Kemenag RI" pada tampilan Anda. Sebelum
dipakai secara luas, cocokkan beberapa tanggal dengan situs resmi untuk kota Anda.

---

## Lisensi

MIT — lihat [LICENSE](LICENSE). Data jadwal sholat milik Kementerian Agama RI.
