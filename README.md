# RemoteKu

Remote untuk STB/Android TV yang sudah root (Magisk), dikendalikan dari HP lewat Wi-Fi rumah.

- **HP:** APK `RemoteKu`
- **STB:** modul Magisk `remoteku` (tidak perlu APK di STB)

## Fitur

- Remote: D-pad, Home, Kembali, Menu, volume, channel, media, angka, Power (tahan 1 detik), Assistant
- Touchpad mouse: geser = kursor, ketuk = klik, dua jari = scroll, tahan = klik tahan
- Keyboard real-time (huruf Latin, angka, simbol; tanpa emoji)
- Gamepad dengan dua stik analog
- Pengelola file `/sdcard`: unggah, unduh, ganti nama, hapus, buat folder, pasang APK
- Pintasan aplikasi, buka link, sleep timer, log
- Cari STB otomatis, cek versi modul dan APK

Fitur tertentu (mouse, gamepad, Assistant, Power) tergantung dukungan ROM STB.

## Syarat

- STB root dengan Magisk
- HP dan STB di jaringan Wi-Fi/LAN yang sama
- Akun GitHub untuk build lewat Actions

## Build

Setiap push menjalankan GitHub Actions. Unduh hasilnya di tab **Actions**:

| Artifact | Isi | Dipasang di |
|---|---|---|
| `remoteku-apk` | file zip berisi APK (ekstrak dulu) | HP |
| `remoteku-module` | zip modul (**jangan diekstrak**) | STB |

Commit tanpa build: tambahkan `[skip ci]` pada pesan commit.

## Pasang modul di STB

### 1. Buat PIN

PIN minimal 6 angka. Buat **sebelum** memasang modul, lewat terminal di STB (ganti `493817` dengan PIN-mu):

```bash
su -c 'echo 493817 > /sdcard/remoteku_pin.txt'
```

Bisa juga dengan file manager: buat file `remoteku_pin.txt` di penyimpanan internal, isinya hanya angka PIN.

### 2. Pasang

1. Magisk > Modul > Pasang dari penyimpanan > pilih zip `remoteku-module`.
2. Reboot.

Saat dipasang, PIN disalin ke `/data/adb/remoteku/pin` dan file di `/sdcard` dihapus.

### Ganti PIN

Buat lagi `remoteku_pin.txt`, **pasang ulang zip modul**, lalu reboot. Reboot saja tidak cukup.

## Sambungkan dari HP

1. Pasang APK, buka RemoteKu.
2. Tekan **Cari STB otomatis**, atau isi IP STB.
3. Masukkan PIN, tekan **Sambungkan**.

5 kali PIN salah akan mengunci akses selama 5 menit.

## Log dan masalah umum

Lihat log lewat **Setelan > Lihat log** di HP, tombol **Action** pada modul di Magisk, atau file `/data/adb/remoteku/log.txt`.

| Masalah | Yang dicek |
|---|---|
| STB tidak ditemukan | Wi-Fi sama, modul aktif, STB sudah reboot |
| Tidak terjangkau | IP benar, matikan VPN di HP, matikan AP isolation di router |
| Port bentrok | Uninstall APK RemoteKu lama di STB |
| Mouse/gamepad tidak muncul | `su -c 'ls -l /dev/uinput'`, lalu lihat log |
| Versi beda | Pasang APK dan modul dari build yang sama |

## Kunci tanda tangan APK (opsional)

Supaya APK baru bisa menimpa yang lama, buat kunci tetap sekali saja lalu commit (repo sebaiknya private):

```bash
pkg install openjdk-17
keytool -genkeypair -keystore app/debug.keystore -storepass android -keypass android -alias androiddebugkey -keyalg RSA -validity 10000 -dname "CN=RemoteKu"
```

## Struktur repo

```
app/                    APK HP (UI: app/src/main/assets/remote.html)
module/src/Daemon.java  server di STB, port 8899
module/src/vinput.c     keyboard, mouse, gamepad virtual
module/zip/             berkas modul Magisk
.github/workflows/      build APK dan modul
```

Saat menaikkan versi, samakan `VERSION` di `Daemon.java`, `APPV` di `remote.html`, `versionName` di `app/build.gradle`, dan `module.prop`.

## Keamanan

Koneksi tidak terenkripsi dan modul berjalan sebagai root. Pakai hanya di jaringan rumah, jangan buka port 8899 ke internet. Hapus atau nonaktifkan modul lewat Magisk jika tidak dipakai.
