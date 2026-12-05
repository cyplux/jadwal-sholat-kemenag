<?php
/**
 * tes.php — halaman demo jadwal sholat resmi (SIHAT Bimas Islam Kemenag RI).
 *
 * Alur:
 *   1. Pengunjung memilih provinsi → daftar kab/kota diisi ulang lewat api.php (JavaScript).
 *   2. Atau menekan "Deteksi Lokasi Saya": koordinat browser → OpenStreetMap (Nominatim)
 *      → nama provinsi & kab/kota → dicocokkan dengan daftar Kemenag → formulir dikirim.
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
            <option value="<?= e($p) ?>"<?= strcasecmp($p, $prov) === 0 ? ' selected' : '' ?>><?= e($p) ?></option>
          <?php endforeach; ?>
        </select>
      </div>
      <div>
        <label for="kabko">Kabupaten/Kota</label>
        <select id="kabko" name="kabko">
          <?php foreach ($daftarKabko as $k): ?>
            <option value="<?= e($k) ?>"<?= strcasecmp($k, $kabko) === 0 ? ' selected' : '' ?>><?= e($k) ?></option>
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

  /* ---------- 2) Deteksi lokasi ---------- */

  // Kode ISO 3166-2 provinsi (dari OpenStreetMap) → nama provinsi di Kemenag.
  var ISO = {
    'ID-AC': 'ACEH', 'ID-SU': 'SUMATERA UTARA', 'ID-SB': 'SUMATERA BARAT', 'ID-RI': 'RIAU',
    'ID-KR': 'KEPULAUAN RIAU', 'ID-JA': 'JAMBI', 'ID-BE': 'BENGKULU', 'ID-SS': 'SUMATERA SELATAN',
    'ID-BB': 'KEPULAUAN BANGKA BELITUNG', 'ID-LA': 'LAMPUNG', 'ID-BT': 'BANTEN', 'ID-JB': 'JAWA BARAT',
    'ID-JK': 'DKI JAKARTA', 'ID-JT': 'JAWA TENGAH', 'ID-YO': 'D.I. YOGYAKARTA', 'ID-JI': 'JAWA TIMUR',
    'ID-BA': 'BALI', 'ID-NB': 'NUSA TENGGARA BARAT', 'ID-NT': 'NUSA TENGGARA TIMUR',
    'ID-KB': 'KALIMANTAN BARAT', 'ID-KS': 'KALIMANTAN SELATAN', 'ID-KT': 'KALIMANTAN TENGAH',
    'ID-KI': 'KALIMANTAN TIMUR', 'ID-KU': 'KALIMANTAN UTARA', 'ID-GO': 'GORONTALO',
    'ID-SN': 'SULAWESI SELATAN', 'ID-SG': 'SULAWESI TENGGARA', 'ID-ST': 'SULAWESI TENGAH',
    'ID-SA': 'SULAWESI UTARA', 'ID-SR': 'SULAWESI BARAT', 'ID-MA': 'MALUKU', 'ID-MU': 'MALUKU UTARA',
    'ID-PA': 'PAPUA', 'ID-PB': 'PAPUA BARAT', 'ID-PS': 'PAPUA SELATAN', 'ID-PT': 'PAPUA TENGAH',
    'ID-PE': 'PAPUA PEGUNUNGAN', 'ID-PD': 'PAPUA BARAT DAYA'
  };

  /** Kunci pembanding nama provinsi: "Daerah Istimewa Yogyakarta" dan "D.I. YOGYAKARTA" → "DIYOGYAKARTA". */
  function kunciProv(s) {
    s = String(s || '').toUpperCase().replace(/^PROVINSI\s+/, '')
      .replace('DAERAH KHUSUS IBUKOTA', 'DKI').replace('DAERAH KHUSUS', 'DKI')
      .replace('DAERAH ISTIMEWA', 'DI');
    return s.replace(/[^A-Z]/g, '');
  }

  function cocokProvinsi(alamat) {
    var opsi = Array.prototype.map.call(selProv.options, function (o) { return o.value; });
    var dariIso = ISO[alamat['ISO3166-2-lvl4']];
    if (dariIso && opsi.indexOf(dariIso) !== -1) { return dariIso; }
    var k = kunciProv(alamat.state || alamat.province);
    for (var i = 0; i < opsi.length; i++) { if (kunciProv(opsi[i]) === k) { return opsi[i]; } }
    return null;
  }

  /** Inti nama kab/kota: "Kabupaten Bondowoso" / "KAB. BONDOWOSO" → "BONDOWOSO". */
  function inti(s) {
    return String(s || '').toUpperCase()
      .replace(/^(KABUPATEN ADMINISTRASI|KOTA ADMINISTRASI|KABUPATEN|KAB\.?|KOTA)\s+/, '')
      .replace(/[^A-Z0-9]+/g, ' ').trim();
  }
  function jenis(s) {
    s = String(s || '').toUpperCase();
    if (/^KOTA\b/.test(s)) { return 'KOTA'; }
    if (/^(KABUPATEN|KAB\b)/.test(s)) { return 'KAB'; }
    return null;
  }

  /**
   * Cocokkan alamat OSM dengan daftar kab/kota Kemenag.
   * Skor: inti sama + jenis sama = 3; inti sama = 2; salah satu memuat yang lain = 1.
   */
  function cocokKabko(alamat, daftar) {
    var kandidat = [];
    var petunjuk = { city: 'KOTA', town: 'KOTA', municipality: 'KOTA',
                     county: 'KAB', regency: 'KAB', state_district: 'KAB' };
    Object.keys(petunjuk).forEach(function (kunci) {
      if (alamat[kunci]) {
        kandidat.push({ inti: inti(alamat[kunci]), jenis: jenis(alamat[kunci]) || petunjuk[kunci] });
      }
    });
    var terbaik = null, skorTerbaik = 0;
    daftar.forEach(function (nama) {
      var ni = inti(nama), nj = jenis(nama);
      kandidat.forEach(function (c) {
        if (!c.inti) { return; }
        var skor = 0;
        if (c.inti === ni) { skor = (c.jenis === nj) ? 3 : 2; }
        else if (ni.length >= 4 && (c.inti.indexOf(ni) !== -1 || ni.indexOf(c.inti) !== -1)) { skor = 1; }
        if (skor > skorTerbaik) { skorTerbaik = skor; terbaik = nama; }
      });
    });
    return terbaik;
  }

  function deteksi() {
    tombol.disabled = true;
    status('Meminta izin lokasi…');
    navigator.geolocation.getCurrentPosition(function (pos) {
      // Dibulatkan ±100 m: cukup untuk tingkat kabupaten, lebih menjaga privasi.
      var lat = pos.coords.latitude.toFixed(3), lon = pos.coords.longitude.toFixed(3);
      status('Mencari nama wilayah…');
      fetch('https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=10&addressdetails=1&accept-language=id'
            + '&lat=' + lat + '&lon=' + lon)
        .then(function (r) { if (!r.ok) { throw new Error('Layanan peta sedang tidak tersedia.'); } return r.json(); })
        .then(function (osm) {
          var alamat = osm.address || {};
          if (alamat.country_code && alamat.country_code !== 'id') {
            throw new Error('Lokasi Anda berada di luar Indonesia.');
          }
          var prov = cocokProvinsi(alamat);
          if (!prov) { throw new Error('Provinsi tidak dikenali. Silakan pilih secara manual.'); }
          selProv.value = prov;
          return ambilKabko(prov).then(function (daftar) {
            var kabko = cocokKabko(alamat, daftar);
            isiKabko(daftar, kabko);
            if (!kabko) {
              throw new Error('Provinsi ' + prov + ' terdeteksi, tetapi kab/kota belum dikenali. Silakan pilih secara manual.');
            }
            status('Terdeteksi: ' + kabko + ', ' + prov + '. Memuat jadwal…');
            var kini = new Date();
            document.getElementById('bln').value = String(kini.getMonth() + 1);
            document.getElementById('thn').value = String(kini.getFullYear());
            form.submit();
          });
        })
        .catch(function (e) { status(e.message); tombol.disabled = false; });
    }, function (err) {
      var pesan = { 1: 'Izin lokasi ditolak. Silakan pilih secara manual.',
                    2: 'Lokasi tidak dapat ditentukan.', 3: 'Waktu habis saat mencari lokasi.' };
      status(pesan[err.code] || 'Gagal mendapatkan lokasi.');
      tombol.disabled = false;
    }, { enableHighAccuracy: false, timeout: 15000, maximumAge: 600000 });
  }

  // Tombol hanya ditampilkan bila browser mendukung dan halaman dibuka lewat HTTPS.
  if ('geolocation' in navigator && window.isSecureContext && window.fetch) {
    tombol.hidden = false;
    tombol.addEventListener('click', deteksi);
  }
})();
</script>
</body>
</html>
