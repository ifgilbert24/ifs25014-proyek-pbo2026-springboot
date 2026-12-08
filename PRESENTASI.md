# Contekan Presentasi: Natural Language Business Intelligence (NL-BI)

Tech stack: **Java 25** · **Spring Boot 4.1.2** · **Vaadin 25.3.4** · **PostgreSQL / JDBC** · **OpenAI-compatible API**

---

## 1. Pembukaan (15 Detik)

**Ngomongnya:**
> "Proyek ini adalah aplikasi pencatat keuangan pribadi (**Cashflow**) yang sudah di-upgrade dengan **NL-BI (Natural Language Business Intelligence)**. Jadi user tinggal nanya pakai bahasa Indonesia biasa—seperti *'berapa pengeluaran makan bulan ini dibanding bulan lalu?'*—dan sistem langsung kasih jawabannya dalam bentuk **angka, tabel, atau grafik**, tanpa perlu bikin filter atau query SQL sendiri."

---

## 2. Masalah & Solusinya

**Ngomongnya:**
> "Aplikasi Cashflow yang lama baru punya fitur AI satu arah: dari teks jadi transaksi. Kalau mau analisis data, user masih harus filter dan hitung manual. Di sini kami tambahkan arah sebaliknya: dari data transaksi jadi wawasan instan."

* **Dulu:** Cuma ada 4 kartu total keseluruhan, belum ada kategori, belum ada grafik tren atau perbandingan bulan.
* **Sekarang:** Ada **11 kategori transaksi** baku, dan fitur **Tanya Data NL-BI** untuk agregasi, perbandingan 2 periode, *Top-N*, dan grafik tren.
* **Dulu:** Admin cuma bisa lihat transaksi satu user (*read-only*).
* **Sekarang:** Admin punya halaman **Analitik NL-BI (`BiAdminView`)** untuk pantau performa AI tanpa bisa mengintip data pribadi user.

---

## 3. Fitur yang Bisa Dipamerin

**Ngomongnya:**
> "Di aplikasi ini ada dua peran: **User biasa** untuk catat dan tanya data keuangannya, dan **Admin** untuk memantau kesehatan sistem NL-BI."

**Fitur User:**
* **Catat Keuangan & Generate AI:** Tambah/ubah/hapus transaksi, pilih 11 kategori, upload bukti gambar (maks 5 MB), dan *Generate AI* dari teks bebas.
* **Tanya Data NL-BI:** Ketik pertanyaan (maks 500 karakter) atau klik **5 contoh pertanyaan** siap pakai.
* **Percakapan Lanjutan (*Follow-up*):** Bisa tanya berlanjut dalam satu sesi, atau klik **Percakapan Baru** untuk reset.
* **Hasil Lengkap & Transparan:** Muncul ringkasan kalimat, tabel, **grafik batang/garis SVG**, tombol **"Lihat cara menghitung"**, dan tombol **Ekspor CSV**.
* **Riwayat & Feedback:** Simpan hingga 50 riwayat pertanyaan (bisa tanya ulang/hapus) serta rating **Berguna / Kurang Tepat**.

**Fitur Admin (`BiAdminView`):**
* Pantau **Total Pertanyaan, Tingkat Gagal, Latensi Rata-rata & P95, Kepuasan Positif**, dan pemakaian model AI.
* **Privasi terjaga:** Isi pertanyaan dan nominal transaksi user **tidak ditampilkan** di halaman Admin.

---

## 4. Cara Kerja AI-nya (Bagian Paling Daging)

**Ngomongnya:**
> "Kunci utama arsitektur kami: **AI tidak pernah disuruh bikin SQL dan tidak pernah menghitung angka.** AI cuma bertugas menerjemahkan kalimat user jadi rencana JSON terstruktur, lalu database PostgreSQL yang menghitung angkanya. Jadi **0% halusinasi angka**."

Alur di belakang layar:

1. **User bertanya** di halaman utama (maks 500 karakter)
   ↓
2. **Cek Rate Limit & Cache** di `NlBiUseCase` (batas **20 pertanyaan/menit/user**; kalau pertanyaan sama sudah ada di cache, langsung pakai)
   ↓
3. **Susun Rencana (`IBiPlannerService`)** — `OpenAiBiPlanner` mengubah pertanyaan jadi **JSON `QueryPlan`** (bukan SQL) dengan 6 *intent*: `aggregate`, `compare_periods`, `top_n`, `trend`, `clarify`, atau `out_of_scope`
   ↓
4. **Validasi Whitelist (`QueryPlanValidator`)** — cek metrik (`sum`/`avg`/`count`/`min`/`max`), rentang tanggal (maks 5 tahun), dan batas *Top-N* (`1..50`)
   ↓
5. **Eksekusi SQL Aman** — database PostgreSQL menjalankan query terparameter dengan filter wajib `WHERE user_id = ?` dari sesi login
   ↓
6. **Tampilkan & Catat Log** — hasil diformat jadi teks, grafik SVG, dan CSV; metrik durasi & status dicatat ke tabel `nl_questions`

---

## 5. Arsitektur & Konsep PBO

**Ngomongnya:**
> "Secara struktur, kami pakai **Clean Architecture** dengan 5 lapisan supaya logika bisnis terpisah rapi dari database dan tampilan, sekaligus gampang dites."

**5 Lapisan Aplikasi:**
* **`domain`:** Entity, Java `record` (`QueryPlan`), exception, dan interface/port (`IBiPlannerService`).
* **`usecase`:** Logika bisnis inti (`NlBiUseCase`, `QueryPlanValidator`).
* **`adapter`:** Penghubung ke luar (JDBC PostgreSQL, `OpenAiBiPlanner`, `InMemoryBiPlanner`, Presenter SVG/CSV).
* **`framework`:** Tampilan Vaadin (`FinanceView`, `BiAdminView`) dan sesi login (`AuthSession`).
* **`config`:** Pusat perakitan semua komponen dan dependency (`AppConfig`).

**Nilai Plus Konsep PBO:**
* **Abstraksi & Polimorfisme:** `NlBiUseCase` hanya kenal interface `IBiPlannerService`. Di `AppConfig`, implementasinya otomatis pakai `OpenAiBiPlanner` kalau API key ada, atau fallback ke `InMemoryBiPlanner` kalau key kosong.
* **Dependency Inversion:** Lapisan `usecase` tidak bergantung ke library JDBC, HTTP client, maupun Vaadin.
* **Enkapsulasi & Immutability:** Data rencana query dan hasil memakai Java `record` yang *immutable*, dengan validasi terpusat.

---

## 6. Keamanan & Kualitas Kode (Nilai Plus)

**Ngomongnya:**
> "Selain fiturnya jalan, proyek ini juga kami kunci keamanannya dan sudah melewati standar testing ketat."

* **Isolasi Data User:** `user_id` selalu diambil dari `AuthSession` di server. Kalau output AI mencoba menyisipkan `user_id` orang lain, sistem mengabaikannya.
* **Anti SQL Injection & Perintah Tulis:** AI tidak boleh buat SQL, dan perintah ubah/hapus/tambah data lewat kotak tanya langsung ditolak (`out_of_scope`).
* **Privasi ke LLM:** Yang dikirim ke API AI cuma pertanyaan, tanggal/zona waktu, dan daftar nama kategori—**deskripsi dan nominal transaksi tidak pernah dikirim**.
* **Coverage 100% & Uji Akurasi:** Wajib lolos **JaCoCo 100% coverage** (non-UI) saat build, dan diuji di `NlBiSecurityAndAccuracyTest` (0 kebocoran lintas-user + akurasi **>= 90%** pada 100 pertanyaan berlabel).
* **CI/CD Otomatis:** Pipeline **Jenkins** sudah terpasang dengan scan keamanan **Trivy** dan analisis kualitas **SonarQube**.

---

## 7. Urutan Live Demo (3 Menit)

1. **Login sebagai `USER`** — tunjukkan halaman utama (kartu ringkasan + daftar transaksi berkategori).
2. **Generate AI (opsional cepat)** — masukkan satu kalimat transaksi bebas untuk tunjukkan AI satu arah (teks jadi data).
3. **Tanya Data NL-BI (coba 3 pertanyaan ini):**
   * `"Berapa total pengeluaran makanan bulan ini?"` *(hasil angka)*
   * `"Bandingkan pengeluaran bulan ini dengan bulan lalu"` *(perbandingan + selisih %)*
   * `"Pengeluaran per kategori bulan ini"` *(grafik batang SVG + tabel)*
4. **Klik "Lihat cara menghitung" & Ekspor CSV** — buktikan transparansi query, lalu klik rating jempol.
5. **Login sebagai `ADMIN`** — buka menu **Analitik NL-BI** (`BiAdminView`) untuk pamer statistik latensi P95 & rating tanpa bocornya data user.

---

## 8. Jawaban Cepat kalau Ditanya Dosen (Q&A)

* **"Kenapa nggak suruh AI bikin SQL langsung aja?"**
  > Karena berbahaya (rawan SQL injection, error sintaks, dan bisa bocor ke data user lain). Pakai JSON `QueryPlan` + validator jauh lebih aman dan terukur.

* **"Gimana kalau AI-nya halusinasi atau salah hitung uangnya?"**
  > Tidak mungkin salah hitung, karena AI di sini tidak pernah menghitung uang. Semua `SUM`, `AVG`, `COUNT`, `MIN`, `MAX` dihitung langsung oleh PostgreSQL.

* **"Gimana kalau ada user iseng pakai prompt injection buat ngintip data user lain?"**
  > Tidak akan tembus. Filter `WHERE user_id = ?` dikunci oleh `AuthSession` di server, bukan dari teks AI. Skenario ini juga sudah kami buktikan lewat unit test khusus (`NlBiSecurityAndAccuracyTest`).

* **"Kalau API OpenAI-nya lagi mati atau nggak punya API key gimana?"**
  > Fitur catat keuangan tetap jalan normal. Dan kalau konfigurasi OpenAI belum diisi, aplikasi otomatis memakai `InMemoryBiPlanner` sebagai cadangan.

* **"Di mana penerapan PBO-nya?"**
  > Paling jelas di pemisahan 5 layer *Clean Architecture*: interface `IBiPlannerService` yang polimorfik (`OpenAiBiPlanner` vs `InMemoryBiPlanner`), *Dependency Inversion* di `AppConfig`, dan enkapsulasi data pakai Java `record`.
