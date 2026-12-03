# Launcher Aman — Penyembunyi Aplikasi Android

## Build
1. Buka folder `HideApps` di Android Studio (Ladybug atau lebih baru).
2. Tunggu Gradle sync, lalu **Build > Build APK(s)**.
3. Install APK ke HP.

## Cara pakai
1. Buka aplikasi, tekan tombol Home, pilih **Launcher Aman** sebagai launcher default ("Selalu").
2. Ketuk **jam** di layar utama **5x cepat** → buat PIN → pilih aplikasi yang disembunyikan
   (atau tekan **Sembunyikan Semua**).
3. Untuk memunculkan lagi: ketuk jam 5x → PIN → matikan switch / **Tampilkan Semua**.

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
