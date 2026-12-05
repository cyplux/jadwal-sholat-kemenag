<?php
/**
 * Halaman uji Tahap 1: menampilkan jadwal 1 bulan untuk lokasi bawaan di config.php.
 * Contoh: tes.php  atau  tes.php?bln=1&thn=2027
 */
declare(strict_types=1);
date_default_timezone_set('Asia/Jakarta');

require __DIR__ . '/KemenagSihat.php';
$cfg = require __DIR__ . '/config.php';

$bulan = filter_input(INPUT_GET, 'bln', FILTER_VALIDATE_INT, ['options' => ['min_range' => 1, 'max_range' => 12]]) ?: (int) date('n');
$tahun = filter_input(INPUT_GET, 'thn', FILTER_VALIDATE_INT, ['options' => ['min_range' => 2000, 'max_range' => 2100]]) ?: (int) date('Y');

function e($s): string { return htmlspecialchars((string) $s, ENT_QUOTES, 'UTF-8'); }

$hasil = null;
$galat = null;
try {
    $api   = new KemenagSihat($cfg);
    $hasil = $api->getJadwal($cfg['provinsi_default'], $cfg['kabko_default'], $tahun, $bulan);
} catch (KemenagSihatException $ex) {
    $galat = $ex->getMessage();
}
$hariIni = date('Y-m-d');
?>
<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Uji Jadwal Sholat</title>
<style>
  body{font-family:system-ui,sans-serif;margin:16px;color:#1f2937}
  h1{font-size:1.15rem;margin:0 0 4px} .ket{font-size:.85rem;color:#4b5563;margin:0 0 12px}
  .galat{background:#fee2e2;color:#991b1b;padding:12px;border-radius:8px}
  .tabel{overflow-x:auto} table{border-collapse:collapse;width:100%;font-size:.9rem}
  th,td{padding:6px 8px;border-bottom:1px solid #e5e7eb;text-align:center;white-space:nowrap}
  th{background:#0f766e;color:#fff} tr.ini{background:#ccfbf1;font-weight:600}
</style>
</head>
<body>
<?php if ($galat): ?>
  <div class="galat"><strong>Gagal mengambil jadwal:</strong> <?= e($galat) ?></div>
<?php else: ?>
  <h1>Jadwal Sholat <?= e($hasil['kabko']) ?>, <?= e($hasil['provinsi']) ?> — <?= e(sprintf('%02d/%04d', $hasil['bulan'], $hasil['tahun'])) ?></h1>
  <p class="ket">Sumber: SIHAT Bimas Islam Kemenag RI · <?= e($hasil['lintang']) ?>, <?= e($hasil['bujur']) ?> · diambil <?= e($hasil['diambil']) ?></p>
  <div class="tabel"><table>
    <tr><th>Tanggal</th><th>Imsak</th><th>Subuh</th><th>Terbit</th><th>Dhuha</th><th>Dzuhur</th><th>Ashar</th><th>Maghrib</th><th>Isya</th></tr>
    <?php foreach ($hasil['jadwal'] as $tgl => $w): ?>
    <tr<?= $tgl === $hariIni ? ' class="ini"' : '' ?>>
      <td><?= e($tgl) ?></td>
      <?php foreach (['imsak','subuh','terbit','dhuha','dzuhur','ashar','maghrib','isya'] as $k): ?>
        <td><?= e($w[$k] ?? '-') ?></td>
      <?php endforeach; ?>
    </tr>
    <?php endforeach; ?>
  </table></div>
<?php endif; ?>
</body>
</html>
