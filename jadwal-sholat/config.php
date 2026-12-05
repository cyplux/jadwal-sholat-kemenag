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

    // Lokasi bawaan untuk halaman uji (tes.php).
    'provinsi_default' => 'JAWA TIMUR',
    'kabko_default'    => 'KAB. BONDOWOSO',
];
