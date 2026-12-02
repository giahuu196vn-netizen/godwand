package dev.godwand.core;

import dev.godwand.GodWandPlugin;
import dev.godwand.skill.*;
import dev.godwand.wand.SkillId;
import org.bukkit.entity.Player;

final class SkillFactory {
    private SkillFactory() {}

    static SkillRun create(GodWandPlugin plugin, Player p, SkillId id) {
        return switch (id) {
            case SPATIAL_PATH -> new SpatialPathRun(plugin, p);
            case STONE_CANNON -> new StoneCannonRun(plugin, p);
            case EARTH_DRILL -> new EarthDrillRun(plugin, p);
            case SINGULARITY -> new SingularityRun(plugin, p);
            case SUPERNOVA -> new SupernovaRun(plugin, p);
            case I_AM_ATOMIC -> new AtomicRun(plugin, p);
            case TERRA_RESTORE -> new RestoreRun(plugin, p);
            case SWORD_RAIN -> new SwordRainRun(plugin, p);
            case BLOCK_WINGS -> new BlockWingsRun(plugin, p);
            case SILENT_GATE -> new SilentGateRun(plugin, p);
            case HOLLOW_PURPLE -> new HollowPurpleRun(plugin, p);
        };
    }
}
