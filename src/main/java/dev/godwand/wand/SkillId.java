package dev.godwand.wand;

import net.kyori.adventure.text.format.TextColor;

/** 11 kỹ năng. Thứ tự = thứ tự các ô trên vòng chọn (ô 0 ở đỉnh, theo chiều kim đồng hồ). */
public enum SkillId {
    SPATIAL_PATH("spatial_path", "Spatial Path", "Mở đường xuyên địa hình", 0x66E0FF),
    STONE_CANNON("stone_cannon", "Stone Cannon", "Đạn đá nén xuyên phá", 0xC9B38A),
    EARTH_DRILL("earth_drill", "Earth Drill", "Mũi khoan khổng lồ", 0xFF8A3D),
    SINGULARITY("singularity", "Singularity", "Điểm kỳ dị hút vạn vật", 0x9D7BFF),
    SUPERNOVA("supernova", "Supernova", "Hố đen & siêu vụ nổ", 0xFF4FB8),
    I_AM_ATOMIC("i_am_atomic", "I am Atomic", "Kỹ năng tối thượng", 0xC04CFF),
    TERRA_RESTORE("terra_restore", "Restoration", "Phục hồi địa hình đã bị phá", 0x7CFF9E),
    SWORD_RAIN("sword_rain", "Sword Rain", "Mưa kiếm vàng khổng lồ", 0xFFD84A),
    BLOCK_WINGS("block_wings", "Block Dominion", "Đôi cánh khối đất, bay lượn", 0x6BCB5A),
    SILENT_GATE("silent_gate", "Silent Gate", "Cổng ma pháp bắn mưa tia sáng", 0x39E6D0),
    HOLLOW_PURPLE("hollow_purple", "Hollow Purple", "Xanh + Đỏ = Tím, xoá sạch mọi thứ", 0xB86BFF);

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
