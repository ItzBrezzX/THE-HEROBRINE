# Struktur sound yang kamu isi sendiri (file audio TIDAK disertakan)

Semua ada di `src/main/resources/assets/the_herobrine/sounds/`. Format: **OGG Vorbis, mono**. Huruf kecil, nama persis seperti di bawah.
File yang belum ada hanya bikin peringatan di log game, tidak crash. Tiap folder punya `_ISI_FILE_DI_SINI.txt` sebagai pengingat.

```
sounds/
├── omen/                      ← TANDA-TANDA sebelum Herobrine muncul
│   ├── calm.ogg                  4-7 detik sebelum watch / stalk muncul
│   ├── danger.ogg                2,5-4,5 detik sebelum behind / rush muncul
│   └── appear.ogg                saat dia muncul (di posisinya)
├── cave/                      ← SFX GOA (acak, hanya saat pemain di bawah tanah)
│   ├── scrape.ogg
│   ├── rumble.ogg
│   ├── distant_mining.ogg
│   ├── whisper.ogg
│   └── growl.ogg
├── ambience/                  ← AMBIENCE (tiap 1-2,5 menit; prioritas: rumah > goa > atas)
│   ├── cave/     1.ogg 2.ogg 3.ogg 4.ogg 5.ogg      (5)  di goa
│   ├── surface/  1.ogg 2.ogg 3.ogg                  (3)  di atas tanah
│   └── house/    1.ogg 2.ogg 3.ogg                  (3)  di dalam rumah, nuansa teror
└── (sudah ada dari awal, jangan dihapus)
    jumpscare.ogg  jumpscare2.ogg  static.ogg  drone.ogg  heartbeat.ogg
    knock.ogg  breath.ogg  whisper.ogg  scream_far.ogg  bell.ogg  glitch.ogg
```

## Kapan tiap event dimainkan
| Event (di `sounds.json`) | File | Pemicu |
|---|---|---|
| `omen_calm` | `omen/calm` | sebelum **watch** / **stalk** |
| `omen_danger` | `omen/danger` | sebelum **behind** / **rush** |
| `appear` | `omen/appear` | saat Herobrine muncul |
| `cave_sfx` | `cave/*` (5, acak) | event `cave_sfx`, hanya di goa (8-20 blok dari pemain). Test: `/herobrine cave_sfx` |
| `ambience_cave` | `ambience/cave/1..5` | tidak ada langit di atas dan Y < 50 |
| `ambience_surface` | `ambience/surface/1..3` | di luar ruangan / di atas tanah |
| `ambience_house` | `ambience/house/1..3` | ruangan tertutup dengan >= 2 benda rumah (kasur, pintu, crafting table, furnace, chest) |

## Tips
- **Tambah varian**: tambahkan file baru dan namanya di `sounds.json` (mis. `"the_herobrine:ambience/cave/6"`). Game memilih acak.
- **File panjang (> 20 detik)**: ubah entrinya jadi `{ "name": "the_herobrine:ambience/cave/1", "stream": true }`.
- Ambience diputar tiap 1-2,5 menit, jadi jangan lebih panjang dari +-60 detik supaya tidak bertumpuk.
- Matikan ambience: `/herobrine config ambience false`.
