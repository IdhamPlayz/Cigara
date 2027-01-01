# Cigara POS

Aplikasi kasir (POS) kafe berbasis Android (**Kotlin + Jetpack Compose**) dengan dukungan mode offline, sinkronisasi cloud, dan Panel Admin.

## Fitur Utama
- Kasir POS (Dine-In / Takeaway, diskon, pajak/PB1, catatan pesanan)
- Open Bill & Split Bill (pilih item / bagi rata)
- Pembayaran Tunai, Transfer/Debit, & upload **QRIS toko sendiri**
- Cetak & pratinjau struk thermal (kustomisasi kop & footer)
- Manajemen menu, HPP, & stok menipis
- Laporan omzet, pengeluaran, laba bersih, & grafik 7 hari
- Mode offline lokal & sinkronisasi Cloud multi-device (PIN & Gmail)
- Panel Admin (pantau cabang, kunci perangkat jarak jauh, reset PIN, voucher, & backup CSV)

## Teknologi
- Kotlin, Jetpack Compose, Material 3
- MVVM (`ViewModel`, `StateFlow`, Coroutines & Flow)
- Firebase Auth (Google Sign-In / Credential Manager) & Cloud Firestore
- DataStore Preferences, Coil, Android Photo Picker
- GitHub Actions (build & release APK otomatis)

## Keamanan
- Firestore Security Rules (default-deny & pembatasan akses per toko/Admin)
- Tanpa hardcoded API key atau kunci rilis di repositori (pakai GitHub Secrets)
- Upload gambar tanpa izin baca penyimpanan luas

## Build
```bash
git clone https://github.com/IdhamPlayz/Cigara.git
cd Cigara
./gradlew :app:assembleDebug
```
*(Tambahkan `app/google-services.json` milik Anda dan deploy `firestore.rules` sebelum menjalankan.)*
