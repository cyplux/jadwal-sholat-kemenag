<?php
/**
 * api.php — endpoint JSON jadwal sholat resmi (SIHAT Bimas Islam Kemenag RI).
 *
 * Jenis permintaan (parameter "aksi"):
 *   aksi=provinsi                       → daftar nama provinsi
 *   aksi=kabko&prov=JAWA TIMUR          → daftar nama kab/kota dalam provinsi
 *   aksi=jadwal&prov=..&kabko=..&thn=2026&bln=12
 *                                       → jadwal satu bulan
 *   aksi=harian&prov=..&kabko=..&tgl=2026-12-05
 *                                       → jadwal satu hari (tgl kosong = hari ini)
 *
 * prov/kabko yang tidak diisi memakai lokasi bawaan di config.php.
 * thn/bln yang tidak diisi memakai bulan berjalan (WIB).
 *
 * Bentuk balasan:
 *   berhasil → {"status":"ok","data":{...}}
 *   gagal    → {"status":"galat","pesan":"..."} dengan kode HTTP 400/404/429/500/502
 */
declare(strict_types=1);
date_default_timezone_set('Asia/Jakarta');

require __DIR__ . '/KemenagSihat.php';
$cfg = require __DIR__ . '/config.php';

/* ---------- header ---------- */
header('Content-Type: application/json; charset=utf-8');
header('X-Content-Type-Options: nosniff');
if (!empty($cfg['cors_origin'])) {
    header('Access-Control-Allow-Origin: ' . $cfg['cors_origin']);
    header('Access-Control-Allow-Methods: GET, HEAD, OPTIONS');
}

$metode = $_SERVER['REQUEST_METHOD'] ?? 'GET';
if ($metode === 'OPTIONS') {           // pemeriksaan awal CORS dari browser
    http_response_code(204);
    exit;
}
if ($metode !== 'GET' && $metode !== 'HEAD') {
    kirimGalat(405, 'Hanya metode GET yang didukung.');
}

/* ---------- baca & periksa masukan ---------- */
$aksi  = teks('aksi', 'jadwal');
$prov  = teks('prov', $cfg['provinsi_default']);
$kabko = teks('kabko', $cfg['kabko_default']);

try {
    $api = new KemenagSihat($cfg);

    switch ($aksi) {
        case 'provinsi':
            $data = array_column($api->getProvinsi(), 'name');
            kirimOk($data, 86400);

        case 'kabko':
            $data = array_column($api->getKabko($prov), 'name');
            kirimOk($data, 86400);

        case 'jadwal':
            $thn = angka('thn', (int) date('Y'));
            $bln = angka('bln', (int) date('n'));
            kirimOk(bersihkan($api->getJadwal($prov, $kabko, $thn, $bln)), 3600);

        case 'harian':
            // "Hari ini" mengikuti zona waktu provinsi (WIB/WITA/WIT), bukan jam server.
            $tgl = teks('tgl', KemenagSihat::hariIni($prov));
            $d   = DateTime::createFromFormat('!Y-m-d', $tgl);
            if (!$d || $d->format('Y-m-d') !== $tgl) {
                kirimGalat(400, 'Format tgl harus YYYY-MM-DD, misalnya 2026-12-05.');
            }
            $bulanan = $api->getJadwal($prov, $kabko, (int) $d->format('Y'), (int) $d->format('n'));
            if (!isset($bulanan['jadwal'][$tgl])) {
                kirimGalat(404, "Jadwal untuk tanggal $tgl tidak tersedia.");
            }
            $hasil = bersihkan($bulanan);
            unset($hasil['jadwal'], $hasil['bulan'], $hasil['tahun']);
            $hasil['tanggal'] = $tgl;
            $hasil['waktu']   = $bulanan['jadwal'][$tgl];
            kirimOk($hasil, 3600);

        default:
            kirimGalat(400, 'Nilai aksi tidak dikenal. Gunakan: provinsi, kabko, jadwal, atau harian.');
    }
} catch (KemenagSihatException $e) {
    $kode = in_array($e->getCode(), [400, 404, 429, 502], true) ? $e->getCode() : 500;
    kirimGalat($kode, $e->getMessage());
} catch (Throwable $e) {
    // Jangan bocorkan detail teknis ke publik; catat di log server saja.
    error_log('[jadwal-sholat api] ' . $e->getMessage());
    kirimGalat(500, 'Terjadi kesalahan di server.');
}

/* ================================================================
 * Fungsi bantu
 * ================================================================ */

/** Ambil parameter teks, dipangkas dan dibatasi panjangnya. */
function teks(string $nama, string $bawaan): string
{
    $v = $_GET[$nama] ?? '';
    if (!is_string($v)) {
        kirimGalat(400, "Parameter $nama tidak valid.");
    }
    $v = trim($v);
    if ($v === '') {
        return $bawaan;
    }
    if (!preg_match('/^[\p{L}\p{N} .,\'()\/-]{1,60}$/u', $v)) {
        kirimGalat(400, "Parameter $nama mengandung karakter yang tidak diizinkan.");
    }
    return $v;
}

/** Ambil parameter angka bulat. */
function angka(string $nama, int $bawaan): int
{
    $v = $_GET[$nama] ?? '';
    if ($v === '') {
        return $bawaan;
    }
    if (!is_string($v) || !ctype_digit($v) || strlen($v) > 4) {
        kirimGalat(400, "Parameter $nama harus berupa angka.");
    }
    return (int) $v;
}

/** Buang field internal sebelum dikirim. */
function bersihkan(array $j): array
{
    unset($j['diambil']);
    // Hitung ulang zona agar data cache lama (tanpa field zona) tetap lengkap.
    $j['zona'] = KemenagSihat::zonaWaktu((string) ($j['provinsi'] ?? ''))['nama'];
    return $j;
}

function kirimOk($data, int $detikCache): never
{
    header('Cache-Control: public, max-age=' . $detikCache);
    echo json_encode(['status' => 'ok', 'data' => $data], JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

function kirimGalat(int $kode, string $pesan): never
{
    http_response_code($kode);
    header('Cache-Control: no-store');
    echo json_encode(['status' => 'galat', 'pesan' => $pesan], JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}
