# PRD v2: Transformasi Cashflow ke Natural Language Business Intelligence (NL-BI)

> **Prinsip desain:** Mengubah identitas dan pengalaman produk dari "aplikasi catat kas dengan kotak tanya AI" menjadi **workspace Business Intelligence berbasis bahasa alami**, dengan perubahan minimal di atas arsitektur Clean Architecture yang sudah ada (`domain`, `usecase`, `adapter`, `framework`, `config`).

---

## 1. Masalah Saat Ini (Kenapa Masih Terasa Seperti Cashflow)

Berdasarkan kondisi kode saat ini (`FinanceView`, `MainLayout`, `NlBiUseCase`, `SchemaInitializer`):

1. **Halaman utama masih berpusat pada CRUD kas (`FinanceView`)** — kotak Tanya Data berbagi layar dengan form tambah/edit/hapus transaksi, upload bukti, dan tabel ledger.
2. **Dataset tunggal & kaku** — sistem hanya mengenal tabel `transactions` (`INCOME`/`EXPENSE` dengan 11 kategori pribadi), belum bisa menganalisis data bisnis umum (mis. CSV penjualan/operasional).
3. **Hasil tanya hanya sekali lewat** — jawaban tidak bisa disimpan (**Pin to Dashboard**) menjadi papan analitik yang terus ter-update.
4. **Minim interaktivitas BI** — grafik SVG statis (tidak bisa *drill-down* saat diklik) dan tidak ada ringkasan insight otomatis saat pengguna masuk.

---

## 2. Tujuan & Non-Tujuan

**Tujuan:**
1. Memposisikan **Tanya Data + Dashboard Analitik** sebagai halaman utama (`/`), memindahkan manajemen transaksi/data ke menu **Sumber Data**.
2. Memungkinkan pengguna **mengimpor data CSV** agar NL-BI dapat menjawab pertanyaan atas data bisnis nyata, bukan hanya catatan kas manual.
3. Mengubah hasil pertanyaan menjadi **aset BI persisten** (*Pin to Dashboard*, *drill-down* kategori/periode, dan ekspor laporan).

**Non-Tujuan (Menjaga Scope Tetap Ramping):**
- Tidak membangun *drag-and-drop visual query builder* atau editor SQL manual.
- Tidak membangun konektor database eksternal (MySQL/BigQuery/API bank) di iterasi ini; cukup **Import CSV** + tabel transaksi yang ada.
- Tidak mengubah kontrak keamanan inti (`QueryPlan` JSON tervalidasi + filter `user_id` di server + 0% LLM menulis SQL).

---

## 3. Inisiatif Fitur (Diurutkan dari Dampak Tertinggi)

### F1 — Pisahkan Workspace BI & Sumber Data (P0 · UX & Informasi Arsitektur)
* **Perubahan:**
  * Jadikan rute `/` fokus murni sebagai **BI Workspace**: kotak tanya NL-BI, *pinned insight cards*, dan area hasil interaktif.
  * Pindahkan tabel CRUD transaksi + Generate AI + Import CSV ke rute terpisah `/data` (**Sumber Data**) di `MainLayout`.
  * Ganti 4 kartu ringkasan kas statis (`Saldo`, `Pemasukan`, `Pengeluaran`, `Total Transaksi`) di `/` dengan **Executive Auto-Insights** (3 kartu dinamik: mis. total metrik bulan ini vs bulan lalu, kategori kontributor terbesar, dan anomali/lonjakan).
* **Alasan:** Sekali pengguna login, kesan pertama langsung berupa **alat analitik BI**, bukan buku kas.

### F2 — Pin to Dashboard & Live Insight Cards (P0 · Fitur BI Inti)
* **Perubahan:**
  * Tambahkan tombol **"Sematkan ke Dashboard"** pada setiap jawaban NL-BI (`NlQuestionRecord` / `QueryPlan`).
  * Simpan `QueryPlan` + judul kartu + tipe visualisasi (`ChartType`) di tabel baru `pinned_insights` (per `user_id`).
  * Saat dashboard `/` dibuka, semua kartu yang disematkan otomatis dieksekusi ulang lewat `ITransactionAnalyticsRepository` sehingga angkanya selalu *live* mengikuti data terbaru.
  * Pengguna bisa menghapus kartu yang disematkan (tanpa *drag-and-drop* grid layout yang rumit; cukup grid responsif 2 kolom).
* **Alasan:** Membedakan "chatbot sekali tanya" dari **Business Intelligence Dashboard** yang sesungguhnya.

### F3 — Import CSV sebagai Sumber Data Bisnis (P0 · Generalisasi Domain)
* **Perubahan:**
  * Tambahkan fitur **Import CSV** di halaman `/data` (Sumber Data): pengguna mengunggah file `.csv` (maks 5 MB), memetakan kolom minimal (`tanggal`, `deskripsi/item`, `kategori`, `nominal`, `tipe/arus`), lalu menyimpannya ke data milik `user_id`.
  * Sediakan 1 contoh dataset bisnis siap pakai (mis. *"Muat Data Contoh Penjualan UMKM"*) bagi pengguna baru agar langsung bisa mencoba pertanyaan BI tanpa mengetik transaksi satu per satu.
* **Alasan:** Aplikasi langsung bisa dipakai untuk analisis data penjualan/operasional bisnis (produk terlaris, tren omzet bulanan), bukan sekadar pengeluaran pribadi.

### F4 — Interactive Drill-Down & Perbandingan Periode yang Lebih Kaya (P1 · Eksplorasi Data)
* **Perubahan:**
  * Pada grafik batang/garis (`BiAnswerPresenter`) atau baris tabel hasil `top_n` / `group_by`, klik item kategori/periode memicu pertanyaan lanjutan otomatis (mis. klik bar `"Makanan"` → jalankan pertanyaan `"Tren harian Makanan bulan ini"`).
  * Tambahkan dukungan di `QueryPlan` untuk **breakdown ganda minimal** (mis. tren bulanan per kategori atau top-N dengan persentase kontribusi terhadap total).
* **Alasan:** Analis BI terbiasa menggali dari ringkasan ke detail (*summary → drill-down*), bukan hanya melihat gambar statis.

### F5 — Penajaman Bahasa & Persona Produk (P1 · Copywriting)
* **Perubahan:**
  * Ganti istilah yang terlalu "dompet pribadi" di UI utama (`FinanceView`, `MainLayout`) menjadi istilah BI netral:
    * *"Ringkasan & Tanya Data"* → **Workspace Analitik**
    * *"Pemasukan / Pengeluaran"* tetap didukung di level data, tetapi di prompt/contoh pertanyaan BI tampilkan juga konteks bisnis (mis. *"Omzet 3 bulan terakhir"*, *"Top 5 kategori biaya terbesar"*).
  * Tambahkan sub-judul ringkas status data di header Workspace: mis. *"Menganalisis 1.240 baris data · Terakhir diperbarui hari ini"*.

---

## 4. Dampak ke Arsitektur & Kontrak Teknis

Tetap mengikuti 5 lapisan yang ada tanpa menambah dependensi baru:

| Lapisan | Penambahan / Perubahan Minimal |
| --- | --- |
| `domain` | Entity `PinnedInsight` (`id`, `userId`, `title`, `queryPlanJson`, `createdAt`) + port `IPinnedInsightRepository`. |
| `usecase` | `PinnedInsightUseCase` (simpan, muat & eksekusi ulang via `ITransactionAnalyticsRepository`, hapus); `CsvImportUseCase` (parse & validasi CSV). |
| `adapter` | `JdbcPinnedInsightRepository` (+ tabel `pinned_insights` di `SchemaInitializer`); update `BiAnswerPresenter` untuk event klik *drill-down*. |
| `framework` | Pisah `FinanceView` menjadi **BI Workspace** (`/`) dan **DataSourceView** (`/data`); update `MainLayout` menu navigasi. |

---

## 5. Urutan Eksekusi yang Disarankan

1. **Fase 1 (Quick Win — Identitas BI Langsung Terasa):** F1 (pisah `/` jadi BI Workspace & `/data` jadi Sumber Data) + F5 (copywriting & status dataset).
2. **Fase 2 (Nilai BI Inti):** F2 (*Pin to Dashboard* dengan eksekusi ulang `QueryPlan` secara *live*) + F3 (Import CSV & tombol *"Muat Data Contoh"*).
3. **Fase 3 (Kedalaman Analitik):** F4 (*Interactive drill-down* pada grafik/tabel).

---

## 6. Kriteria Sukses

* Pengguna baru bisa masuk, klik **"Muat Data Contoh"** atau unggah CSV, bertanya dalam bahasa Indonesia, lalu menyematkan 3 grafik/metrik ke halaman utama dalam **< 2 menit**.
* Halaman `/` tidak lagi menampilkan form input/edit transaksi kas.
* Seluruh tes keamanan (`NlBiSecurityAndAccuracyTest`) dan ambang **JaCoCo 100%** untuk logika non-UI tetap hijau.
