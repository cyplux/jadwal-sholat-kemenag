/*!
 * widget.js — widget jadwal sholat hari ini (data resmi SIHAT Bimas Islam Kemenag RI).
 * https://github.com/cyplux/jadwal-sholat-kemenag
 *
 * Cara pakai (tempel di halaman mana pun):
 *
 *   <div class="jadwal-sholat-widget"
 *        data-api="https://domain-anda/jadwalsholat/api.php"
 *        data-prov="JAWA TIMUR"
 *        data-kabko="KAB. BONDOWOSO"></div>
 *   <script src="https://domain-anda/jadwalsholat/widget.js" defer></script>
 *
 * data-api   : alamat api.php (wajib bila widget dipasang di domain lain)
 * data-prov  : nama provinsi persis seperti di Kemenag (opsional, bawaan dari config.php)
 * data-kabko : nama kab/kota persis seperti di Kemenag (opsional)
 *
 * Semua teks dari server dimasukkan dengan textContent (aman dari XSS).
 */
(function () {
  'use strict';

  var LABEL = { imsak: 'Imsak', subuh: 'Subuh', terbit: 'Terbit', dhuha: 'Dhuha',
                dzuhur: 'Dzuhur', ashar: 'Ashar', maghrib: 'Maghrib', isya: 'Isya' };
  var WAJIB = ['subuh', 'dzuhur', 'ashar', 'maghrib', 'isya'];
  var ZONA  = { WIB: 'Asia/Jakarta', WITA: 'Asia/Makassar', WIT: 'Asia/Jayapura' };

  // Alamat bawaan: api.php di folder yang sama dengan widget.js.
  var skrip = document.currentScript;
  var apiBawaan = skrip ? skrip.src.replace(/[^\/]*$/, 'api.php') : 'api.php';

  function gaya() {
    if (document.getElementById('jsw-gaya')) { return; }
    var s = document.createElement('style');
    s.id = 'jsw-gaya';
    s.textContent =
      '.jadwal-sholat-widget{font-family:system-ui,-apple-system,sans-serif;border:1px solid #e5e7eb;' +
      'border-radius:12px;padding:14px;max-width:420px;background:#fff;color:#1f2937}' +
      '.jsw-judul{font-weight:700;color:#0f766e;margin:0}' +
      '.jsw-ket{font-size:.8rem;color:#6b7280;margin:2px 0 10px}' +
      '.jsw-grid{display:grid;grid-template-columns:repeat(4,1fr);gap:6px}' +
      '.jsw-grid div{border:1px solid #e5e7eb;border-radius:8px;padding:6px;text-align:center}' +
      '.jsw-grid span{display:block;font-size:.7rem;color:#6b7280}' +
      '.jsw-grid b{font-size:1rem}' +
      '.jsw-grid .jsw-next{background:#0f766e;color:#fff;border-color:#0f766e}' +
      '.jsw-grid .jsw-next span{color:#e6fffa}' +
      '.jsw-sumber{font-size:.7rem;color:#9ca3af;margin:8px 0 0}' +
      '.jsw-sumber a{color:inherit}';
    document.head.appendChild(s);
  }

  function el(tag, kelas, teks) {
    var e = document.createElement(tag);
    if (kelas) { e.className = kelas; }
    if (teks !== undefined) { e.textContent = teks; }
    return e;
  }

  /** Jam sekarang "HH:MM" di zona daerah yang ditampilkan (bukan zona pengunjung). */
  function jamDiZona(zona) {
    try {
      return new Intl.DateTimeFormat('en-GB', { timeZone: ZONA[zona] || ZONA.WIB,
        hour: '2-digit', minute: '2-digit', hour12: false }).format(new Date());
    } catch (e) {
      var d = new Date();
      return ('0' + d.getHours()).slice(-2) + ':' + ('0' + d.getMinutes()).slice(-2);
    }
  }

  function tampilkan(wadah, d) {
    wadah.textContent = '';
    var jam = jamDiZona(d.zona);
    var berikut = null;
    for (var i = 0; i < WAJIB.length; i++) {
      var w = d.waktu[WAJIB[i]];
      if (w && w > jam) { berikut = WAJIB[i]; break; }
    }

    wadah.appendChild(el('p', 'jsw-judul', 'Jadwal Sholat ' + d.kabko));
    wadah.appendChild(el('p', 'jsw-ket', d.tanggal.split('-').reverse().join('-') + ' · ' + (d.zona || 'WIB')));

    var grid = el('div', 'jsw-grid');
    Object.keys(LABEL).forEach(function (k) {
      var kotak = el('div', k === berikut ? 'jsw-next' : '');
      kotak.appendChild(el('span', '', LABEL[k]));
      kotak.appendChild(el('b', '', d.waktu[k] || '-'));
      grid.appendChild(kotak);
    });
    wadah.appendChild(grid);

    var sumber = el('p', 'jsw-sumber', 'Sumber: ');
    var a = el('a', '', 'SIHAT Bimas Islam Kemenag RI');
    a.href = 'https://bimasislam.kemenag.go.id/jadwal-sholat';
    a.target = '_blank';
    a.rel = 'noopener';
    sumber.appendChild(a);
    wadah.appendChild(sumber);
  }

  function muat(wadah) {
    var api = wadah.getAttribute('data-api') || apiBawaan;
    var q = '?aksi=harian';
    if (wadah.getAttribute('data-prov'))  { q += '&prov='  + encodeURIComponent(wadah.getAttribute('data-prov')); }
    if (wadah.getAttribute('data-kabko')) { q += '&kabko=' + encodeURIComponent(wadah.getAttribute('data-kabko')); }

    wadah.textContent = 'Memuat jadwal sholat…';
    fetch(api + q)
      .then(function (r) { return r.json(); })
      .then(function (j) {
        if (j.status !== 'ok') { throw new Error(j.pesan || 'Gagal memuat jadwal.'); }
        tampilkan(wadah, j.data);
        // Perbarui sorotan "berikutnya" tiap menit tanpa memanggil API lagi.
        setInterval(function () { tampilkan(wadah, j.data); }, 60000);
      })
      .catch(function (e) { wadah.textContent = 'Jadwal sholat tidak dapat dimuat: ' + e.message; });
  }

  function mulai() {
    gaya();
    var semua = document.querySelectorAll('.jadwal-sholat-widget');
    for (var i = 0; i < semua.length; i++) { muat(semua[i]); }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', mulai);
  } else {
    mulai();
  }
})();
