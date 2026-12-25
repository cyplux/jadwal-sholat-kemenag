/*!
 * lokasi.js — deteksi provinsi & kab/kota dari lokasi pengunjung.
 * Dipakai bersama oleh tes.php dan widget.js.
 * https://github.com/cyplux/jadwal-sholat-kemenag
 *
 * Alur JadwalLokasi.deteksi(alamatApi):
 *   1. geolokasi browser (perlu HTTPS + izin pengunjung)
 *   2. koordinat dibulatkan ±100 m
 *   3. OpenStreetMap Nominatim → alamat (provinsi, kab/kota)
 *   4. dicocokkan dengan daftar resmi Kemenag dari api.php
 *   → Promise { prov, kabko (bisa null), daftarKabko }
 *
 * Koordinat hanya dikirim ke OpenStreetMap, tidak ke server api.php.
 */
(function () {
  'use strict';
  if (window.JadwalLokasi) { return; }

  // Kode ISO 3166-2 provinsi (dari OpenStreetMap) → nama provinsi; dicocokkan lewat kunciProv(), jadi ejaan boleh beda.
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

  /** "Daerah Istimewa Yogyakarta" dan "D.I. YOGYAKARTA" → "DIYOGYAKARTA". */
  function kunciProv(s) {
    s = String(s || '').toUpperCase().replace(/^PROVINSI\s+/, '')
      .replace('DAERAH KHUSUS IBUKOTA', 'DKI').replace('DAERAH KHUSUS', 'DKI')
      .replace('DAERAH ISTIMEWA', 'DI');
    return s.replace(/[^A-Z]/g, '');
  }

  function cocokProvinsi(alamat, daftarProv) {
    var k = kunciProv(ISO[alamat['ISO3166-2-lvl4']] || alamat.state || alamat.province);
    for (var i = 0; i < daftarProv.length; i++) {
      if (k && kunciProv(daftarProv[i]) === k) { return daftarProv[i]; }
    }
    return null;
  }

  /** "Kabupaten Bondowoso" / "KAB. BONDOWOSO" → "BONDOWOSO". */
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
    // city_district dipakai Jakarta ("Jakarta Selatan"); di kota lain isinya kecamatan dan tidak cocok dengan daftar.
    var petunjuk = { city_district: 'KOTA', city: 'KOTA', town: 'KOTA', municipality: 'KOTA',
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

  function ambilJson(url) {
    return fetch(url).then(function (r) { return r.json(); }).then(function (j) {
      if (j.status !== 'ok') { throw new Error(j.pesan || 'Gagal memuat data wilayah.'); }
      return j.data;
    });
  }

  function posisi() {
    return new Promise(function (berhasil, gagal) {
      navigator.geolocation.getCurrentPosition(berhasil, function (err) {
        var pesan = { 1: 'Izin lokasi ditolak.', 2: 'Lokasi tidak dapat ditentukan.',
                      3: 'Waktu habis saat mencari lokasi.' };
        gagal(new Error(pesan[err.code] || 'Gagal mendapatkan lokasi.'));
      }, { enableHighAccuracy: false, timeout: 15000, maximumAge: 600000 });
    });
  }

  function didukung() {
    return 'geolocation' in navigator && !!window.isSecureContext && !!window.fetch;
  }

  var sedangBerjalan = null; // beberapa widget di satu halaman berbagi satu deteksi

  function deteksi(api) {
    if (!didukung()) {
      return Promise.reject(new Error('Deteksi lokasi memerlukan HTTPS dan browser yang mendukung.'));
    }
    if (sedangBerjalan) { return sedangBerjalan; }

    sedangBerjalan = posisi()
      .then(function (pos) {
        // Dibulatkan ±100 m: cukup untuk tingkat kabupaten, lebih menjaga privasi.
        var lat = pos.coords.latitude.toFixed(3), lon = pos.coords.longitude.toFixed(3);
        return fetch('https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=10&addressdetails=1'
                     + '&accept-language=id&lat=' + lat + '&lon=' + lon);
      })
      .then(function (r) {
        if (!r.ok) { throw new Error('Layanan peta sedang tidak tersedia.'); }
        return r.json();
      })
      .then(function (osm) {
        var alamat = osm.address || {};
        if (alamat.country_code && alamat.country_code !== 'id') {
          throw new Error('Lokasi Anda berada di luar Indonesia.');
        }
        return ambilJson(api + '?aksi=provinsi').then(function (daftarProv) {
          var prov = cocokProvinsi(alamat, daftarProv);
          if (!prov) { throw new Error('Provinsi tidak dikenali.'); }
          return ambilJson(api + '?aksi=kabko&prov=' + encodeURIComponent(prov)).then(function (daftarKabko) {
            return { prov: prov, kabko: cocokKabko(alamat, daftarKabko), daftarKabko: daftarKabko };
          });
        });
      });

    // Setelah selesai (berhasil atau gagal), deteksi berikutnya boleh diulang.
    sedangBerjalan.then(selesai, selesai);
    function selesai() { sedangBerjalan = null; }
    return sedangBerjalan;
  }

  window.JadwalLokasi = {
    didukung: didukung,
    deteksi: deteksi,
    cocokProvinsi: cocokProvinsi,
    cocokKabko: cocokKabko
  };
})();
