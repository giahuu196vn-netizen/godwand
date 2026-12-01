package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.Piece;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

/** Stone Cannon: gom đá quanh người -> nén thành đạn xoay -> bắn xuyên địa hình -> nổ tạo hố khi trúng. */
public final class StoneCannonRun extends SkillRun {
    private enum Phase { GATHER, FIRE, DEBRIS, WAIT }

    private final int gatherTicks = i("gather-ticks", 16), gatherBlocks = i("gather-blocks", 14);
    private final double speed = d("speed", 2.4), range = d("range", 90), pierceR = d("pierce-radius", 1.6);
    private final int pierceBudget = i("pierce-blocks", 700);
    private final double maxHardness = d("max-hardness", 20.0), damage = d("damage", 16);
    private final double craterR = d("crater-radius", 5.0), craterDmg = d("crater-damage", 14);
    private final int restoreDelay = i("restore-delay-ticks", 200);

    private Phase phase = Phase.GATHER;
    private final List<Piece> orbit = new ArrayList<>();
    private BlockDisplay shell;
    private Vector pos, dir;
    private double travelled;
    private int pierceUsed, phaseAge;
    private float spinAngle;
    private final Set<UUID> hit = new HashSet<>();

    public StoneCannonRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.STONE_CANNON);
        List<Block> picks = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        Location f = p.getLocation();
        for (int a = 0; a < gatherBlocks * 3 && picks.size() < gatherBlocks; a++) {
            double ang = Util.rnd() * Util.TAU, rad = 1.5 + Util.rnd() * 3.5;
            int x = (int) Math.floor(f.getX() + Math.cos(ang) * rad), z = (int) Math.floor(f.getZ() + Math.sin(ang) * rad);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            Block bl = world.getBlockAt(x, groundY(x, z), z);
            if (!bl.getType().isAir() && !bl.isLiquid() && seen.add(bl.getBlockKey())) picks.add(bl);
        }
        terrain.carve(picks, rem -> {
            Piece pc = swarm.spawn(rem.block().getLocation().add(.5, .5, .5), rem.data(), 0.9f);
            if (pc != null) { pc.a = Util.rnd() * Util.TAU; orbit.add(pc); }
        });
        sound(f, Sound.BLOCK_GRAVEL_BREAK, 1f, 0.5f);
        sound(f, Sound.ENTITY_IRON_GOLEM_REPAIR, 1f, 0.6f);
    }

    private Vector anchor() {
        Location eye = player.getEyeLocation();
        return eye.toVector().add(eye.getDirection().multiply(3.2));
    }

    @Override
    protected boolean onTick() {
        phaseAge++;
        return switch (phase) {
            case GATHER -> gather();
            case FIRE -> fire();
            case DEBRIS -> { if (phaseAge >= 24) { enterWait(); } yield false; }
            case WAIT -> {
                if (phaseAge >= restoreDelay) yield true;
                yield false;
            }
        };
    }

    @Override
    protected void onEnd(boolean cancelled) {
        finishTerrain(bl -> { if (Util.rnd() < 0.2) world.spawnParticle(Particle.POOF, bl.getLocation().add(.5, 1, .5), 1, .1, .1, .1, 0, null, true); });
    }

    private boolean gather() {
        double g = Math.min(1, phaseAge / (double) gatherTicks);
        Vector c = anchor();
        Vector fwd = player.getEyeLocation().getDirection();
        Vector u = fwd.clone().crossProduct(new Vector(0, 1, 0));
        if (u.lengthSquared() < 1e-4) u = new Vector(1, 0, 0); else u.normalize();
        Vector v = fwd.clone().crossProduct(u).normalize();
        double radius = Util.lerp(3.0, 0.3, Util.easeIn(g));
        for (Piece p : orbit) {
            p.a += 0.35;
            Vector tgt = c.clone().add(u.clone().multiply(Math.cos(p.a) * radius)).add(v.clone().multiply(Math.sin(p.a) * radius));
            p.pos.add(tgt.subtract(p.pos).multiply(0.35));
        }
        world.spawnParticle(Particle.BLOCK, c.toLocation(world), 4, radius * .4, radius * .4, radius * .4, 0,
                Material.STONE.createBlockData(), true);
        if (phaseAge % 4 == 0) sound(c.toLocation(world), Sound.BLOCK_STONE_PLACE, 0.8f, 0.5f + (float) g);
        if (phaseAge < gatherTicks) return false;

        // nén thành đạn
        for (Piece p : orbit) swarm.kill(p);
        orbit.clear();
        dir = player.getEyeLocation().getDirection().normalize();
        pos = anchor();
        shell = Fx.block(scope, pos.toLocation(world), Material.STONE.createBlockData(), 1.9f, 1.9f, 1.9f, new Quaternionf(), 1);
        Fx.block(scope, pos.toLocation(world), Material.DEEPSLATE.createBlockData(), 1.1f, 1.1f, 1.1f, new Quaternionf(), 1);
        sound(pos.toLocation(world), Sound.ENTITY_WARDEN_SONIC_BOOM, 1.4f, 0.8f);
        plugin.packetFx().shake(player, 0.5f, 8);
        wave(pos.toLocation(world), 7, 10, 0.25f, Material.WHITE_CONCRETE);
        phase = Phase.FIRE;
        phaseAge = 0;
        return false;
    }

    private boolean fire() {
        int steps = (int) Math.ceil(speed / 0.75);
        double stepLen = speed / steps;
        boolean impact = false;
        for (int s = 0; s < steps && !impact; s++) {
            pos.add(dir.clone().multiply(stepLen));
            travelled += stepLen;
            Location pl = pos.toLocation(world);
            List<Block> cut = new ArrayList<>();
            int r = (int) Math.ceil(pierceR);
            for (int x = -r; x <= r; x++) for (int y = -r; y <= r; y++) for (int z = -r; z <= r; z++) {
                if (x * x + y * y + z * z > pierceR * pierceR) continue;
                Block bl = world.getBlockAt(pl.getBlockX() + x, pl.getBlockY() + y, pl.getBlockZ() + z);
                Material m = bl.getType();
                if (m.isAir() || bl.isLiquid()) continue;
                if (m.getHardness() > maxHardness || m.getHardness() < 0) { impact = true; continue; }
                cut.add(bl);
            }
            pierceUsed += cut.size();
            if (!cut.isEmpty()) {
                terrain.carve(cut, rem -> {
                    if (Util.rnd() < 0.18) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(),
                            dir.clone().multiply(0.4).add(new Vector(Util.rnd(-.4, .4), Util.rnd(.1, .5), Util.rnd(-.4, .4))), 18);
                });
            }
            for (Entity e : world.getNearbyEntities(pl, pierceR + 1, pierceR + 1, pierceR + 1)) {
                if (!(e instanceof LivingEntity le) || e.equals(player) || e instanceof org.bukkit.entity.ArmorStand) continue;
                if (e instanceof Player && !plugin.settings().affectPlayers()) continue;
                if (hit.add(e.getUniqueId())) {
                    le.damage(damage, player);
                    le.setVelocity(dir.clone().multiply(1.6).setY(0.5));
                }
            }
            world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, pl, 2, .25, .25, .25, 0.01, null, true);
            world.spawnParticle(Particle.LARGE_SMOKE, pl, 2, .35, .35, .35, 0.02, null, true);
            world.spawnParticle(Particle.BLOCK, pl, 3, .4, .4, .4, 0, Material.STONE.createBlockData(), true);
            if (pierceUsed >= pierceBudget || travelled >= range) impact = true;
        }
        // vệt xoắn quanh đạn
        Vector u = dir.clone().crossProduct(new Vector(0, 1, 0));
        if (u.lengthSquared() < 1e-4) u = new Vector(1, 0, 0); else u.normalize();
        Vector w2 = dir.clone().crossProduct(u).normalize();
        for (int k = 0; k < 10; k++) {
            double a = phaseAge * 0.9 + k * 0.63, back = k * 0.35;
            Location tp = pos.toLocation(world).add(u.clone().multiply(Math.cos(a) * 1.5)).add(w2.clone().multiply(Math.sin(a) * 1.5)).subtract(dir.clone().multiply(back));
            Fx.dustT(tp, Color.fromRGB(230, 220, 200), Color.fromRGB(90, 90, 90), 1.2f, 1, 0.02);
        }
        if (shell != null) {
            spinAngle += 0.6f;
            shell.teleport(pos.toLocation(world));
            Fx.animate(shell, Fx.centered(new Vector3f(1.9f, 1.9f, 1.9f), new Quaternionf().rotateAxis(spinAngle, 0.6f, 0.3f, 0.7f)), 1);
        }
        if (phaseAge % 3 == 0) sound(pos.toLocation(world), Sound.ENTITY_BREEZE_WIND_BURST, 0.8f, 0.6f);
        if (impact) { crater(); }
        return false;
    }

    private void crater() {
        Location c = pos.toLocation(world);
        List<Block> blocks = sphereSolid(c, craterR, 1.0);
        terrain.carve(blocks, rem -> {
            if (Util.rnd() < 0.22) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(),
                    debrisVelocity(c, rem.block().getLocation(), 0.9, 0.8), 26);
        });
        damageArea(c, craterR + 3, craterDmg, 1.8, true);
        world.spawnParticle(Particle.EXPLOSION_EMITTER, c, 3, 1, 1, 1, 0, null, true);
        world.spawnParticle(Particle.CLOUD, c, 60, craterR * .4, craterR * .3, craterR * .4, 0.15, null, true);
        sound(c, Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.6f);
        wave(c, craterR * 3.2, 14, 0.5f, Material.LIGHT_GRAY_CONCRETE);
        shake(c, 40, 0.8f, 14);
        if (shell != null) { scope.remove(shell); shell = null; }
        phase = Phase.DEBRIS;
        phaseAge = 0;
    }

    private void enterWait() { phase = Phase.WAIT; phaseAge = 0; }
}
