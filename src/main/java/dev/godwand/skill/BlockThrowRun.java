package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Piece;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Block Dominion (nhấc & ném): nhấc các khối đất/cỏ/đá quanh người lên bay lơ lửng (BlockDisplay),
 * chuột phải để phóng dồn dập về mục tiêu; va chạm gây sát thương + nổ nhẹ kèm bụi.
 */
public final class BlockThrowRun extends SkillRun {
    private enum Phase { LIFT, READY, THROW, WAIT }

    private final int count = i("block-count", 40), liftRadius = i("lift-radius", 12), readyMax = i("ready-max-ticks", 400);
    private final int perTick = i("throw-per-tick", 3), restoreDelay = i("restore-delay-ticks", 200);
    private final double speed = d("speed", 1.7), range = d("range", 80), damage = d("damage", 45), impactR = d("impact-radius", 4.5);

    private final List<Piece> flying = new ArrayList<>();
    private Phase phase = Phase.LIFT;
    private int phaseAge;
    private Location aim;
    private Entity aimEntity;

    public BlockThrowRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.BLOCK_DOMINION_THROW);
        List<Block> pick = new ArrayList<>();
        Location pl = p.getLocation();
        for (int k = 0; k < pc(count) * 3 && pick.size() < pc(count); k++) {
            double a = Util.rnd() * Util.TAU, r = Util.rnd(2.5, liftRadius);
            int x = pl.getBlockX() + (int) Math.round(Math.cos(a) * r), z = pl.getBlockZ() + (int) Math.round(Math.sin(a) * r);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            Block b = topBlock(x, z);
            if (!pick.contains(b)) pick.add(b);
        }
        terrain.carve(pick, rem -> {
            Piece pc = swarm.spawn(rem.block().getLocation().add(.5, .5, .5), rem.data(), (float) Util.rnd(0.9, 1.5));
            if (pc != null) { pc.orbit = true; pc.a = Util.rnd() * Util.TAU; pc.r = Util.rnd(3, 6); pc.h = Util.rnd(0.5, 4); }
        });
        sound(pl, Sound.BLOCK_GRAVEL_BREAK, 3f, 0.5f);
        sound(pl, Sound.ENTITY_IRON_GOLEM_ATTACK, 2f, 0.6f);
        aim = target(range);
    }

    @Override public boolean acceptsInput() { return phase == Phase.READY || (phase == Phase.LIFT && phaseAge > 20); }

    @Override
    public void onUse() {
        if (phase == Phase.THROW || phase == Phase.WAIT) return;
        phase = Phase.THROW; phaseAge = 0;
        sound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 3f, 0.7f);
    }

    @Override protected void onEnd(boolean cancelled) { finishTerrain(bl -> { }); }

    @Override
    protected boolean onTick() {
        phaseAge++;
        if (age > 8 && player.isSneaking()) return true;
        Location pl = player.getLocation();
        int idx = 0;
        for (Piece p : swarm.all()) {
            idx++;
            if (!p.orbit) continue;
            p.a += 0.05 + (idx % 3) * 0.01;
            Vector t = new Vector(pl.getX() + Math.cos(p.a) * p.r, pl.getY() + p.h + Math.sin(age * 0.1 + idx) * 0.3, pl.getZ() + Math.sin(p.a) * p.r);
            p.pos.add(t.subtract(p.pos).multiply(0.18));
        }
        switch (phase) {
            case LIFT -> {
                if (phaseAge >= 40) {
                    phase = Phase.READY; phaseAge = 0;
                    player.sendActionBar(Component.text("Chuột phải: ném khối | Shift: huỷ", NamedTextColor.GREEN));
                }
                if (age % 3 == 0) world.spawnParticle(Particle.CLOUD, pl, pc(4), 3, .3, 3, 0.02, null, true);
            }
            case READY -> { if (phaseAge >= readyMax) return true; }
            case THROW -> {
                if (phaseAge % 2 == 0) { aimEntity = player.getTargetEntity((int) range); aim = target(range); }
                Location tgt = aimEntity instanceof LivingEntity le && le.isValid() ? le.getEyeLocation() : aim;
                int n = 0;
                for (Piece p : new ArrayList<>(swarm.all())) {
                    if (!p.orbit) continue;
                    if (n++ >= perTick) break;
                    Vector v = tgt.toVector().subtract(p.pos);
                    if (v.lengthSquared() < 1) v = player.getEyeLocation().getDirection();
                    p.orbit = false;
                    p.vel.copy(v.normalize().multiply(speed));
                    flying.add(p);
                }
                move();
                if (flying.isEmpty() && swarm.all().stream().noneMatch(p -> p.orbit)) { scope.clear(); swarm.clear(); phase = Phase.WAIT; phaseAge = 0; }
            }
            case WAIT -> { return phaseAge >= restoreWait(restoreDelay); }
        }
        return false;
    }

    private void move() {
        for (Iterator<Piece> it = flying.iterator(); it.hasNext(); ) {
            Piece p = it.next();
            p.age++;
            p.pos.add(p.vel);
            Location l = p.pos.toLocation(world);
            boolean hit = p.age > 100 || (!l.getBlock().isPassable() && !l.getBlock().isLiquid());
            if (!hit) for (Entity e : world.getNearbyEntities(l, 1.3, 1.3, 1.3))
                if (e instanceof LivingEntity && !e.equals(player) && !(e instanceof org.bukkit.entity.ArmorStand)
                        && (!(e instanceof Player) || hitPlayers())) { hit = true; break; }
            world.spawnParticle(Particle.CLOUD, l, 1, .1, .1, .1, 0, null, true);
            if (hit) {
                it.remove();
                damageArea(l, impactR, damage, 1.4, true);
                world.spawnParticle(Particle.BLOCK, l, pc(14), .5, .5, .5, 0, p.display.getBlock(), true);
                world.spawnParticle(Particle.EXPLOSION, l, 1, 0, 0, 0, 0, null, true);
                if (Util.rnd() < 0.4) sound(l, Sound.BLOCK_GRAVEL_BREAK, 2f, 0.8f);
                swarm.kill(p);
            }
        }
    }
}
