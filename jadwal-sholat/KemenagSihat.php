<?php
/**
 * KemenagSihat — pengambil jadwal sholat resmi dari API SIHAT Bimas Islam Kemenag RI.
 *
 * Alur besar:
 *   1. getProvinsi()          → daftar provinsi  (GET /provinsi)
 *   2. getKabko(provinsi)     → daftar kab/kota  (GET /kabko?prov=<token>)
 *   3. getJadwal(prov, kabko, tahun, bulan)
 *                             → jadwal 1 bulan    (GET /jadwal?prov=&kabko=&thn=&bln=)
 *
 * ID provinsi/kab/kota di API berupa token terenkripsi, jadi pengguna cukup
 * menulis NAMA (misalnya "KABUPATEN BONDOWOSO"); kelas ini yang mencarikan token-nya.
 *
 * Semua hasil disimpan di cache berupa file JSON agar server Kemenag
 * tidak dihubungi setiap kali halaman dibuka.
 */

/**
 * Galat dengan kode yang sekaligus dipakai sebagai kode HTTP di api.php:
 *   400 = masukan salah, 404 = nama wilayah tidak ada,
 *   429 = batas unduh tercapai, 502 = server Kemenag bermasalah.
 */
class KemenagSihatException extends RuntimeException
{
    public const MASUKAN     = 400;
    public const TIDAK_ADA   = 404;
    public const BATAS       = 429;
    public const SUMBER_GAGAL = 502;
}

class KemenagSihat
{
    private const KOLOM_WAKTU = ['imsak', 'subuh', 'terbit', 'dhuha', 'dzuhur', 'ashar', 'maghrib', 'isya'];

    private array $cfg;

    public function __construct(array $cfg)
    {
        $this->cfg = $cfg;
        $this->siapkanFolderCache();
    }

    /* ================================================================
     * BAGIAN PUBLIK
     * ================================================================ */

    /** Daftar provinsi: [['id' => token, 'name' => 'ACEH'], ...] */
    public function getProvinsi(bool $segarkan = false): array
    {
        return $this->ambilDenganCache('provinsi', $this->cfg['ttl_wilayah'], $segarkan, function () {
            return $this->daftarDariRespons($this->get('provinsi'));
        });
    }

    /** Daftar kab/kota dalam satu provinsi (berdasarkan nama provinsi). */
    public function getKabko(string $namaProvinsi, bool $segarkan = false): array
    {
        // Daftar provinsi cukup dari cache; token kab/kota yang disegarkan bila diminta.
        $prov = $this->cariNama($this->getProvinsi(), $namaProvinsi, 'Provinsi');
        $kunci = 'kabko_' . $this->slug($prov['name']);

        return $this->ambilDenganCache($kunci, $this->cfg['ttl_wilayah'], $segarkan, function () use ($prov) {
            return $this->daftarDariRespons($this->get('kabko', ['prov' => $prov['id']]));
        });
    }

    /**
     * Jadwal satu bulan untuk satu kab/kota.
     * Hasil yang sudah dirapikan:
     *   ['provinsi','kabko','lintang','bujur','tahun','bulan',
     *    'jadwal' => ['2026-12-01' => ['imsak'=>'03:41', ...], ...]]
     */
    public function getJadwal(string $namaProvinsi, string $namaKabko, int $tahun, int $bulan): array
    {
        $this->validasiPeriode($tahun, $bulan);

        $kunci = sprintf('jadwal_%s_%s_%04d_%02d',
            $this->slug($namaProvinsi), $this->slug($namaKabko), $tahun, $bulan);

        return $this->ambilDenganCache($kunci, $this->cfg['ttl_jadwal'], false,
            function () use ($namaProvinsi, $namaKabko, $tahun, $bulan) {
                try {
                    return $this->unduhJadwal($namaProvinsi, $namaKabko, $tahun, $bulan, false);
                } catch (KemenagSihatException $e) {
                    // Hanya jika API menolak (token di cache mungkin kedaluwarsa):
                    // segarkan daftar wilayah lalu coba sekali lagi.
                    // Nama salah / batas tercapai TIDAK dicoba ulang, supaya
                    // permintaan iseng tidak memicu unduhan ke server Kemenag.
                    if ($e->getCode() !== KemenagSihatException::SUMBER_GAGAL) {
                        throw $e;
                    }
                    return $this->unduhJadwal($namaProvinsi, $namaKabko, $tahun, $bulan, true);
                }
            });
    }

    /**
     * Zona waktu provinsi (jam di jadwal Kemenag adalah jam setempat).
     * Mengembalikan ['id' => 'Asia/Jakarta', 'nama' => 'WIB'], dst.
     */
    public static function zonaWaktu(string $namaProvinsi): array
    {
        $p = strtoupper(trim($namaProvinsi));
        $wit  = ['MALUKU', 'PAPUA'];
        $wita = ['BALI', 'NUSA TENGGARA', 'KALIMANTAN SELATAN', 'KALIMANTAN TIMUR',
                 'KALIMANTAN UTARA', 'SULAWESI', 'GORONTALO'];
        foreach ($wit as $awal) {
            if (str_starts_with($p, $awal)) {
                return ['id' => 'Asia/Jayapura', 'nama' => 'WIT'];
            }
        }
        foreach ($wita as $awal) {
            if (str_starts_with($p, $awal)) {
                return ['id' => 'Asia/Makassar', 'nama' => 'WITA'];
            }
        }
        return ['id' => 'Asia/Jakarta', 'nama' => 'WIB'];
    }

    /**
     * Apakah dua nama menunjuk wilayah yang sama? Kemenag pernah mengganti ejaannya
     * ("KAB. BONDOWOSO" menjadi "KABUPATEN BONDOWOSO", "DKI JAKARTA" menjadi
     * "DAERAH KHUSUS IBUKOTA JAKARTA"), jadi ejaan lama dan baru dianggap sama.
     */
    public static function samaNama(string $a, string $b): bool
    {
        $baku = static fn(string $s): string => preg_replace(
            ['/\s+/', '/^KAB(\.\s*|\s+)/', '/^(DKI|DAERAH KHUSUS)\s+(?!IBUKOTA)/', '/^D\.?\s*I\.?\s+/'],
            [' ', 'KABUPATEN ', 'DAERAH KHUSUS IBUKOTA ', 'DAERAH ISTIMEWA '],
            strtoupper(trim($s))
        );
        return $baku($a) === $baku($b);
    }

    /** Tanggal hari ini (YYYY-MM-DD) menurut zona waktu provinsi. */
    public static function hariIni(string $namaProvinsi): string
    {
        $z = self::zonaWaktu($namaProvinsi);
        return (new DateTimeImmutable('now', new DateTimeZone($z['id'])))->format('Y-m-d');
    }

    /* ================================================================
     * BAGIAN INTERNAL
     * ================================================================ */

    private function unduhJadwal(string $namaProvinsi, string $namaKabko, int $tahun, int $bulan, bool $segarkan): array
    {
        $prov  = $this->cariNama($this->getProvinsi($segarkan), $namaProvinsi, 'Provinsi');
        $kabko = $this->cariNama($this->getKabko($prov['name'], $segarkan), $namaKabko, 'Kab/Kota');

        $r = $this->get('jadwal', [
            'prov'  => $prov['id'],
            'kabko' => $kabko['id'],
            'thn'   => (string) $tahun,
            'bln'   => sprintf('%02d', $bulan),
        ]);

        if (($r['status'] ?? null) != 1 || !isset($r['data']) || !is_array($r['data'])) {
            $pesan = is_string($r['message'] ?? null) ? $r['message'] : 'tanpa keterangan';
            throw new KemenagSihatException("API menolak permintaan jadwal ($pesan).", KemenagSihatException::SUMBER_GAGAL);
        }

        // Rapikan: hanya ambil tanggal valid dan kolom waktu yang dikenal, format HH:MM.
        $jadwal = [];
        foreach ($r['data'] as $tanggal => $hari) {
            if (!is_string($tanggal) || !preg_match('/^\d{4}-\d{2}-\d{2}$/', $tanggal) || !is_array($hari)) {
                continue;
            }
            $baris = [];
            foreach (self::KOLOM_WAKTU as $k) {
                $v = $hari[$k] ?? null;
                $baris[$k] = (is_string($v) && preg_match('/^\d{2}:\d{2}$/', $v)) ? $v : null;
            }
            $jadwal[$tanggal] = $baris;
        }
        ksort($jadwal);

        if (!$jadwal) {
            throw new KemenagSihatException('Data jadwal kosong atau formatnya tidak dikenali.', KemenagSihatException::SUMBER_GAGAL);
        }

        return [
            'provinsi' => $r['prov']    ?? $prov['name'],
            'kabko'    => $r['kabko']   ?? $kabko['name'],
            'lintang'  => $r['lintang'] ?? null,
            'bujur'    => $r['bujur']   ?? null,
            'tahun'    => $tahun,
            'bulan'    => $bulan,
            'sumber'   => 'SIHAT Bimas Islam Kemenag RI — ' . $this->cfg['referer'],
            'zona'     => self::zonaWaktu((string) ($r['prov'] ?? $prov['name']))['nama'],
            'diambil'  => date('c'),
            'jadwal'   => $jadwal,
        ];
    }

    /** Permintaan GET ke API, mengembalikan array hasil json_decode. */
    private function get(string $path, array $param = []): array
    {
        $url = rtrim($this->cfg['base_url'], '/') . '/' . $path;
        if ($param) {
            // http_build_query meng-encode + / = pada token dengan benar.
            $url .= '?' . http_build_query($param);
        }

        $this->cekBatasUnduh();

        $ch = curl_init($url);
        curl_setopt_array($ch, [
            CURLOPT_RETURNTRANSFER => true,
            CURLOPT_FOLLOWLOCATION => false,
            CURLOPT_CONNECTTIMEOUT => 10,
            CURLOPT_TIMEOUT        => (int) $this->cfg['timeout'],
            CURLOPT_SSL_VERIFYPEER => true,
            CURLOPT_SSL_VERIFYHOST => 2,
            CURLOPT_HTTPHEADER     => [
                'Accept: application/json',
                'Accept-Language: id-ID,id;q=0.9',
                'Referer: ' . $this->cfg['referer'],
            ],
            CURLOPT_USERAGENT      => $this->cfg['user_agent'],
        ]);
        $body = curl_exec($ch);
        $kode = (int) curl_getinfo($ch, CURLINFO_HTTP_CODE);
        $err  = curl_error($ch);
        curl_close($ch);

        if ($body === false) {
            throw new KemenagSihatException("Gagal menghubungi server Kemenag: $err", KemenagSihatException::SUMBER_GAGAL);
        }
        if ($kode !== 200) {
            throw new KemenagSihatException("Server Kemenag membalas HTTP $kode untuk /$path.", KemenagSihatException::SUMBER_GAGAL);
        }
        $json = json_decode($body, true);
        if (!is_array($json)) {
            throw new KemenagSihatException("Balasan /$path bukan JSON yang valid.", KemenagSihatException::SUMBER_GAGAL);
        }
        return $json;
    }

    /** Ambil isi 'data' berupa daftar [['id','name'], ...] dan periksa bentuknya. */
    private function daftarDariRespons(array $r): array
    {
        if (!isset($r['data']) || !is_array($r['data'])) {
            throw new KemenagSihatException('Format daftar wilayah tidak dikenali.', KemenagSihatException::SUMBER_GAGAL);
        }
        $hasil = [];
        foreach ($r['data'] as $item) {
            if (is_array($item) && is_string($item['id'] ?? null) && is_string($item['name'] ?? null)) {
                $hasil[] = ['id' => $item['id'], 'name' => trim($item['name'])];
            }
        }
        if (!$hasil) {
            throw new KemenagSihatException('Daftar wilayah kosong.', KemenagSihatException::SUMBER_GAGAL);
        }
        return $hasil;
    }

    /** Cari entri berdasarkan nama (huruf besar/kecil, spasi ganda, dan singkatan lama diabaikan). */
    private function cariNama(array $daftar, string $nama, string $jenis): array
    {
        foreach ($daftar as $item) {
            if (self::samaNama($item['name'], $nama)) {
                return $item;
            }
        }
        // Tidak ketemu: JANGAN memakai entri pertama diam-diam (kesalahan skrip lama).
        $contoh = implode(', ', array_slice(array_column($daftar, 'name'), 0, 5));
        throw new KemenagSihatException("$jenis \"$nama\" tidak ditemukan. Contoh nama yang tersedia: $contoh, ...", KemenagSihatException::TIDAK_ADA);
    }

    private function validasiPeriode(int $tahun, int $bulan): void
    {
        if ($bulan < 1 || $bulan > 12) {
            throw new KemenagSihatException('Bulan harus 1 sampai 12.', KemenagSihatException::MASUKAN);
        }
        // Rentang tahun dibatasi agar jumlah kombinasi yang bisa diminta tetap kecil.
        $r   = (int) ($this->cfg['rentang_tahun'] ?? 1);
        $ini = (int) date('Y');
        if ($tahun < $ini - $r || $tahun > $ini + $r) {
            throw new KemenagSihatException(
                sprintf('Tahun harus antara %d dan %d.', $ini - $r, $ini + $r),
                KemenagSihatException::MASUKAN
            );
        }
    }

    /**
     * Batas sopan: paling banyak N unduhan ke server Kemenag per menit
     * (berlaku untuk semua pengunjung bersama-sama). Data dari cache tidak dihitung.
     */
    private function cekBatasUnduh(): void
    {
        $maks = (int) ($this->cfg['maks_unduh_per_menit'] ?? 30);
        if ($maks <= 0) {
            return;
        }
        $h = fopen($this->cfg['cache_dir'] . '/_batas_unduh.json', 'c+');
        if ($h === false) {
            return;
        }
        try {
            flock($h, LOCK_EX);
            $kini  = time();
            $catat = json_decode((string) stream_get_contents($h), true);
            $catat = array_values(array_filter(is_array($catat) ? $catat : [],
                fn($t) => is_int($t) && $t > $kini - 60));
            if (count($catat) >= $maks) {
                throw new KemenagSihatException(
                    'Terlalu banyak permintaan data baru. Coba lagi dalam satu menit.',
                    KemenagSihatException::BATAS
                );
            }
            $catat[] = $kini;
            ftruncate($h, 0);
            rewind($h);
            fwrite($h, json_encode($catat));
        } finally {
            flock($h, LOCK_UN);
            fclose($h);
        }
    }

    /* ---------- cache ---------- */

    private function ambilDenganCache(string $kunci, int $ttl, bool $segarkan, callable $ambil): array
    {
        $file = $this->cfg['cache_dir'] . '/' . $kunci . '.json';

        if (!$segarkan && is_file($file) && (time() - filemtime($file)) < $ttl) {
            $isi = json_decode((string) file_get_contents($file), true);
            if (is_array($isi)) {
                return $isi;
            }
        }

        try {
            $data = $ambil();
        } catch (KemenagSihatException $e) {
            // Server Kemenag sedang bermasalah: pakai cache lama jika ada, lebih baik daripada kosong.
            if (!$segarkan && is_file($file)) {
                $lama = json_decode((string) file_get_contents($file), true);
                if (is_array($lama)) {
                    return $lama;
                }
            }
            throw $e;
        }

        // Tulis atomik: tulis ke file sementara dulu, lalu ganti nama.
        $tmp = $file . '.' . bin2hex(random_bytes(4)) . '.tmp';
        file_put_contents($tmp, json_encode($data, JSON_UNESCAPED_UNICODE | JSON_PRETTY_PRINT), LOCK_EX);
        rename($tmp, $file);

        return $data;
    }

    private function siapkanFolderCache(): void
    {
        $dir = $this->cfg['cache_dir'];
        if (!is_dir($dir) && !mkdir($dir, 0755, true) && !is_dir($dir)) {
            throw new KemenagSihatException("Folder cache tidak bisa dibuat: $dir");
        }
        if (!is_writable($dir)) {
            throw new KemenagSihatException("Folder cache tidak bisa ditulis: $dir");
        }
        // Cegah isi cache dibuka langsung dari browser (Apache/LiteSpeed).
        $ht = $dir . '/.htaccess';
        if (!is_file($ht)) {
            file_put_contents($ht, "<IfModule mod_authz_core.c>\n  Require all denied\n</IfModule>\n<IfModule !mod_authz_core.c>\n  Deny from all\n</IfModule>\n");
        }
    }

    /* ---------- bantu ---------- */

    private function normal(string $s): string
    {
        return strtoupper(preg_replace('/\s+/', ' ', trim($s)));
    }

    /** Nama aman untuk nama file: "KABUPATEN BONDOWOSO" -> "kabupaten-bondowoso". */
    private function slug(string $s): string
    {
        $s = strtolower(preg_replace('/[^A-Za-z0-9]+/', '-', $this->normal($s)));
        return trim($s, '-') ?: 'x';
    }
}
