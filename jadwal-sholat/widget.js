/*!
 * widget.js — widget jadwal sholat hari ini (data resmi SIHAT Bimas Islam Kemenag RI).
 * https://github.com/cyplux/jadwal-sholat-kemenag
 *
 * Cara pakai (tempel di halaman mana pun):
 *
 *   <div class="jadwal-sholat-widget"
 *        data-api="https://domain-anda/jadwalsholat/api.php"
 *        data-prov="JAWA TIMUR"
 *        data-kabko="KABUPATEN BONDOWOSO"
 *        data-lokasi="otomatis"></div>
 *   <script src="https://domain-anda/jadwalsholat/widget.js" defer></script>
 *
 * data-api    : alamat api.php (wajib bila widget dipasang di domain lain)
 * data-prov   : provinsi awal/cadangan, persis seperti di Kemenag (opsional)
 * data-kabko  : kab/kota awal/cadangan (opsional)
 * data-lokasi : "tombol"   (bawaan) tampilkan tombol 📍 untuk memakai lokasi pengunjung
 *               "otomatis" minta izin lokasi saat halaman dibuka
 *               "mati"     selalu memakai data-prov/data-kabko
 *
 * Lokasi yang ditemukan diingat di browser pengunjung (localStorage) selama 7 hari.
 * Deteksi lokasi hanya berjalan di halaman HTTPS. Semua teks dimasukkan dengan textContent.
 */
(function () {
  'use strict';

  var LABEL = { imsak: 'Imsak', subuh: 'Subuh', terbit: 'Terbit', dhuha: 'Dhuha',
                dzuhur: 'Dzuhur', ashar: 'Ashar', maghrib: 'Maghrib', isya: 'Isya' };
  var WAJIB = ['subuh', 'dzuhur', 'ashar', 'maghrib', 'isya'];
  var ZONA  = { WIB: 'Asia/Jakarta', WITA: 'Asia/Makassar', WIT: 'Asia/Jayapura' };
  var KUNCI_SIMPAN = 'jadwal-sholat-lokasi';
  var MASA_SIMPAN  = 7 * 24 * 3600 * 1000;

  // Berkas pendamping (api.php, lokasi.js) dicari di folder yang sama dengan widget.js.
  var skrip = document.currentScript;
  var folder = skrip ? skrip.src.replace(/[^\/]*$/, '') : '';

  /* ---------- tampilan ---------- */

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
      '.jsw-lokasi{margin-top:10px;width:100%;padding:8px;border:1px dashed #0f766e;border-radius:8px;' +
      'background:#fff;color:#0f766e;font-weight:600;cursor:pointer;font-size:.85rem}' +
      '.jsw-pesan{font-size:.75rem;color:#6b7280;margin:6px 0 0;min-height:1em}' +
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

  /* ---------- penyimpanan lokasi di browser pengunjung ---------- */

  function bacaSimpanan() {
    try {
      var v = JSON.parse(localStorage.getItem(KUNCI_SIMPAN) || 'null');
      if (v && v.prov && v.kabko && Date.now() - v.waktu < MASA_SIMPAN) { return v; }
    } catch (e) { /* localStorage tidak tersedia: abaikan */ }
    return null;
  }

  function simpan(prov, kabko) {
    try {
      localStorage.setItem(KUNCI_SIMPAN, JSON.stringify({ prov: prov, kabko: kabko, waktu: Date.now() }));
    } catch (e) { /* abaikan */ }
  }

  /** Muat lokasi.js sekali saja, lalu kembalikan window.JadwalLokasi. */
  var janjiLokasi = null;
  function siapkanLokasi() {
    if (window.JadwalLokasi) { return Promise.resolve(window.JadwalLokasi); }
    if (!janjiLokasi) {
      janjiLokasi = new Promise(function (berhasil, gagal) {
        var s = document.createElement('script');
        s.src = folder + 'lokasi.js';
        s.onload = function () { window.JadwalLokasi ? berhasil(window.JadwalLokasi) : gagal(new Error('lokasi.js tidak valid.')); };
        s.onerror = function () { janjiLokasi = null; gagal(new Error('lokasi.js tidak dapat dimuat.')); };
        document.head.appendChild(s);
      });
    }
    return janjiLokasi;
  }

  function lokasiDidukung() {
    return 'geolocation' in navigator && !!window.isSecureContext;
  }

  /* ---------- satu widget ---------- */

  function Widget(wadah) {
    this.wadah = wadah;
    this.api = wadah.getAttribute('data-api') || (folder + 'api.php');
    this.mode = (wadah.getAttribute('data-lokasi') || 'tombol').toLowerCase();
    this.timer = null;
    this.data = null;
    this.pesan = '';

    var simpanan = (this.mode !== 'mati') ? bacaSimpanan() : null;
    this.prov  = simpanan ? simpanan.prov  : (wadah.getAttribute('data-prov')  || '');
    this.kabko = simpanan ? simpanan.kabko : (wadah.getAttribute('data-kabko') || '');
    this.dariLokasi = !!simpanan;

    this.muat();
    if (this.mode === 'otomatis' && !simpanan && lokasiDidukung()) {
      this.deteksi();
    }
  }

  Widget.prototype.muat = function () {
    var self = this;
    var q = '?aksi=harian';
    if (this.prov)  { q += '&prov='  + encodeURIComponent(this.prov); }
    if (this.kabko) { q += '&kabko=' + encodeURIComponent(this.kabko); }

    if (!this.data) { this.wadah.textContent = 'Memuat jadwal sholat…'; }
    fetch(this.api + q)
      .then(function (r) { return r.json(); })
      .then(function (j) {
        if (j.status !== 'ok') { throw new Error(j.pesan || 'Gagal memuat jadwal.'); }
        self.data = j.data;
        self.gambar();
        // Perbarui sorotan "berikutnya" tiap menit tanpa memanggil API lagi.
        if (self.timer) { clearInterval(self.timer); }
        self.timer = setInterval(function () { self.gambar(); }, 60000);
      })
      .catch(function (e) {
        // Lokasi simpanan bermasalah (mis. nama wilayah berubah): lupakan, kembali ke bawaan.
        if (self.dariLokasi && !self.data) {
          try { localStorage.removeItem(KUNCI_SIMPAN); } catch (x) { /* abaikan */ }
          self.dariLokasi = false;
          self.prov  = self.wadah.getAttribute('data-prov')  || '';
          self.kabko = self.wadah.getAttribute('data-kabko') || '';
          self.muat();
          return;
        }
        if (self.data) { self.pesan = e.message; self.gambar(); }
        else { self.wadah.textContent = 'Jadwal sholat tidak dapat dimuat: ' + e.message; }
      });
  };

  Widget.prototype.deteksi = function () {
    var self = this;
    this.pesan = 'Mencari lokasi Anda…';
    if (this.data) { this.gambar(); }
    siapkanLokasi()
      .then(function (L) { return L.deteksi(self.api); })
      .then(function (h) {
        if (!h.kabko) { throw new Error('Kab/kota di ' + h.prov + ' belum dikenali.'); }
        simpan(h.prov, h.kabko);
        self.prov = h.prov;
        self.kabko = h.kabko;
        self.dariLokasi = true;
        self.pesan = '';
        self.muat();
      })
      .catch(function (e) {
        self.pesan = e.message + ' Menampilkan lokasi bawaan.';
        if (self.data) { self.gambar(); }
      });
  };

  Widget.prototype.gambar = function () {
    var self = this, d = this.data, wadah = this.wadah;
    wadah.textContent = '';

    var jam = jamDiZona(d.zona), berikut = null;
    for (var i = 0; i < WAJIB.length; i++) {
      var w = d.waktu[WAJIB[i]];
      if (w && w > jam) { berikut = WAJIB[i]; break; }
    }

    wadah.appendChild(el('p', 'jsw-judul', 'Jadwal Sholat ' + d.kabko));
    wadah.appendChild(el('p', 'jsw-ket',
      d.tanggal.split('-').reverse().join('-') + ' · ' + (d.zona || 'WIB') +
      (this.dariLokasi ? ' · 📍 lokasi Anda' : '')));

    var grid = el('div', 'jsw-grid');
    Object.keys(LABEL).forEach(function (k) {
      var kotak = el('div', k === berikut ? 'jsw-next' : '');
      kotak.appendChild(el('span', '', LABEL[k]));
      kotak.appendChild(el('b', '', d.waktu[k] || '-'));
      grid.appendChild(kotak);
    });
    wadah.appendChild(grid);

    if (this.mode !== 'mati' && lokasiDidukung()) {
      var tombol = el('button', 'jsw-lokasi', this.dariLokasi ? '📍 Perbarui lokasi saya' : '📍 Gunakan lokasi saya');
      tombol.type = 'button';
      tombol.addEventListener('click', function () { self.deteksi(); });
      wadah.appendChild(tombol);
    }
    if (this.pesan) { wadah.appendChild(el('p', 'jsw-pesan', this.pesan)); }

    var sumber = el('p', 'jsw-sumber', 'Sumber: ');
    var a = el('a', '', 'SIHAT Bimas Islam Kemenag RI');
    a.href = 'https://bimasislam.kemenag.go.id/jadwal-sholat';
    a.target = '_blank';
    a.rel = 'noopener';
    sumber.appendChild(a);
    if (this.mode !== 'mati') {
      sumber.appendChild(document.createTextNode(' · Peta: '));
      var osm = el('a', '', '© OpenStreetMap');
      osm.href = 'https://www.openstreetmap.org/copyright';
      osm.target = '_blank';
      osm.rel = 'noopener';
      sumber.appendChild(osm);
    }
    wadah.appendChild(sumber);
  };

  function mulai() {
    gaya();
    var semua = document.querySelectorAll('.jadwal-sholat-widget');
    for (var i = 0; i < semua.length; i++) {
      if (!semua[i].getAttribute('data-jsw-aktif')) {
        semua[i].setAttribute('data-jsw-aktif', '1');
        new Widget(semua[i]);
      }
    }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', mulai);
  } else {
    mulai();
  }
})();
