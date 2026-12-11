# Kana Meira v1.2.0 (Minecraft Java 1.21.11 • Fabric • Zalith Launcher)

Mod utilitas & kosmetik ringan mandiri (**1 file `.jar` tunggal tanpa aplikasi eksternal**) untuk Minecraft Java **1.21.11** yang dioptimalkan khusus agar hemat RAM dan lancar di **Zalith Launcher**.

## Fitur Utama
* **YT Music Terpadu (Tanpa Login & Login Opsional):** Menggabungkan pencarian lagu YT Music dan audio/podcast YouTube dalam satu tab lengkap dengan cover art thumbnail, antrean lagu, dan lirik sinkron real-time (LRCLIB).
* **Live Audio (TikTok LIVE & YouTube Live):** Mendengarkan audio siaran langsung TikTok LIVE (`@username` / link live) maupun YouTube Live menggunakan plugin FFmpeg launcher (`-vn` audio-only) dengan indikator `● LIVE` berdenyut di Dynamic Island.
* **Dynamic Island / Notch HUD Lengkap:**
  * 2 bentuk tampilan (**Island** kapsul melayang & **Notch** poni atas) serta mode **Karaoke** dan **Simple**.
  * Menampilkan **Persentase Baterai HP**, **Jam**, **Ping**, **FPS**, **Koordinat XYZ**, dan status **LIVE**.
  * Saat membuka **Menu Chat**, Dynamic Island melebar menampilkan kontrol sentuh (`⏮`, `⏯`, `⏭`, `Mute`, `Hub`) dan tombol cepat untuk menampilkan/menyembunyikan foto yang di-pin.
* **Galeri Foto Lokal & Pin Overlay HUD:** Membaca langsung foto `.png` / `.jpg` dari `.minecraft/screenshots/` dan `.minecraft/kanameira/photos/`, dapat di-pin ke layar saat membangun, serta diatur tampil/sembunyinya khusus lewat Menu Chat.
* **Pinterest (Render 2 Tahap Hemat RAM):** Pencarian inspirasi build/skin dengan grid thumbnail ringan (`236x`) dan preview detail HD (`736x`) yang bisa langsung disimpan ke galeri lokal.
* **Minecraft Wiki Lengkap + Cache Offline:** Mencari resep crafting, item, mob, biome, dan struktur langsung dari `minecraft.wiki` dan menyimpannya otomatis ke `.minecraft/kanameira/wiki_cache/` untuk akses offline.
* **Cosmetic 3D Vanilla Mob (Semua Mob Kecil + Varian Baby Mob Besar):** Axolotl (5 varian warna asli), Allay, Parrot, Bee, Slime, Magma Cube, Rabbit, Frog, Bat, serta Baby Pig, Baby Zombie, Baby Cow, Baby Wolf, Baby Fox, dan Baby Cat dengan 4 pilihan posisi (`HEAD`, `SHOULDER_LEFT`, `SHOULDER_RIGHT`, `ORBIT`).

## Cara Compile Menjadi File `.jar` Lewat GitHub (Dari HP)
1. Ekstrak seluruh isi `KanaMeira-1.21.11-GitHub-v6.zip`.
2. Unggah seluruh isi folder hasil ekstrak ke repositori **GitHub** kamu (pastikan `.github/workflows/build.yml`, `build.gradle`, `libs/`, dan `src/` ikut terunggah).
3. Buka tab **Actions** di repositori GitHub, jalankan workflow **Build Kana Meira JAR (1.21.11)**, lalu unduh artefak **KanaMeira-1.21.11-Fabric** (`KanaMeira-1.21.11-1.2.0.jar`).

## Tombol Kontrol di Game
* **`M`** — Membuka menu utama **Kana Meira**
* **`K`** — Mengganti **Cosmetic Companion** secara cepat (gunakan `F5` untuk melihat tampilan orang ketiga)
