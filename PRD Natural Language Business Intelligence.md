# PRD: Natural Language Business Intelligence

Nov 30, 2026 · @anjay

## 1. Ringkasan Eksekutif

Natural Language Business Intelligence (NL-BI) memungkinkan pengguna bertanya tentang data keuangan mereka dengan kalimat biasa, misalnya "berapa total pengeluaran makan bulan ini dibanding bulan lalu?", dan mendapat jawaban berupa angka, tabel, atau grafik tanpa menyusun filter manual.

NL-BI dibangun di atas aplikasi Cashflow (Spring Boot + Vaadin) yang sudah punya pencatatan transaksi, ringkasan saldo, dan fitur "Generate AI" yang mengubah teks bebas menjadi transaksi. Fitur tersebut baru bergerak satu arah (teks ke data). NL-BI menambah arah sebaliknya: data ke wawasan lewat pertanyaan bahasa alami.

Pengguna utamanya adalah individu pencatat keuangan pribadi dan pelaku usaha kecil yang tidak menguasai spreadsheet atau SQL. Nilai utamanya: waktu dari pertanyaan ke jawaban turun dari beberapa menit menyaring dan menghitung manual menjadi hitungan detik, dengan jawaban yang bisa diperiksa asal-usulnya.

## 2. Latar Belakang dan Masalah

Aplikasi Cashflow hari ini hanya menjawab pertanyaan yang sudah disediakan antarmukanya: empat kartu ringkasan (jumlah transaksi, total pemasukan, total pengeluaran, saldo), pencarian kata kunci pada keterangan, filter tipe, dan enam opsi urutan. Pertanyaan analitis di luar itu tidak terjawab.

- Tidak ada agregasi per periode (harian, bulanan) atau per kategori; kartu ringkasan selalu mencakup seluruh riwayat.
- Transaksi tidak punya kategori. Satu-satunya cara mengelompokkan adalah mencari kata di keterangan.
- Tidak ada perbandingan antarperiode, tren, atau deteksi pengeluaran yang tidak biasa.
- Admin hanya bisa melihat transaksi satu pengguna secara read-only, tanpa ringkasan lintas pengguna.
- Fitur AI yang ada hanya mengekstrak transaksi dari teks; ia tidak membaca data yang sudah tersimpan.

Akibatnya, pengguna yang ingin tahu "ke mana uang saya pergi bulan ini" harus menyaring, mengurutkan, dan menjumlahkan sendiri. Itulah celah yang diisi NL-BI.

## 3. Tujuan, Non-Tujuan, dan Metrik

Tujuan produk: pengguna mendapat jawaban analitis yang benar atas data transaksinya sendiri hanya dengan bertanya dalam bahasa Indonesia.

**Tujuan**

1. Menjawab pertanyaan agregasi, perbandingan periode, dan peringkat dari transaksi milik pengguna yang sedang login.
2. Menampilkan jawaban sebagai angka, tabel, atau grafik, disertai penjelasan cara jawaban dihitung.
3. Memakai ulang arsitektur yang ada (port `IFinanceAiService`, use case, adapter OpenAI-compatible) tanpa mengubah alur CRUD transaksi.

**Non-tujuan (MVP)**

- Tidak menulis, mengubah, atau menghapus data lewat pertanyaan bahasa alami.
- Tidak mengeksekusi SQL buatan model secara langsung.
- Tidak menganalisis data lintas pengguna untuk peran USER.
- Tidak menghubungkan sumber data eksternal (bank, e-wallet) di MVP.

**Metrik keberhasilan** (target awal, perlu divalidasi pada tahap pilot)

| Metrik | Definisi | Target |
| --- | --- | --- |
| Akurasi jawaban | Persentase pertanyaan di set uji (minimal 100 pertanyaan berlabel) yang angkanya sama dengan hasil hitung manual | 90% atau lebih |
| Latensi | Waktu dari kirim pertanyaan sampai jawaban tampil, persentil ke-95 | 8 detik atau kurang |
| Adopsi | Pengguna aktif mingguan yang mengajukan minimal satu pertanyaan | 30% dalam 8 minggu setelah rilis |
| Kepuasan | Jawaban dinilai berguna lewat tombol jempol | 75% atau lebih |
| Keamanan | Kebocoran data antarpengguna pada uji penetrasi | 0 kasus |

## 4. Pengguna dan Persona

| Persona | Kebutuhan | Contoh pertanyaan |
| --- | --- | --- |
| Pencatat pribadi (peran USER) | Memahami pola pengeluaran tanpa menghitung manual | "Pengeluaran terbesar saya minggu ini apa saja?" |
| Pemilik usaha kecil (peran USER) | Melihat arus kas dan perbandingan bulanan dengan cepat | "Bandingkan pemasukan Oktober dan November" |
| Administrator (peran ADMIN) | Memeriksa penggunaan fitur dan kualitas jawaban tanpa mengakses isi transaksi pengguna | "Berapa pertanyaan gagal diproses minggu ini?" |

Peran USER dan ADMIN mengikuti `Role` yang sudah ada di aplikasi. Admin yang sudah bisa membaca transaksi per pengguna lewat tampilan read-only tetap dibatasi ke satu pengguna pada satu waktu.

## 5. Analisis Aplikasi Dasar (Cashflow)

Aplikasi dasar adalah [ifs25014-p6-pbo2026-springboot-cashflow](https://github.com/ifgilbert24/ifs25014-p6-pbo2026-springboot-cashflow), aplikasi pencatat keuangan pribadi berbasis web dengan Clean Architecture. Repositori ini belum memiliki README, sehingga ringkasan berikut disusun dari `pom.xml`, `application.yaml`, kode sumber, dan `Jenkinsfile`.

| Aspek | Temuan di repositori |
| --- | --- |
| Teknologi | Java 25, Spring Boot 4.1.2, Vaadin 25.3.4 (UI sisi server), Spring JDBC, PostgreSQL (produksi), H2 (pengujian) |
| Lapisan | `domain` (entity, port repositori), `usecase`, `adapter` (JDBC, AI, storage, presenter), `framework` (tampilan Vaadin, sesi), `config` (komposisi bean di `AppConfig`) |
| Data | Tabel `users` (username, password\_hash, full\_name, role, photo\_path) dan `transactions` (user\_id, description, amount BIGINT, type, proof\_path, created\_at); tipe transaksi INCOME atau EXPENSE |
| Fitur transaksi | Tambah, ubah, hapus transaksi; unggah bukti gambar (maks 5 MB, png/jpeg/webp); cari kata kunci; filter tipe; enam opsi urutan; kartu total transaksi, pemasukan, pengeluaran, saldo |
| Fitur AI | Dialog "Generate AI": teks bebas dikirim ke endpoint OpenAI-compatible (`/chat/completions`, suhu 0,2, timeout 45 detik), hasil JSON array ditampilkan sebagai pratinjau lalu disimpan massal |
| Pengguna dan peran | Registrasi dan login, peran USER dan ADMIN, admin root dibuat otomatis dari `ROOT_USERNAME`/`ROOT_PASSWORD`, halaman profil, daftar pengguna dan peninjauan transaksi read-only untuk admin |
| Konfigurasi | Variabel lingkungan `DB_*`, `OPENAI_ENDPOINT`, `OPENAI_KEY`, `OPENAI_MODEL`, `UPLOAD_DIR`; sesi 8 jam |
| Kualitas dan CI/CD | Pipeline Jenkins: build dan tes dengan ambang JaCoCo 100%, pemindaian Trivy (HIGH/CRITICAL), SonarQube dan quality gate, paket zip, deploy lewat API redeploy |

**Titik integrasi untuk NL-BI**

- Port `IFinanceAiService` dan adapter `OpenAiFinanceService` sudah mengabstraksi pemanggilan LLM; NL-BI menambah port baru di samping, bukan mengubah yang lama.
- `FinanceUseCase` sudah memverifikasi kepemilikan transaksi per `userId`; pola yang sama dipakai sebagai batas keamanan data NL-BI.
- `FinanceView` sudah memakai pola dialog, pratinjau grid, dan pemrosesan asinkron dengan polling; NL-BI memakai pola yang sama.
- Keterbatasan: belum ada kategori transaksi, belum ada filter rentang tanggal di use case, dan agregasi masih dihitung di memori dari seluruh transaksi pengguna. Ketiganya perlu ditangani pada MVP (lihat bagian 7 dan 9).

## 6. Ruang Lingkup

| Fase | Isi |
| --- | --- |
| MVP | Kotak tanya di halaman utama; pertanyaan agregasi, perbandingan dua periode, dan peringkat atas transaksi milik sendiri; jawaban angka, tabel, atau grafik batang dan garis; tampilan rencana kueri yang bisa dibuka; kategori transaksi dasar; riwayat pertanyaan; umpan balik jempol |
| Fase 2 | Pertanyaan lanjutan dalam satu percakapan; ekspor jawaban ke CSV; anggaran per kategori dan peringatan; ringkasan mingguan otomatis |
| Fase 3 | Wawasan proaktif (anomali, tren); dasbor admin tentang kualitas dan pemakaian; sumber data tambahan |
| Di luar cakupan | Perintah tulis lewat bahasa alami, saran investasi atau pajak, analisis lintas pengguna untuk peran USER |

## 7. Kebutuhan Fungsional

Prioritas: P0 wajib untuk MVP, P1 sebaiknya ada di MVP, P2 fase berikutnya.

| ID | Kebutuhan | Prioritas | Kriteria penerimaan |
| --- | --- | --- | --- |
| FR-01 | Pengguna mengetik pertanyaan bahasa Indonesia atau Inggris pada kotak tanya | P0 | Pertanyaan kosong ditolak dengan pesan; panjang maksimal 500 karakter |
| FR-02 | Sistem menerjemahkan pertanyaan menjadi rencana kueri terstruktur (JSON), bukan SQL bebas | P0 | Rencana kueri lolos validasi skema; yang tidak valid ditolak sebelum dieksekusi |
| FR-03 | Sistem mengeksekusi rencana kueri hanya atas transaksi milik pengguna yang login | P0 | Uji otomatis membuktikan data pengguna lain tidak pernah muncul |
| FR-04 | Mendukung agregasi (jumlah, rata-rata, hitung, min, maks) dengan filter tipe, kategori, dan rentang tanggal | P0 | Hasil sama dengan hitungan manual pada set uji |
| FR-05 | Mendukung perbandingan dua periode dan peringkat n teratas | P0 | Selisih dan persentase perubahan ditampilkan |
| FR-06 | Memahami ekspresi waktu relatif ("bulan ini", "minggu lalu", "3 bulan terakhir") dengan zona waktu pengguna | P0 | Rentang tanggal efektif ditampilkan pada jawaban |
| FR-07 | Jawaban ditampilkan sebagai kalimat ringkas, tabel, atau grafik sesuai jenis pertanyaan | P0 | Pertanyaan tren menghasilkan grafik; pertanyaan total menghasilkan angka |
| FR-08 | Tombol "Lihat cara menghitung" menampilkan rencana kueri dan filter yang dipakai | P0 | Rencana kueri terbaca manusia dan konsisten dengan angka |
| FR-09 | Jika pertanyaan ambigu atau di luar data, sistem meminta klarifikasi atau menolak dengan sopan, tanpa menebak angka | P0 | Tidak ada angka yang ditampilkan tanpa dasar kueri |
| FR-10 | Transaksi memiliki kategori (diisi manual, atau disarankan AI lalu disetujui pengguna) | P1 | Kategori dapat diubah pada dialog transaksi; transaksi lama berkategori "Tanpa kategori" |
| FR-11 | Riwayat pertanyaan per pengguna, dapat dihapus pengguna | P1 | Riwayat hanya terlihat oleh pemiliknya |
| FR-12 | Penilaian jempol atas jawaban beserta komentar opsional | P1 | Tersimpan terkait pertanyaan dan versi model |
| FR-13 | Contoh pertanyaan siap pakai pada kotak tanya kosong | P1 | Minimal 5 contoh sesuai data pengguna |
| FR-14 | Pertanyaan lanjutan dalam konteks percakapan | P2 | Referensi seperti "bandingkan dengan bulan lalu" dipahami |
| FR-15 | Ekspor tabel jawaban ke CSV | P2 | Berkas CSV sesuai tabel yang tampil |
| FR-16 | Dasbor admin: jumlah pertanyaan, tingkat gagal, latensi, tanpa isi transaksi | P2 | Admin tidak dapat melihat isi pertanyaan pengguna lain |

## 8. Kebutuhan Non-Fungsional

| ID | Aspek | Kebutuhan |
| --- | --- | --- |
| NFR-01 | Kinerja | Persentil ke-95 waktu jawaban 8 detik atau kurang; panggilan LLM ber-timeout dan tidak memblokir sesi UI (pola asinkron seperti dialog "Generate AI") |
| NFR-02 | Akurasi | Angka selalu dihitung oleh kode aplikasi dari data, tidak pernah dihasilkan model; model hanya menyusun rencana kueri dan kalimat penjelasan |
| NFR-03 | Keamanan data | Setiap kueri otomatis dibatasi `user_id` sesi; tidak ada jalur dari pertanyaan ke data pengguna lain |
| NFR-04 | Privasi | Ke penyedia LLM hanya dikirim pertanyaan, skema, dan daftar kategori; deskripsi dan nominal transaksi tidak dikirim pada MVP |
| NFR-05 | Ketersediaan | Bila layanan AI gagal, fitur transaksi tetap berfungsi penuh dan pengguna melihat pesan galat yang jelas |
| NFR-06 | Skalabilitas | Agregasi dijalankan di basis data dengan indeks pada `(user_id, created_at)`, bukan dengan memuat seluruh transaksi ke memori |
| NFR-07 | Pengujian | Mengikuti standar repositori: gerbang JaCoCo 100% pada build `verify`, penyedia AI diganti stub deterministik pada uji (seperti `InMemoryFinanceAiService`) |
| NFR-08 | Keamanan rantai pasok | Pemindaian Trivy dan SonarQube pada pipeline tetap lolos |
| NFR-09 | Observabilitas | Log tiap pertanyaan: id, durasi, status, versi model, tanpa isi nominal |
| NFR-10 | Aksesibilitas | Kotak tanya dan hasil memakai label ARIA seperti komponen yang ada |

## 9. Arsitektur Solusi dan Desain Data

NL-BI mengikuti Clean Architecture yang sudah ada: port baru di `domain`, use case baru di `usecase`, adapter baru di `adapter`, dan komposisi bean tambahan di `AppConfig`.

&#91;embedded content: alur NL-BI · 9 komponen\]

Pertanyaan masuk lewat `FinanceView`, diubah model menjadi rencana kueri, divalidasi, lalu dieksekusi di basis data atas transaksi pemilik sesi; hasilnya disajikan kembali ke pengguna.

**Komponen baru**

| Komponen | Lapisan | Tanggung jawab |
| --- | --- | --- |
| `IBiPlannerService` | domain (port) | Menerima pertanyaan dan konteks, mengembalikan rencana kueri terstruktur |
| `OpenAiBiPlanner` | adapter | Implementasi port lewat endpoint OpenAI-compatible, meniru pola `OpenAiFinanceService` |
| `InMemoryBiPlanner` | adapter | Stub deterministik untuk uji, meniru `InMemoryFinanceAiService` |
| `QueryPlan`, `QueryResult` | domain (entity) | Rencana kueri dan hasil agregasi |
| `QueryPlanValidator` | usecase | Memeriksa skema, kolom, operator, dan rentang tanggal |
| `ITransactionAnalyticsRepository` | domain (port) | Agregasi per periode, kategori, dan peringkat; selalu menerima `userId` |
| `JdbcTransactionAnalyticsRepository` | adapter | Kueri SQL terparameter di PostgreSQL |
| `NlBiUseCase` | usecase | Orkestrasi: rencana, validasi, eksekusi, penjelasan |
| `BiAnswerPresenter` | adapter | Memformat angka, tabel, dan data grafik |

**Perubahan data**

- Tabel `transactions`: tambah kolom `category` (VARCHAR, bawaan "Tanpa kategori") dan indeks `(user_id, created_at)`.
- Tabel baru `nl_questions`: `id`, `user_id`, `question`, `plan_json`, `status`, `duration_ms`, `model`, `rating`, `created_at`.
- `SchemaInitializer` menambah DDL secara idempoten (`CREATE TABLE IF NOT EXISTS`, `ADD COLUMN IF NOT EXISTS`) seperti pola saat ini.

**Contoh rencana kueri** (tanpa `user_id`; nilai itu hanya berasal dari sesi)

```json
{
  "intent": "compare_periods",
  "metric": "sum",
  "filters": { "type": "EXPENSE", "category": "Makanan" },
  "periods": [
    { "label": "Bulan ini", "from": "2026-11-01", "to": "2026-11-30" },
    { "label": "Bulan lalu", "from": "2026-10-01", "to": "2026-10-31" }
  ],
  "group_by": null,
  "limit": null,
  "chart": "bar"
}
```

## 10. Desain UX dan Alur Pengguna

Kotak tanya ditempatkan di bagian atas halaman "Catatan Keuangan", di bawah empat kartu ringkasan, dengan tombol "Tanya" bergaya sama seperti tombol "Generate AI".

1. Pengguna membuka halaman; kotak tanya menampilkan lima contoh pertanyaan yang bisa diklik.
2. Pengguna mengetik atau memilih contoh, lalu menekan "Tanya".
3. Indikator progres tampil (pola `ProgressBar` indeterminate yang sudah dipakai di dialog AI) sambil sistem bekerja di latar.
4. Jawaban tampil sebagai kartu: kalimat ringkas di atas, lalu tabel atau grafik.
5. Pengguna dapat membuka "Lihat cara menghitung" untuk melihat rentang tanggal, filter, dan agregasi yang dipakai.
6. Pengguna menilai jawaban dengan jempol; jawaban tersimpan di riwayat.

**Keadaan khusus**

- Pertanyaan ambigu: sistem menawarkan dua atau tiga tafsir yang bisa diklik, misalnya "Maksud Anda pengeluaran bulan ini atau 30 hari terakhir?".
- Tidak ada data pada periode: kartu menyatakan tidak ada transaksi pada rentang itu dan menyebut rentangnya.
- Layanan AI gagal: notifikasi galat merah seperti pola `showError` yang ada; fitur lain tidak terganggu.
- Pengguna belum punya transaksi: kotak tanya dinonaktifkan dengan ajakan menambah transaksi atau memakai "Generate AI".

## 11. Keamanan, Privasi, dan Guardrail AI

Model tidak pernah diberi akses langsung ke basis data. Ia hanya mengembalikan rencana kueri terstruktur yang divalidasi dan dieksekusi oleh kode aplikasi.

- **Isolasi data:** `user_id` diambil dari sesi (`AuthSession`) dan disuntikkan oleh server; nilai `user_id` dari keluaran model diabaikan.
- **Daftar putih kueri:** hanya operasi baca, kolom, agregasi, dan operator yang diizinkan skema rencana kueri; selain itu ditolak.
- **Anti prompt injection:** isi deskripsi transaksi diperlakukan sebagai data, bukan instruksi; pada MVP deskripsi tidak dikirim ke model.
- **Rahasia:** `OPENAI_KEY` hanya dari variabel lingkungan, tidak dicatat di log, dan berkas `.env` tetap dikecualikan dari paket (sesuai `Jenkinsfile`).
- **Batas pemakaian:** pembatasan laju per pengguna (nilai awal diusulkan 20 pertanyaan per menit) dan batas panjang input.
- **Pengujian keamanan:** uji otomatis lintas pengguna pada setiap rilis, termasuk pertanyaan yang berusaha meminta data pengguna lain.
- **Transparansi:** jawaban selalu bisa ditelusuri ke rencana kueri; label "dibuat dengan bantuan AI" tampil pada penjelasan.

## 12. Rencana Rilis dan Milestone

Rilis dibagi empat tahap dengan dua gerbang keputusan; durasi di bawah adalah usulan yang perlu disesuaikan dengan kapasitas tim.

&#91;embedded content: peta jalan · 4 tahap, 2 gerbang\]

Gerbang 1 memeriksa akurasi pada set uji sebelum fitur dibuka untuk pilot. Gerbang 2 memeriksa nol kebocoran data antarpengguna dan latensi persentil ke-95 sebelum rilis penuh.

## 13. Risiko dan Mitigasi

| Risiko | Dampak | Mitigasi |
| --- | --- | --- |
| Model salah menafsirkan pertanyaan | Angka menyesatkan | Rencana kueri terstruktur, tampilan "cara menghitung", set uji akurasi, klarifikasi bila ambigu |
| Kebocoran data antarpengguna | Pelanggaran privasi berat | `user_id` dari sesi, uji lintas pengguna otomatis, tinjauan keamanan sebelum rilis |
| Data tanpa kategori membuat analisis dangkal | Jawaban kurang berguna | Kategori dasar pada MVP, saran kategori AI yang perlu disetujui pengguna |
| Biaya dan latensi LLM | Pengalaman lambat, biaya naik | Cache jawaban identik, batas laju, model ringan untuk penyusunan rencana kueri |
| Ketergantungan pada endpoint LLM pihak ketiga | Fitur tidak tersedia | Port abstrak dan penyedia lain, degradasi anggun, stub pada pengujian |
| Gerbang JaCoCo 100% memperlambat pengembangan | Jadwal bergeser | Rancang kode agar mudah diuji; pisahkan logika murni dari adapter |
| Pengguna terlalu percaya pada jawaban AI | Keputusan keuangan keliru | Label AI, tautan ke transaksi sumber, tidak memberi saran investasi |

## 14. Asumsi dan Pertanyaan Terbuka

**Asumsi**

- Pengguna menulis dalam bahasa Indonesia; bahasa Inggris didukung sebagai tambahan.
- Mata uang tunggal Rupiah, sesuai kolom `amount` bertipe BIGINT bilangan bulat yang sudah ada.
- Endpoint OpenAI-compatible yang sama dapat dipakai untuk NL-BI.
- Target dan angka metrik pada bagian 3 adalah usulan awal, belum divalidasi.

**Pertanyaan terbuka**

- [ ] Apakah NL-BI ditujukan untuk tugas kuliah/demo, atau akan dipakai pengguna nyata? Jawabannya menentukan bobot keamanan dan skala.
- [ ] Boleh atau tidak deskripsi transaksi dikirim ke penyedia LLM pada fase berikutnya?
- [ ] Daftar kategori baku apa yang dipakai (misalnya Makanan, Transport, Tagihan, Gaji)?
- [ ] Perlu dukungan multi-mata uang atau satu Rupiah cukup?
- [ ] Apakah admin perlu melihat isi pertanyaan pengguna, atau hanya statistik agregat?
- [ ] Model LLM dan batas biaya bulanan yang disetujui?
