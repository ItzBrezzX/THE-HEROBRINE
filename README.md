# The Herobrine — by KingBrezz  (Minecraft 26.2, Fabric)

Mod horor: Herobrine menguntit, menghilang, memadamkan obor, mengubah siang jadi malam, menerobos block.

## Status (baca dulu)
- Target **Minecraft 26.2**, Fabric Loader 0.20+, Fabric API 0.161.0+26.2, **Java 25**. Nama kelas = nama resmi Mojang (26.x tanpa obfuscation).
- Kode ditulis **tanpa compiler** (sandbox tanpa internet) dan memakai API 26.x yang dicek lewat dokumentasi Fabric, bukan lewat build.
  Sintaks sudah dicek, tapi nama method/kelas bisa saja meleset. Kalau `gradle build` error, kirim lognya.
- Versi 1.21.1 (Yarn) tetap ada di zip terpisah, tanpa fitur baru.

## Build
- Tanpa install apa pun: upload folder ini ke repo GitHub -> tab **Actions** -> `build` -> unduh artifact `the-herobrine-26.2`.
- Lokal: Java 25 + Gradle 9.5.1 -> `gradle build` -> `build/libs/the-herobrine-2.0.0.jar` (bukan `-sources`). Taruh di `mods` bersama Fabric API.

## Perintah tes (perlu OP)
`/herobrine <event>` — jalankan satu event pada dirimu. `/herobrine clear` — hapus semua Herobrine.
`/herobrine config enabled <true|false>` · `config breaking <true|false>` · `config ambience <true|false>` · `config intensity <10-1000>`
(juga bisa edit `config/the_herobrine.json`).

Setiap kemunculan Herobrine (watch, stalk, behind, rush) didahului **sound tanda-tanda** (`omen_calm` / `omen_danger`), lalu dia muncul
2,5–7 detik kemudian dengan sound `appear`. Jadi `/herobrine watch` pun tidak langsung memunculkannya.

## Event (tiap pemain punya "dread timer": event pertama 2,5–5 menit setelah join, makin sering sampai ~1,5 menit)
| Event | Mulai menit | Efek |
|---|---|---|
| watch | 0 | berdiri jauh & menatap. Kalau kamu menatapnya: dia **teleport ke depanmu dan langsung hilang (tanpa delay)** dengan **suara death Enderman** + partikel portal, dan kamu kena **Darkness + Nausea 3 detik** dan **Wither 4 detik**. Wither dilewati kalau darahmu ≤ 2 hati. Kalau didekati: hilang biasa |
| ambient | 0 | dengung, detak jantung, bisikan, lonceng jauh, jeritan jauh |
| cave_sfx | 0 | SFX acak saat kamu di goa (5 varian, **file audio kamu isi sendiri**) |
| footsteps | 2 | 8 langkah mendekat dari belakang, lalu sunyi |
| torches | 5 | 1–3 obor/lentera/api unggun dekatmu padam (yang tidak sedang kamu lihat) |
| knock | 5 | tiga ketukan dari dekat |
| chat | 8 | `<Herobrine> behind you` dst. di chat |
| fake_join | 8 | "Herobrine joined the game" (kadang lalu "left the game") |
| breath | 10 | napas tepat di belakangmu |
| doors | 10 | pintu kayu dekatmu terbuka/tertutup sendiri |
| house_doors | 6 | **hanya di rumah**: 2–3 pintu acak terbuka/membanting tutup satu per satu |
| house_glass | 8 | **hanya di rumah**: kaca/jendela yang tidak kamu lihat pecah sendiri (kadang dua) |
| fake_mob | 12 | desis creeper/erangan zombie di belakangmu, tapi tidak ada apa-apa |
| time | 14 | siang jadi malam seketika (juga saat kamu sedang mining), lalu dia muncul. **3× lebih sering saat kamu di dalam rumah** |
| thunder | 14 | guntur jauh di langit cerah |
| stalk | 16 | mengikuti; hanya bergerak saat kamu tidak melihat, membeku kalau ditatap (ditatap dari dekat lama-lama = efek yang sama dengan watch) |
| darkness | 18 | efek Darkness + detak jantung |
| behind | 18 | muncul 4–6 blok di belakangmu; menoleh = jumpscare |
| fake_error | 22 | kotak error palsu "The Herobrine has stopped working" |
| rush | 35 | berlari menembus block lalu jumpscare |

Dia tidak pernah muncul di dalam pandanganmu, tidak disimpan ke world, hilang kalau dipukul.
Tidak pernah merusak bedrock, container, cairan, atau block sekeras obsidian (maks. 48 block per rush).
`blockBreaking=false` mematikan torches, doors, dan tunnel rush.

Suara teleport/death Enderman memakai suara bawaan game (`ENDERMAN_TELEPORT`, `ENDERMAN_DEATH`), jadi tidak ada file .ogg Mojang yang dibundel.

## Herobrine di balik dinding (saat mining)
Mod mendeteksi kamu menggali terowongan lurus (1×2, minimal 6 blok berurutan, di bawah tanah). Lalu:
1. Satu layer dinding di depan terowongan **tetap ada**, dan **2 blok tepat di belakangnya digali diam-diam** (tanpa suara) jadi ruang Herobrine.
2. Herobrine berdiri di dalam ruang itu menghadap ke arahmu.
3. Begitu kamu menghancurkan dinding itu dan melihatnya, **2 detik kemudian dia hilang** dan kamu kena **Darkness 3 detik**.
- Terjadi sendiri: mulai menit ke-8, peluang 40% per percobaan (maks. 1 percobaan / 10 detik), lalu jeda 5–8 menit (dipengaruhi `intensity`).
- Hanya dijalankan kalau ruangnya benar-benar tertutup: tidak ada udara, cairan, atau pasir/kerikil di sekeliling ruang, dan lantainya padat. Kalau tidak aman, tidak terjadi apa-apa.
- Kalau dindingnya tidak pernah dibuka: dia hilang setelah 4 menit atau saat kamu menjauh > 48 blok. Ruang kosong kecilnya tetap ada.
- Tes: `/herobrine mine_ambush` lalu gali terowongan lurus 1×2 sepanjang 6+ blok. Perlu `blockBreaking=true`.

## Spawn egg
Item **Herobrine** (`the_herobrine:herobrine_spawn_egg`, ada di tab Spawn Eggs creative, atau `/give @s the_herobrine:herobrine_spawn_egg`).
Klik kanan sebuah blok: Herobrine muncul di situ dan menatapmu (tidak kabur kalau kamu mendekat; tatap matanya = teleport + efek). Satu per pemain.
**Texture kamu isi sendiri**: `assets/the_herobrine/textures/item/herobrine_spawn_egg.png` (16×16). Sebelum ada, item tampil sebagai kotak ungu-hitam.
Nama item: `lang/en_us.json` dan `id_id.json` (`item.the_herobrine.herobrine_spawn_egg`).

## Tekstur, suara & skin: "Minecraft: Classic Edition" (by JS03)
Seluruh isi pack yang kamu kasih dipasang langsung ke `src/main/resources/assets/minecraft/` (blok, item, entity, GUI, logo menu,
partikel, painting, model, blockstate, 775 suara, lang), jadi otomatis aktif dan tetap bisa ditimpa resource pack lain.
- **Skin Herobrine** = Steve klasik dari pack itu dengan mata dipaksa putih semua (`tools/gen_assets.py`, fungsi `skin_from_classic_steve`).
  Wajah jumpscare juga diambil dari wajah Steve klasik yang sama.
- **Menu**: 6 sisi panorama = tile `bedrock.png` dari pack, disusun datar (8x8 tile). Panorama klasik bawaan pack
  (4096 px x 6, ~17 MB) tidak dipakai supaya background tetap bedrock. Mau panorama klasik? Hapus `panorama_*.png` di
  `assets/minecraft/textures/gui/title/background/` lalu salin panorama dari pack.
- Skin default pemain (Steve/Alex) juga dipasang di path 26.x (`entity/player/wide|slim`).
- Tidak dimasukkan: folder `optifine/` (hanya terbaca OptiFine, tidak berpengaruh di vanilla).
- Pack dibuat untuk 1.20–1.21.1, bukan 26.2. Bagian yang formatnya berubah (mis. armor, beberapa entity baru) diabaikan game;
  model/blockstate lama bisa tampil salah (ungu) di beberapa blok. Kalau ada yang aneh, kirim screenshot-nya.
- Hak cipta: isi pack milik JS03 / Mojang. Pakai untuk dirimu sendiri; jangan upload jar-nya tanpa izin pembuat pack.

## Suara yang kamu isi sendiri
Sound tanda-tanda, `appear`, SFX goa, dan 3 set ambience (goa ×5, atas ×3, rumah/teror ×3) hanya **nama + event**, tanpa file audio.
Daftar nama file dan kapan dimainkan: **`SOUNDS_TODO.md`**.

## Suara bawaan
Suara horor buatan sendiri (11 file, `tools/gen_assets.py`): jumpscare (2 varian), static, drone, heartbeat, knock, breath, whisper,
scream_far, bell, glitch. Suara teleport/death Enderman memakai suara bawaan game, dan otomatis memakai versi klasik kalau
pack menyediakannya.

## Belum ada di port 26.2
Mata yang menyala di gelap (butuh layer render khusus yang API-nya belum bisa kupastikan di 26.2).
