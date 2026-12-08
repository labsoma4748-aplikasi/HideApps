# Launcher Aman — Penyembunyi Aplikasi Android

## Build
1. Buka folder `HideApps` di Android Studio (Ladybug atau lebih baru).
2. Tunggu Gradle sync, lalu **Build > Build APK(s)**.
3. Install APK ke HP.

## Layar utama
- Latar memakai wallpaper LABSOMA. Dok kaca 4 aplikasi di paling bawah (ikon bisa diseret masuk/keluar dok).
- Di atas tampil **tanggal Hijriah** lalu **Jam Wis (Istiwa')** Sidogiri format 12 jam (12:00 = zawal)
  dengan detik bergulir dan tulisan WIS (font Nunito, diunduh otomatis saat build). Tanggal Hijriah
  yang berganti saat maghrib ("Malam Jum'at, ..."). Jika tanggal berbeda dengan ketetapan
  setempat, atur di Pengaturan → **Koreksi Tanggal Hijriah** (−2..+2 hari).
- **Atur posisi ikon:** tekan lama ikon lalu seret ke kotak mana saja (bisa ditukar dengan ikon lain).
- **Info aplikasi:** tekan lama ikon lalu seret ke tombol "Info aplikasi" yang muncul di atas.

## Cara pakai
1. Buka aplikasi, tekan tombol Home, pilih **Launcher Aman** sebagai launcher default ("Selalu").
2. Ketuk **jam** di layar utama **5x cepat** → buat PIN → pilih aplikasi yang disembunyikan
   (atau tekan **Sembunyikan Semua**).
3. Untuk memunculkan lagi: ketuk jam 5x → PIN → matikan switch / **Tampilkan Semua**.

## Kunci aplikasi
1. Ketuk jam 5x → PIN → nyalakan switch **Kunci** pada aplikasi yang ingin dikunci (atau **Kunci Semua**).
2. Tekan **Aktifkan Kunci** → Aksesibilitas → nyalakan **Kunci Aplikasi (Launcher Aman)**.
   Di Android 13+, jika tombolnya abu-abu: Pengaturan → Aplikasi → Launcher Aman → menu ⋮ →
   **Izinkan setelan terbatas**, lalu ulangi.
3. Saat aplikasi terkunci dibuka (dari mana saja), layar PIN akan muncul. Aplikasi terkunci lagi
   setelah Anda kembali ke Home, pindah aplikasi, atau layar mati.

Tips: kunci juga aplikasi **Pengaturan** agar orang lain tidak bisa mematikan layanan kunci
atau menghapus aplikasi ini.

## Mode Kiosk (tidak bisa swipe atas/bawah/samping)
Ketuk jam 5x → PIN → **Mode Kiosk ON/OFF**. Untuk keluar, lakukan hal yang sama.
- **Dengan Device Owner (disarankan):** status bar, panel notifikasi, gesture/tombol Home & Recent
  mati total. Launcher ini jadi Home permanen. Aplikasi yang tidak disembunyikan tetap bisa dibuka.
- **Tanpa Device Owner:** memakai fitur "Sematkan aplikasi" (App pinning). Aktifkan dulu di
  Pengaturan → Keamanan → Sematkan aplikasi, dan nyalakan "Minta PIN sebelum melepas sematan".
  Di mode ini hanya halaman launcher yang bisa dipakai (aplikasi lain tidak bisa dibuka).
Siapkan semua izin (launcher default, Aksesibilitas) SEBELUM menyalakan Mode Kiosk,
karena halaman Pengaturan tidak bisa dibuka selama kiosk aktif.

## Mode Device Owner (opsional, penyembunyian total)
Di mode biasa aplikasi hanya hilang dari launcher ini. Untuk menyembunyikan di level sistem
(hilang dari semua launcher, daftar aplikasi, notifikasi dan tidak bisa dijalankan),
jadikan aplikasi ini Device Owner via ADB. Syarat: **hapus semua akun** (Google, Samsung, dll.)
dari HP terlebih dahulu, lalu:

    adb shell dpm set-device-owner id.hideapps/.AdminReceiver

Di mode ini "Sembunyikan Semua" tidak menyembunyikan aplikasi Pengaturan.
Untuk melepas Device Owner: Tampilkan Semua dulu, lalu uninstall lewat ADB
setelah `adb shell dpm remove-active-admin id.hideapps/.AdminReceiver`
(hanya berhasil pada build debug/testOnly) atau factory reset.
