package dev.godwand.skill;

import dev.godwand.core.Fx;
import dev.godwand.core.Scope;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.joml.Quaternionf;

/** Quả cầu năng lượng: 3 khối xoay lệch nhau + 2 vỏ kính phát sáng. */
final class EnergyOrb {
    private final BlockDisplay[] core = new BlockDisplay[3], shell = new BlockDisplay[2];
    private final Scope scope;

    EnergyOrb(Scope scope, Material coreMat, Material glassMat, Location at) {
        this.scope = scope;
        for (int k = 0; k < 3; k++)
            core[k] = Fx.bright(Fx.block(scope, at, Bukkit.createBlockData(coreMat), 0.1f, 0.1f, 0.1f, new Quaternionf(), 1));
        for (int k = 0; k < 2; k++)
            shell[k] = Fx.bright(Fx.block(scope, at, Bukkit.createBlockData(glassMat), 0.1f, 0.1f, 0.1f, new Quaternionf(), 1));
    }

    void update(Location c, float size, int age) {
        float t = age * 0.11f;
        for (int k = 0; k < 3; k++)
            Fx.cube(core[k], c, size * 0.62f, t * (1 + k * 0.4f) + k, t * 0.7f + k * 2, k * 1.1f - t * 0.5f, 2);
        for (int k = 0; k < 2; k++)
            Fx.cube(shell[k], c, size * (1.0f + k * 0.28f), -t * 0.6f + k, t * 0.4f, t * 0.3f * (k + 1), 2);
    }

    void remove() {
        for (BlockDisplay d : core) scope.remove(d);
        for (BlockDisplay d : shell) scope.remove(d);
    }
}
