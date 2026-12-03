package dev.godwand.core;

import dev.godwand.GodWandPlugin;
import dev.godwand.skill.*;
import dev.godwand.wand.SkillId;
import org.bukkit.entity.Player;

final class SkillFactory {
    private SkillFactory() {}

    static SkillRun create(GodWandPlugin plugin, Player p, SkillId id) {
        return switch (id) {
            case BABYLON_SWORD_BARRAGE -> new BabylonRun(plugin, p);
            case GOLDEN_SWORD_PILLARS -> new SwordPillarsRun(plugin, p);
            case STONE_CANNON -> new StoneCannonRun(plugin, p);
            case SHADOW_DOMAIN_SPREAD -> new ShadowDomainRun(plugin, p);
            case I_AM_ATOMIC -> new AtomicRun(plugin, p);
            case FUGA -> new FugaRun(plugin, p);
            case BLOCK_DOMINION_THROW -> new BlockThrowRun(plugin, p);
            case BLOCK_WINGS_FLIGHT -> new BlockWingsRun(plugin, p);
            case SWORD_RAIN -> new SwordRainRun(plugin, p);
            case HEAVENLY_JUDGMENT -> new HeavenlyRun(plugin, p);
            case CHRONO_STASIS_CAGE -> new ChronoStasisRun(plugin, p);
            case THE_THIRTEENTH_HOUR -> new ThirteenthHourRun(plugin, p);
            case HOLLOW_PURPLE -> new HollowPurpleRun(plugin, p);
            case TERRA_RESTORE -> new RestoreRun(plugin, p);
        };
    }
}
