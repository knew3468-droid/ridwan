package com.kanameira.cosmetic;

import java.util.List;

public class CosmeticCatalog {
    public enum Category {
        ALL("Semua"),
        SMALL("Mob Kecil"),
        BABY("Varian Baby");

        public final String label;
        Category(String label) { this.label = label; }
    }

    public enum MountPoint {
        HEAD("HEAD", "Atas Kepala"),
        SHOULDER_LEFT("SHOULDER_LEFT", "Bahu Kiri"),
        SHOULDER_RIGHT("SHOULDER_RIGHT", "Bahu Kanan"),
        ORBIT("ORBIT", "Melayang Orbit");

        public final String id;
        public final String label;
        MountPoint(String id, String label) {
            this.id = id;
            this.label = label;
        }

        public static MountPoint fromId(String id) {
            for (MountPoint mp : values()) {
                if (mp.id.equalsIgnoreCase(id)) return mp;
            }
            return HEAD;
        }

        public MountPoint next() {
            MountPoint[] vals = values();
            return vals[(this.ordinal() + 1) % vals.length];
        }
    }

    public record CosmeticPet(
            String id,
            String name,
            Category category,
            String description,
            int accentColor
    ) {}

    public static final List<CosmeticPet> ALL_PETS = List.of(
            new CosmeticPet("none", "Nonaktif (Off)", Category.ALL, "Sembunyikan companion", 0xFF94A3B8),

            // === MOB KECIL VANILLA (5 Varian Axolotl Asli + 9 Mob Kecil) ===
            new CosmeticPet("axolotl_blue", "Axolotl (Blue)", Category.SMALL, "Model Axolotl biru langka 3D", 0xFF60A5FA),
            new CosmeticPet("axolotl_lucy", "Axolotl (Lucy Pink)", Category.SMALL, "Model Axolotl pink klasik 3D", 0xFFF472B6),
            new CosmeticPet("axolotl_gold", "Axolotl (Gold)", Category.SMALL, "Model Axolotl emas cerah 3D", 0xFFFACC15),
            new CosmeticPet("axolotl_cyan", "Axolotl (Cyan)", Category.SMALL, "Model Axolotl cyan lembut 3D", 0xFF22D3EE),
            new CosmeticPet("axolotl_wild", "Axolotl (Wild)", Category.SMALL, "Model Axolotl cokelat alami 3D", 0xFFB45309),
            new CosmeticPet("allay", "Allay", Category.SMALL, "Roh kecil biru bersayap mengepak", 0xFF38BDF8),
            new CosmeticPet("parrot_red", "Parrot (Merah-Biru)", Category.SMALL, "Burung beo bajak laut klasik", 0xFFEF4444),
            new CosmeticPet("parrot_green", "Parrot (Hijau Tropis)", Category.SMALL, "Burung beo hijau berjambul", 0xFF22C55E),
            new CosmeticPet("bee", "Bee (Lebah)", Category.SMALL, "Lebah kecil belang dengan sayap cepat", 0xFFFBBF24),
            new CosmeticPet("slime", "Slime", Category.SMALL, "Slime hijau kenyal dengan inti dalam", 0xFF4ADE80),
            new CosmeticPet("magma_cube", "Magma Cube", Category.SMALL, "Kubus magma kecil dengan bara menyala", 0xFFF97316),
            new CosmeticPet("rabbit", "Rabbit (Kelinci)", Category.SMALL, "Kelinci kecil bertelinga panjang", 0xFFF8FAFC),
            new CosmeticPet("frog", "Frog (Katak)", Category.SMALL, "Katak hijau kecil bermata bulat", 0xFF65A30D),
            new CosmeticPet("bat", "Bat (Kelelawar)", Category.SMALL, "Kelelawar kecil bersayap lebar", 0xFF78716C),

            // === VARIAN BABY DARI MOB BESAR ===
            new CosmeticPet("baby_pig", "Baby Pig", Category.BABY, "Anak babi pink berkepala besar imut", 0xFFF9A8D4),
            new CosmeticPet("baby_zombie", "Baby Zombie", Category.BABY, "Anak zombie mini bertangan terentang", 0xFF4D7C0F),
            new CosmeticPet("baby_cow", "Baby Cow", Category.BABY, "Anak sapi bertanduk mungil & kepala besar", 0xFFD6D3D1),
            new CosmeticPet("baby_wolf", "Baby Wolf (Puppy)", Category.BABY, "Anak serigala berkalung merah", 0xFFCBD5E1),
            new CosmeticPet("baby_fox", "Baby Fox", Category.BABY, "Anak rubah oranye berekor putih", 0xFFFB923C),
            new CosmeticPet("baby_cat", "Baby Cat (Kitten)", Category.BABY, "Anak kucing calico berkumis imut", 0xFFFDE68A)
    );

    public static CosmeticPet byId(String id) {
        if (id == null) return ALL_PETS.get(1);
        for (CosmeticPet p : ALL_PETS) {
            if (p.id().equalsIgnoreCase(id)) return p;
        }
        return ALL_PETS.get(1);
    }

    public static String cycleNext(String currentId) {
        for (int i = 0; i < ALL_PETS.size(); i++) {
            if (ALL_PETS.get(i).id().equalsIgnoreCase(currentId)) {
                return ALL_PETS.get((i + 1) % ALL_PETS.size()).id();
            }
        }
        return "axolotl_blue";
    }
}
