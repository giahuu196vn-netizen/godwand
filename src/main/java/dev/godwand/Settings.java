package dev.godwand;

import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/** Cấu hình toàn cục (immutable) đọc từ config.yml. */
public record Settings(
        int maxBlocksPerTick, int maxDisplaysPerRun, int maxDisplaysTotal,
        String protectionMode, Set<String> allowedWorlds, Set<Material> blacklist,
        boolean affectPlayers, boolean restoreOnDisable,
        boolean glyphWheel, boolean lookSelect, double deadzone, int glyphBase,
        boolean packetFx, boolean shake, boolean fov,
        double damageMultiplier, int historyMax) {

    public static Settings load(FileConfiguration c) {
        Set<Material> bl = EnumSet.noneOf(Material.class);
        for (String s : c.getStringList("settings.blacklist-materials")) {
            Material m = Material.matchMaterial(s);
            if (m != null) bl.add(m);
        }
        return new Settings(
                Math.max(50, c.getInt("settings.max-blocks-per-tick", 500)),
                c.getInt("settings.max-displays-per-run", 620),
                c.getInt("settings.max-displays-total", 2200),
                c.getString("settings.protection-mode", "chunk").toLowerCase(),
                new HashSet<>(c.getStringList("settings.allowed-worlds")),
                bl,
                c.getBoolean("settings.affect-players", false),
                c.getBoolean("settings.restore-on-disable", true),
                c.getBoolean("wheel.use-glyphs", false),
                c.getBoolean("wheel.look-select", true),
                c.getDouble("wheel.deadzone-degrees", 7.0),
                c.getInt("wheel.glyph-base", 0xE200),
                c.getBoolean("packet-fx.enabled", true),
                c.getBoolean("packet-fx.shake", true),
                c.getBoolean("packet-fx.fov", true),
                c.getDouble("settings.damage-multiplier", 1.0),
                c.getInt("settings.history-max-blocks", 250000));
    }

    public boolean worldAllowed(String name) {
        return allowedWorlds.isEmpty() || allowedWorlds.contains(name);
    }
}
