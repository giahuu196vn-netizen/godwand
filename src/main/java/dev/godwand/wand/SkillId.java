package dev.godwand.wand;

import net.kyori.adventure.text.format.TextColor;

/** 14 kỹ năng. Thứ tự = thứ tự các ô trên vòng chọn (ô 0 ở đỉnh, theo chiều kim đồng hồ). */
public enum SkillId {
    BABYLON_SWORD_BARRAGE("babylon_sword_barrage", "Babylon Sword Barrage", "Vòm ma trận vàng, mưa kiếm tương tác", 0xFFD84A),
    GOLDEN_SWORD_PILLARS("golden_sword_pillars", "Golden Sword Pillars", "Xoáy vàng & cột kiếm khổng lồ giáng xuống", 0xFFB300),
    STONE_CANNON("stone_cannon", "Stone Cannon", "Cầu năng lượng nâu cam, nổ diện nhỏ", 0xC9803A),
    SHADOW_DOMAIN_SPREAD("shadow_domain_spread", "Shadow Domain", "Kiếm tối, sét & khung ma pháp tím lan rộng", 0x8A4DFF),
    I_AM_ATOMIC("i_am_atomic", "I am Atomic", "Giơ kiếm tối, cột năng lượng tím khổng lồ", 0xC04CFF),
    FUGA("fuga", "Fuga", "Tụ lửa, giáng thiên thạch phủ tàn tích", 0xFF6A1F),
    BLOCK_DOMINION_THROW("block_dominion_throw", "Block Dominion", "Nhấc & ném khối địa hình", 0x8BC34A),
    BLOCK_WINGS_FLIGHT("block_wings_flight", "Block Wings", "Đôi cánh khối địa hình, bay lượn", 0x6BCB5A),
    SWORD_RAIN("sword_rain", "Sword Rain", "Mưa kiếm vàng & cột kiếm trung tâm", 0xFFE066),
    HEAVENLY_JUDGMENT("heavenly_judgment", "Heavenly Judgment", "Thiên phủ xanh ngọc, mưa tia sáng", 0x39E6D0),
    CHRONO_STASIS_CAGE("chrono_stasis_cage", "Chrono Stasis", "Ngưng đọng thời gian, nhốt mục tiêu", 0xBFC7D5),
    THE_THIRTEENTH_HOUR("the_thirteenth_hour", "The Thirteenth Hour", "Bầu trời đồng hồ & phán quyết", 0xF2D36B),
    HOLLOW_PURPLE("hollow_purple", "Hollow Purple", "Chuột phải đỏ + chuột trái xanh = tím", 0xB86BFF),
    TERRA_RESTORE("terra_restore", "Restoration", "Phục hồi địa hình đã bị phá", 0x7CFF9E);

    private final String key, display, description;
    private final TextColor color;

    SkillId(String key, String display, String description, int rgb) {
        this.key = key; this.display = display; this.description = description;
        this.color = TextColor.color(rgb);
    }

    public String key() { return key; }
    public String display() { return display; }
    public String description() { return description; }
    public TextColor color() { return color; }
    public String configPath() { return "skills." + key; }

    public static SkillId byKey(String s) {
        for (SkillId id : values()) if (id.key.equalsIgnoreCase(s) || id.name().equalsIgnoreCase(s)) return id;
        return null;
    }
}
