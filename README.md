# Cigara POS

Aplikasi kasir (**Point of Sale**) berbasis Android untuk operasional kafe dan restoran modern, dirancang dengan dukungan **offline-first**, sinkronisasi **cloud real-time**, pembayaran **QRIS toko mandiri**, serta **Panel Admin** untuk pemantauan cabang dan kontrol akses jarak jauh.

> **Platform:** Android (Min SDK 24 • Target SDK 36)  
> **Bahasa & UI:** Kotlin • Jetpack Compose • Material Design 3  
> **Arsitektur:** MVVM + Repository Pattern (`StateFlow`, Coroutines & Flow)

---

## Ringkasan Proyek

**Cigara POS** dibangun untuk menjawab kebutuhan operasional kafe sehari-hari: kasir tetap bisa melayani pesanan dengan cepat bahkan saat koneksi internet tidak stabil, sementara pemilik usaha dapat memantau penjualan, mengelola menu/stok, dan mengendalikan akses perangkat kasir dari satu Panel Admin.

---

## Fitur Utama

### Operasional Kasir (POS)
- **Katalog Menu Cepat:** Filter kategori (*Kopi, Non-Kopi, Makanan Berat, Camilan*), pencarian real-time, badge stok menipis, dan dukungan foto menu.
- **Dine-In & Takeaway:** Input nomor meja, catatan khusus per item, serta pengaturan diskon (`%` atau nominal) dan pajak/PB1 otomatis.
- **Open Bill (Simpan Pesanan):** Menyimpan pesanan meja yang belum dibayar dan melanjutkannya kembali kapan saja.
- **Split Bill:** Pembagian tagihan **per item** maupun **bagi rata** ke beberapa struk dalam satu checkout.
- **Pembayaran Multi-Metode:**
  - **Tunai:** Rekomendasi tombol nominal cepat (*Uang Pas* & pembulatan otomatis) beserta perhitungan kembalian.
  - **QRIS Toko Sendiri:** Pemilik kafe dapat mengunggah gambar QRIS langsung dari galeri (tanpa izin penyimpanan berlebih) dengan kompresi otomatis, sinkronisasi cloud, dan mode **ketuk untuk perbesar**.
  - **Transfer / Debit:** Pencatatan pembayaran non-tunai.
- **Struk Thermal & Uji Cetak:** Pratinjau struk thermal 58mm/80mm dengan kustomisasi kop toko, alamat, nomor telepon, dan catatan footer.

### Manajemen & Laporan
- **Manajemen Menu & HPP:** Kelola harga modal (HPP), harga jual, ketersediaan, stok, dan foto menu.
- **Laporan Keuangan:** Ringkasan omzet, HPP, pengeluaran operasional, laba bersih, produk terlaris, serta grafik tren penjualan 7 hari terakhir (filter harian, mingguan, bulanan, & rentang tanggal khusus).
- **Riwayat Transaksi:** Status sinkronisasi per transaksi, cetak ulang struk, serta penghapusan satuan maupun massal.

### Multi-Device, Sinkronisasi & Panel Admin
- **Kasir Utama Cloud Multi-Device:** Beberapa perangkat kasir dapat berbagi data menu, stok, transaksi, pengeluaran, QRIS, dan PIN secara real-time menggunakan akun Google yang diizinkan Admin.
- **Mode Offline & Auto-Sync:** Antrian transaksi lokal saat jaringan terputus yang otomatis tersinkron ke server ketika koneksi kembali.
- **Kunci PIN Harian & Sinkronisasi PIN:** Proteksi layar kasir dengan PIN 4–6 angka yang tersinkron lintas perangkat dan dapat di-reset dari Panel Admin.
- **Panel Admin Terpisah:**
  - Monitoring performa penjualan & metode pembayaran tiap cabang secara live.
  - Manajemen daftar email kasir yang diizinkan masuk ke **Kasir Utama Cloud**.
  - Kontrol lisensi, voucher aktivasi sekali pakai, dan **kunci/buka akses jarak jauh** (Remote Lock/Suspend).
  - Ekspor backup data ke format **CSV**.

---

## Teknologi & Library

| Kategori | Teknologi |
|---|---|
| Bahasa | Kotlin |
| UI Framework | Jetpack Compose, Material Design 3, Adaptive Layout (`NavigationBar` / `NavigationRail`) |
| Arsitektur & State | MVVM, `ViewModel`, `StateFlow`, `collectAsStateWithLifecycle`, Kotlin Coroutines & Flow |
| Navigasi | Navigation Compose |
| Backend & Database | Firebase Authentication, Cloud Firestore (real-time listeners + offline persistence) |
| Autentikasi | Google Sign-In via Jetpack **Credential Manager** |
| Penyimpanan Lokal | DataStore Preferences (PIN config & Open Bills), Local JSON Repository (mode offline) |
| Media & Gambar | Android Photo Picker (`PickVisualMedia`), Coil |
| CI/CD | GitHub Actions (build & publish APK otomatis ke GitHub Releases) |

---

## Arsitektur Aplikasi

```text
app/src/main/java/com/example/
├── MainActivity.kt              # Root navigasi adaptif, auth routing, & gate PIN/lisensi
├── model/                       # Data models (PosModels, AdminBranchSummary) & formatter
├── data/
│   ├── PosDataSource.kt         # Kontrak abstraksi data layer (Cloud / Local)
│   ├── CigaraRepository.kt      # Implementasi Cloud Firestore & kontrol Admin
│   ├── LocalPosRepository.kt    # Implementasi offline lokal (singleton JSON persistence)
│   ├── FirestoreProvider.kt     # Inisialisasi terpusat instance Firestore
│   ├── PinPreferencesManager.kt # Manajemen hash PIN & sinkronisasi versi PIN
│   ├── QrisImageCodec.kt        # Kompresi & decode aman gambar QRIS
│   ├── OpenBillManager.kt       # Persistensi Open Bill per perangkat/toko
│   └── NetworkMonitor.kt        # Pemantauan status koneksi real-time
├── viewmodel/
│   └── PosViewModel.kt          # State management, kalkulasi POS, laporan, & aksi Admin
└── ui/                          # Layar Compose (Auth, POS, SplitBill, Menu, Reports, History, Settings, Admin)
```

---

## Keamanan & Reliability

- **Default-Deny Firestore Security Rules (`firestore.rules`):** Setiap koleksi diisolasi berdasarkan kepemilikan toko, akses Admin diverifikasi lewat token email terverifikasi di sisi server, dan akses *Kasir Utama Multi-Device* hanya terbuka untuk Gmail terverifikasi yang didaftarkan Admin.
- **Validasi Server-Side untuk Lisensi & Voucher:** Pembukaan kunci dan perpanjangan masa aktif Cloud diverifikasi secara atomik di sisi server terhadap dokumen voucher sekali pakai milik toko tersebut, sehingga tidak dapat dimanipulasi dari klien.
- **Tanpa Hardcoded Secret:** Kredensial build dan signing rilis (`RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`) dikelola melalui **GitHub Secrets / environment variables**, bukan disimpan di repositori. File kunci rilis (`*.jks`, `*.keystore`) dan `.env` dikecualikan lewat `.gitignore`.
- **Zero-Permission Media Selection:** Upload foto menu dan gambar QRIS memakai Android Photo Picker bawaan tanpa meminta izin baca penyimpanan luas.
- **Anti-Tamper Clock:** Validasi masa aktif langganan menggunakan sinkronisasi timestamp server Firebase (`FieldValue.serverTimestamp()`).

---

## Menjalankan Proyek Secara Lokal

1. Clone repositori:
   ```bash
   git clone https://github.com/IdhamPlayz/Cigara.git
   cd Cigara
   ```
2. Buka proyek menggunakan **Android Studio** (JDK 21 / Gradle 9.3.1).
3. Tambahkan konfigurasi Firebase Anda sendiri di `app/google-services.json`, aktifkan **Authentication (Google)** dan **Cloud Firestore**.
4. Deploy aturan keamanan database:
   ```bash
   firebase deploy --only firestore:rules
   ```
5. Jalankan aplikasi ke emulator atau perangkat Android melalui Android Studio, atau build APK via CLI:
   ```bash
   ./gradlew :app:assembleDebug
   ```

### CI/CD (GitHub Actions)
Workflow di `.github/workflows/build-apk.yml` secara otomatis membangun APK dan mengunggahnya ke tab **Artifacts** serta **GitHub Releases** pada setiap push ke branch `main`/`master` atau tag `v*`. Konfigurasikan `GOOGLE_SERVICES_JSON` (dan opsional keystore rilis) pada menu **Settings > Secrets and variables > Actions**.

---

## Screenshot

> *Tambahkan 3–4 tangkapan layar aplikasi di sini (Layar Login, Kasir POS, QRIS Checkout, Laporan, & Panel Admin) untuk melengkapi tampilan portofolio.*

---

## Lisensi & Catatan

Proyek ini dibuat sebagai portofolio pengembangan aplikasi Android end-to-end (UI/UX, manajemen state, database cloud & offline-first, keamanan backend, dan otomatisasi rilis).
