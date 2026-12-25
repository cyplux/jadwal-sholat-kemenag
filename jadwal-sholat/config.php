<?php
/**
 * Pengaturan jadwal-sholat-kemenag.
 * Ubah nilai di bawah ini sesuai kebutuhan; berkas lain tidak perlu disentuh.
 */

return [
    // Alamat API SIHAT di situs resmi Bimas Islam Kemenag RI.
    'base_url' => 'https://bimasislam.kemenag.go.id/api/sihat',

    // Halaman asal data (dikirim sebagai Referer, juga dipakai untuk atribusi).
    'referer'  => 'https://bimasislam.kemenag.go.id/jadwal-sholat',

    // Identitas skrip ini saat menghubungi server Kemenag.
    // Sengaja jujur (bukan menyamar sebagai browser).
    'user_agent' => 'jadwal-sholat-kemenag-php/2.0 (+https://github.com/cyplux/jadwal-sholat-kemenag)',

    // Folder penyimpanan cache. Harus bisa ditulis oleh PHP.
    'cache_dir' => __DIR__ . '/cache',

    // Lama cache (detik).
    'ttl_wilayah' => 7 * 24 * 3600,   // daftar provinsi & kab/kota: 7 hari
    'ttl_jadwal'  => 30 * 24 * 3600,  // jadwal 1 bulan: 30 hari

    // Batas waktu koneksi ke server Kemenag (detik).
    'timeout' => 20,

    // Tahun yang boleh diminta: tahun berjalan ± nilai ini (1 = tahun lalu s.d. tahun depan).
    'rentang_tahun' => 1,

    // Batas unduhan baru ke server Kemenag per menit (semua pengunjung bersama).
    // Data yang sudah ada di cache tidak dihitung. 0 = tanpa batas (tidak disarankan).
    'maks_unduh_per_menit' => 30,

    // Situs lain yang boleh memanggil api.php dari JavaScript (CORS).
    // '*' = semua situs. Bisa dipersempit, misalnya 'https://tokoanda.com'.
    'cors_origin' => '*',

    // Lokasi bawaan untuk tes.php dan untuk api.php bila prov/kabko tidak diisi.
    'provinsi_default' => 'JAWA TIMUR',
    'kabko_default'    => 'KABUPATEN BONDOWOSO',
];
