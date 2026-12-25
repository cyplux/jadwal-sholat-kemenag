<?php
/**
 * tes.php — halaman demo jadwal sholat resmi (SIHAT Bimas Islam Kemenag RI).
 *
 * Alur:
 *   1. Pengunjung memilih provinsi → daftar kab/kota diisi ulang lewat api.php (JavaScript).
 *   2. Atau menekan "Deteksi Lokasi Saya" (logika di lokasi.js): koordinat browser
 *      → OpenStreetMap (Nominatim) → dicocokkan dengan daftar Kemenag → formulir dikirim.
 *   3. Server (PHP) mengambil jadwal sebulan dan menampilkannya.
 *
 * Halaman tetap berfungsi tanpa JavaScript (pilih lalu tekan "Tampilkan Jadwal").
 */
declare(strict_types=1);
date_default_timezone_set('Asia/Jakarta');

require __DIR__ . '/KemenagSihat.php';
$cfg = require __DIR__ . '/config.php';

function e($s): string { return htmlspecialchars((string) $s, ENT_QUOTES, 'UTF-8'); }

/** Parameter teks dari URL; nilai aneh diganti nilai bawaan. */
function param(string $nama, string $bawaan): string
{
    $v = $_GET[$nama] ?? '';
    if (!is_string($v) || !preg_match('/^[\p{L}\p{N} .,\'()\/-]{1,60}$/u', trim($v))) {
        return $bawaan;
    }
    return trim($v);
}

$NAMA_BULAN = [1 => 'Januari', 'Februari', 'Maret', 'April', 'Mei', 'Juni', 'Juli',
               'Agustus', 'September', 'Oktober', 'November', 'Desember'];
$KOLOM = ['imsak' => 'Imsak', 'subuh' => 'Subuh', 'terbit' => 'Terbit', 'dhuha' => 'Dhuha',
          'dzuhur' => 'Dzuhur', 'ashar' => 'Ashar', 'maghrib' => 'Maghrib', 'isya' => 'Isya'];

$prov  = param('prov', $cfg['provinsi_default']);
$kabko = param('kabko', $cfg['kabko_default']);
$zona  = KemenagSihat::zonaWaktu($prov);
$kini  = new DateTimeImmutable('now', new DateTimeZone($zona['id']));
$rentang = (int) ($cfg['rentang_tahun'] ?? 1);
$tahunMin = (int) $kini->format('Y') - $rentang;
$tahunMaks = (int) $kini->format('Y') + $rentang;
$bulan = filter_input(INPUT_GET, 'bln', FILTER_VALIDATE_INT, ['options' => ['min_range' => 1, 'max_range' => 12]]) ?: (int) $kini->format('n');
$tahun = filter_input(INPUT_GET, 'thn', FILTER_VALIDATE_INT, ['options' => ['min_range' => $tahunMin, 'max_range' => $tahunMaks]]) ?: (int) $kini->format('Y');

$daftarProv = $daftarKabko = [];
$hasil = null;
$galat = null;
try {
    $api = new KemenagSihat($cfg);
    $daftarProv = array_column($api->getProvinsi(), 'name');
    $daftarKabko = array_column($api->getKabko($prov), 'name');
    $hasil = $api->getJadwal($prov, $kabko, $tahun, $bulan);
} catch (KemenagSihatException $ex) {
    $galat = $ex->getMessage();
}

// Kartu "hari ini" dan sholat berikutnya (hanya jika bulan yang tampil = bulan ini).
$tglIni  = $kini->format('Y-m-d');
$hariIni = $hasil['jadwal'][$tglIni] ?? null;
$berikut = null;
if ($hariIni) {
    $jam = $kini->format('H:i');
    foreach (['subuh', 'dzuhur', 'ashar', 'maghrib', 'isya'] as $k) {
        if ($hariIni[$k] !== null && $hariIni[$k] > $jam) { $berikut = $k; break; }
    }
}
?>
<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Jadwal Sholat Resmi Kemenag — Demo</title>
<style>
  :root{--hijau:#0f766e;--muda:#ccfbf1;--abu:#6b7280;--garis:#e5e7eb}
  *{box-sizing:border-box}
  body{font-family:system-ui,-apple-system,sans-serif;margin:0;color:#1f2937;background:#f8fafc}
  main{max-width:900px;margin:auto;padding:16px}
  h1{font-size:1.25rem;margin:0 0 4px;color:var(--hijau)} h2{font-size:1.05rem;margin:0 0 4px}
  .ket{font-size:.85rem;color:var(--abu);margin:0 0 12px}
  .kartu{background:#fff;border:1px solid var(--garis);border-radius:12px;padding:16px;margin-bottom:16px}
  form{display:grid;grid-template-columns:1fr 1fr;gap:10px}
  label{font-size:.85rem;font-weight:600;display:block;margin-bottom:4px}
  select,button{width:100%;padding:10px;border-radius:8px;border:1px solid #cbd5e1;font-size:1rem;background:#fff}
  button{cursor:pointer;font-weight:600}
  .utama{background:var(--hijau);color:#fff;border:0;grid-column:1/-1}
  .lokasi{grid-column:1/-1;border:1px dashed var(--hijau);color:var(--hijau)}
  #status{grid-column:1/-1;font-size:.85rem;color:var(--abu);min-height:1.2em;margin:0}
  .galat{background:#fee2e2;color:#991b1b;padding:12px;border-radius:8px;margin-bottom:16px}
  .waktu{display:grid;grid-template-columns:repeat(4,1fr);gap:8px;margin-top:10px}
  .waktu div{border:1px solid var(--garis);border-radius:8px;padding:8px;text-align:center}
  .waktu span{display:block;font-size:.75rem;color:var(--abu)} .waktu b{font-size:1.1rem}
  .waktu .next{background:var(--hijau);color:#fff;border-color:var(--hijau)} .waktu .next span{color:#e6fffa}
  .tabel{overflow-x:auto} table{border-collapse:collapse;width:100%;font-size:.9rem}
  th,td{padding:7px 8px;border-bottom:1px solid var(--garis);text-align:center;white-space:nowrap}
  th{background:var(--hijau);color:#fff;position:sticky;top:0} tr.ini{background:var(--muda);font-weight:600}
  footer{font-size:.8rem;color:var(--abu);text-align:center;padding:8px 16px 24px}
  footer a{color:var(--hijau)}
  @media (max-width:480px){.waktu{grid-template-columns:repeat(2,1fr)}}
</style>
</head>
<body>
<main>
  <h1>Jadwal Sholat Resmi Kemenag RI</h1>
  <p class="ket">Data Sistem Informasi Hisab Rukyat (SIHAT) Bimas Islam, diambil otomatis dan disimpan sementara.</p>

  <div class="kartu">
    <form id="formJadwal" method="get" action="">
      <div>
        <label for="prov">Provinsi</label>
        <select id="prov" name="prov">
          <?php foreach ($daftarProv as $p): ?>
            <option value="<?= e($p) ?>"<?= KemenagSihat::samaNama($p, $prov) ? ' selected' : '' ?>><?= e($p) ?></option>
          <?php endforeach; ?>
        </select>
      </div>
      <div>
        <label for="kabko">Kabupaten/Kota</label>
        <select id="kabko" name="kabko">
          <?php foreach ($daftarKabko as $k): ?>
            <option value="<?= e($k) ?>"<?= KemenagSihat::samaNama($k, $kabko) ? ' selected' : '' ?>><?= e($k) ?></option>
          <?php endforeach; ?>
        </select>
      </div>
      <div>
        <label for="bln">Bulan</label>
        <select id="bln" name="bln">
          <?php foreach ($NAMA_BULAN as $n => $nm): ?>
            <option value="<?= $n ?>"<?= $n === $bulan ? ' selected' : '' ?>><?= e($nm) ?></option>
          <?php endforeach; ?>
        </select>
      </div>
      <div>
        <label for="thn">Tahun</label>
        <select id="thn" name="thn">
          <?php for ($t = $tahunMin; $t <= $tahunMaks; $t++): ?>
            <option value="<?= $t ?>"<?= $t === $tahun ? ' selected' : '' ?>><?= $t ?></option>
          <?php endfor; ?>
        </select>
      </div>
      <button type="submit" class="utama">Tampilkan Jadwal</button>
      <button type="button" class="lokasi" id="tombolLokasi" hidden>📍 Deteksi Lokasi Saya</button>
      <p id="status" role="status" aria-live="polite"></p>
    </form>
  </div>

<?php if ($galat): ?>
  <div class="galat"><strong>Jadwal belum bisa ditampilkan:</strong> <?= e($galat) ?></div>
<?php else: ?>

  <?php if ($hariIni): ?>
  <div class="kartu">
    <h2>Hari ini, <?= e($kini->format('d')) ?> <?= e($NAMA_BULAN[(int) $kini->format('n')]) ?> <?= e($kini->format('Y')) ?></h2>
    <p class="ket"><?= e($hasil['kabko']) ?> · waktu <?= e($zona['nama']) ?></p>
    <div class="waktu">
      <?php foreach ($KOLOM as $k => $label): ?>
        <div<?= $k === $berikut ? ' class="next"' : '' ?>><span><?= e($label) ?><?= $k === $berikut ? ' · berikutnya' : '' ?></span><b><?= e($hariIni[$k] ?? '-') ?></b></div>
      <?php endforeach; ?>
    </div>
  </div>
  <?php endif; ?>

  <div class="kartu">
    <h2>Jadwal <?= e($hasil['kabko']) ?>, <?= e($hasil['provinsi']) ?> — <?= e($NAMA_BULAN[$hasil['bulan']]) ?> <?= e($hasil['tahun']) ?></h2>
    <p class="ket">Koordinat acuan: <?= e($hasil['lintang']) ?>, <?= e($hasil['bujur']) ?> · waktu <?= e($zona['nama']) ?></p>
    <div class="tabel"><table>
      <tr><th>Tanggal</th><?php foreach ($KOLOM as $label): ?><th><?= e($label) ?></th><?php endforeach; ?></tr>
      <?php foreach ($hasil['jadwal'] as $tgl => $w): ?>
      <tr<?= $tgl === $tglIni ? ' class="ini"' : '' ?>>
        <td><?= e(substr($tgl, 8, 2)) ?></td>
        <?php foreach (array_keys($KOLOM) as $k): ?><td><?= e($w[$k] ?? '-') ?></td><?php endforeach; ?>
      </tr>
      <?php endforeach; ?>
    </table></div>
  </div>
<?php endif; ?>
</main>

<footer>
  Sumber data: <a href="<?= e($cfg['referer']) ?>" rel="noopener" target="_blank">SIHAT Bimas Islam Kemenag RI</a>.
  Deteksi lokasi memakai <a href="https://www.openstreetmap.org/copyright" rel="noopener" target="_blank">© kontributor OpenStreetMap</a>;
  koordinat Anda dibulatkan dan tidak disimpan di server ini.
  Data JSON: <a href="api.php?aksi=harian">api.php</a>.
</footer>

<script src="lokasi.js"></script>
<script>
(function () {
  'use strict';
  var API = 'api.php';
  var form = document.getElementById('formJadwal');
  var selProv = document.getElementById('prov');
  var selKabko = document.getElementById('kabko');
  var tombol = document.getElementById('tombolLokasi');
  var statusEl = document.getElementById('status');

  function status(teks) { statusEl.textContent = teks; }

  /** Isi ulang <select> kab/kota tanpa innerHTML (aman dari XSS). */
  function isiKabko(daftar, pilih) {
    selKabko.textContent = '';
    daftar.forEach(function (nama) {
      var o = document.createElement('option');
      o.value = nama; o.textContent = nama;
      if (pilih && nama === pilih) { o.selected = true; }
      selKabko.appendChild(o);
    });
  }

  function ambilKabko(prov) {
    return fetch(API + '?aksi=kabko&prov=' + encodeURIComponent(prov))
      .then(function (r) { return r.json(); })
      .then(function (j) {
        if (j.status !== 'ok') { throw new Error(j.pesan || 'Gagal memuat kab/kota.'); }
        return j.data;
      });
  }

  // 1) Ganti provinsi → muat daftar kab/kota provinsi tersebut.
  selProv.addEventListener('change', function () {
    status('Memuat daftar kabupaten/kota…');
    selKabko.disabled = true;
    ambilKabko(selProv.value)
      .then(function (d) { isiKabko(d); status(''); })
      .catch(function (e) { isiKabko([]); status(e.message); })
      .then(function () { selKabko.disabled = false; });
  });

  /* ---------- 2) Deteksi lokasi (logikanya di lokasi.js) ---------- */
  function deteksi() {
    tombol.disabled = true;
    status('Meminta izin lokasi dan mencari nama wilayah…');
    JadwalLokasi.deteksi(API)
      .then(function (h) {
        selProv.value = h.prov;
        isiKabko(h.daftarKabko, h.kabko);
        if (!h.kabko) {
          throw new Error('Provinsi ' + h.prov + ' terdeteksi, tetapi kab/kota belum dikenali. Silakan pilih secara manual.');
        }
        status('Terdeteksi: ' + h.kabko + ', ' + h.prov + '. Memuat jadwal…');
        var kini = new Date();
        document.getElementById('bln').value = String(kini.getMonth() + 1);
        document.getElementById('thn').value = String(kini.getFullYear());
        form.submit();
      })
      .catch(function (e) {
        status(e.message + ' Anda tetap dapat memilih wilayah secara manual.');
        tombol.disabled = false;
      });
  }

  // Tombol hanya ditampilkan bila browser mendukung dan halaman dibuka lewat HTTPS.
  if (window.JadwalLokasi && JadwalLokasi.didukung()) {
    tombol.hidden = false;
    tombol.addEventListener('click', deteksi);
  }
})();
</script>
</body>
</html>
