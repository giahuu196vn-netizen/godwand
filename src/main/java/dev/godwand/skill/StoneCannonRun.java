package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.RingFx;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/**
 * Stone Cannon: tích tụ quả cầu năng lượng nâu/cam trước mặt (hạt hội tụ + vòng sáng xoay), chuột phải để bắn,
 * nổ bán kính nhỏ khi chạm mục tiêu/mặt đất. Giữ lâu hơn -> cấp 1/2/3 (cầu lớn hơn, nổ mạnh hơn).
 */
public final class StoneCannonRun extends SkillRun {
    private enum Phase { CHARGE, FLY, WAIT }

    private final int chargeTicks = i("charge-ticks", 90), restoreDelay = i("restore-delay-ticks", 200);
    private final double speed = d("speed", 2.2), range = d("range", 100);
    private final double baseRadius = d("explosion-radius", 4.0), perLevelRadius = d("radius-per-level", 1.5);
    private final double baseDamage = d("damage", 80), perLevelDamage = d("damage-per-level", 60);

    private final EnergyOrb orb;
    private final RingFx ring, ring2;
    private Phase phase = Phase.CHARGE;
    private int phaseAge, level = 1;
    private Location pos;
    private Vector dir;
    private double travelled;

    public StoneCannonRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.STONE_CANNON);
        Location at = muzzle();
        orb = new EnergyOrb(scope, Material.ORANGE_TERRACOTTA, Material.ORANGE_STAINED_GLASS, at);
        ring = new RingFx(scope, pc(24), 0.1f, Bukkit.createBlockData(Material.ORANGE_CONCRETE), at);
        ring2 = new RingFx(scope, pc(20), 0.08f, Bukkit.createBlockData(Material.YELLOW_CONCRETE), at);
        sound(at, Sound.BLOCK_BEACON_ACTIVATE, 2f, 0.7f);
    }

    private Location muzzle() {
        Location eye = player.getEyeLocation();
        return eye.add(eye.getDirection().multiply(3.2)).add(0, -0.4, 0);
    }

    private double radiusFor(int lv) { return baseRadius + (lv - 1) * perLevelRadius; }

    @Override public boolean acceptsInput() { return phase == Phase.CHARGE && age > 10; }

    @Override
    public void onUse() {
        if (phase != Phase.CHARGE) return;
        phase = Phase.FLY; phaseAge = 0;
        pos = muzzle();
        dir = player.getEyeLocation().getDirection().normalize();
        sound(pos, Sound.ENTITY_GENERIC_EXPLODE, 2f, 1.4f);
        shake(pos, 40, 0.3f * level, 6);
    }

    @Override protected void onEnd(boolean cancelled) { finishTerrain(bl -> { }); }

    @Override
    protected boolean onTick() {
        phaseAge++;
        switch (phase) {
            case CHARGE -> {
                double p = Math.min(1, phaseAge / (double) chargeTicks);
                level = p >= 0.66 ? 3 : p >= 0.33 ? 2 : 1;
                Location m = muzzle();
                float size = (float) (0.8 + 0.8 * level + p * 0.6);
                orb.update(m, size, age);
                ring.update(m, size * 1.1, age * 0.15, 0.6, age * 0.05, 0.1f, 2);
                ring2.update(m, size * 0.85, -age * 0.2, 1.2, -age * 0.07, 0.08f, 2);
                for (int k = 0; k < pc(4); k++) {
                    Vector v = Util.sphere(40).get((int) (Util.rnd() * 40)).clone().multiply(size * 3.0);
                    Fx.dustT(m.clone().add(v), Color.fromRGB(255, 150, 50), Color.fromRGB(120, 70, 30), 1.2f, 1, 0.02);
                }
                if (age % 8 == 0) sound(m, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.5f, (float) (0.5 + p * 1.2));
                if (age % 10 == 0) player.sendActionBar(Component.text("Cấp " + level + "/3 - chuột phải để bắn", NamedTextColor.GOLD));
                if (phaseAge >= chargeTicks + 60) onUse();
            }
            case FLY -> { if (fly()) { scope.clear(); phase = Phase.WAIT; phaseAge = 0; } }
            case WAIT -> { return phaseAge >= restoreWait(restoreDelay); }
        }
        return false;
    }

    private boolean fly() {
        pos.add(dir.clone().multiply(speed));
        travelled += speed;
        float size = (float) (0.8 + 0.8 * level + 0.6);
        orb.update(pos, size, age);
        ring.update(pos, size * 1.1, age * 0.3, 0.6, age * 0.1, 0.1f, 1);
        ring2.update(pos, size * 0.85, -age * 0.4, 1.2, -age * 0.12, 0.08f, 1);
        Fx.dustT(pos, Color.fromRGB(255, 160, 60), Color.fromRGB(90, 60, 40), 1.8f, pc(6), 0.4);
        world.spawnParticle(Particle.FLAME, pos, pc(3), .3, .3, .3, 0.02, null, true);
        boolean hit = travelled > range || pos.getY() < world.getMinHeight() || !pos.getBlock().isPassable();
        if (!hit) for (Entity e : world.getNearbyEntities(pos, 1.4, 1.4, 1.4))
            if (e instanceof LivingEntity && !e.equals(player) && !(e instanceof org.bukkit.entity.ArmorStand)
                    && (!(e instanceof Player) || hitPlayers())) { hit = true; break; }
        if (!hit) return false;
        explode();
        return true;
    }

    private void explode() {
        Location c = pos.clone();
        double r = radiusFor(level);
        damageArea(c, r + 2, baseDamage + (level - 1) * perLevelDamage, 2.0 + level * 0.4, true);
        if (chunksLoaded(c, r)) terrain.carve(sphereSolid(c, r * 0.85, 0.9), rem -> {
            if (Util.rnd() < 0.15) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(),
                    debrisVelocity(c, rem.block().getLocation(), 1.0 + level * 0.3, 1.0 + level * 0.3), 36);
        });
        wave(c, r * 1.6, 14, 0.35f, Material.ORANGE_CONCRETE);
        world.spawnParticle(Particle.EXPLOSION, c, 1 + level, r * .3, r * .3, r * .3, 0, null, true);
        world.spawnParticle(Particle.LAVA, c, pc(25), r * .4, r * .3, r * .4, 0, null, true);
        sound(c, Sound.ENTITY_GENERIC_EXPLODE, 3f, 0.8f);
        shake(c, 50, 0.35f * level, 8);
    }
}
