package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.Piece;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.*;

/**
 * Stone Cannon - 3 cấp "gồng":
 *  CHARGE : người chơi LƠ LỬNG giữa không trung, gom đá quanh mình thành vòng xoáy; càng gồng lâu càng lên cấp
 *           (Lv1 -> Lv2 -> Lv3), mỗi cấp thêm đá, vòng đồng tâm, hiệu ứng và sức mạnh.
 *  Chuột phải lần nữa (hoặc tự động sau max-hold-ticks) -> nén thành đạn -> bắn xuyên địa hình -> nổ tạo hố.
 */
public final class StoneCannonRun extends SkillRun {
    private enum Phase { CHARGE, COMPRESS, FIRE, DEBRIS, WAIT }

    private final boolean hover = b("hover", true);
    private final int maxHold = i("max-hold-ticks", 170), restoreDelay = i("restore-delay-ticks", 200);
    private final double maxHardness = d("max-hardness", 20.0), range = d("range", 120);
    private final int[] chargeAt = new int[3];

    private Phase phase = Phase.CHARGE;
    private int level, phaseAge, orbitCount;
    private boolean released;
    private final List<Piece> orbit = new ArrayList<>();
    private BlockDisplay shell, core;
    private Vector pos, dir;
    private double travelled, spinA;
    private int pierceUsed;
    private float spinAngle;
    private final Set<UUID> hit = new HashSet<>();
    private final Set<Long> seen = new HashSet<>();

    // tham số theo cấp (đọc khi bắn)
    private double speed, pierceR, damage, craterR, craterDmg, size;
    private int pierceBudget;

    public StoneCannonRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.STONE_CANNON);
        chargeAt[0] = (int) lv(1, "charge-ticks", 25);
        chargeAt[1] = (int) lv(2, "charge-ticks", 60);
        chargeAt[2] = (int) lv(3, "charge-ticks", 100);
        if (hover) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 10, 2, false, false, false));
        }
        sound(p.getLocation(), Sound.BLOCK_GRAVEL_BREAK, 1f, 0.5f);
        p.sendActionBar(Component.text("Gồng... chuột phải để bắn", NamedTextColor.GRAY));
    }

    private double lv(int n, String key, double def) { return cfg.getDouble("levels." + n + "." + key, def); }

    @Override public boolean acceptsInput() { return phase == Phase.CHARGE; }

    @Override
    public void onUse() {
        if (phase != Phase.CHARGE) return;
        if (level < 1) { player.sendActionBar(Component.text("Gồng thêm chút nữa...", NamedTextColor.GRAY)); return; }
        released = true;
    }

    private TextColor levelColor(int l) { return l >= 3 ? TextColor.color(0xFF4A2A) : l == 2 ? TextColor.color(0xFFC83A) : TextColor.color(0xE8E8E8); }

    private Vector anchor() {
        Location eye = player.getEyeLocation();
        return eye.toVector().add(eye.getDirection().multiply(3.4 + Math.max(1, level) * 0.9));
    }

    @Override
    protected boolean onTick() {
        phaseAge++;
        return switch (phase) {
            case CHARGE -> { charge(); yield false; }
            case COMPRESS -> { compress(); yield false; }
            case FIRE -> { fire(); yield false; }
            case DEBRIS -> { if (phaseAge >= 24) { phase = Phase.WAIT; phaseAge = 0; } yield false; }
            case WAIT -> phaseAge >= restoreWait(restoreDelay);
        };
    }

    @Override
    protected void onEnd(boolean cancelled) {
        player.removePotionEffect(PotionEffectType.LEVITATION);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 100, 0, false, false, false));
        finishTerrain(bl -> { if (Util.rnd() < 0.2) world.spawnParticle(Particle.POOF, bl.getLocation().add(.5, 1, .5), 1, .1, .1, .1, 0, null, true); });
    }

    // ---------- CHARGE ----------
    private void charge() {
        player.setFallDistance(0);
        if (hover && age == 11) {      // sau khi bay lên: giữ nguyên độ cao (LEVITATION biên độ 255 ≡ -1 => lực nâng 0)
            player.removePotionEffect(PotionEffectType.LEVITATION);
            player.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, maxHold + 60, 255, false, false, false));
        }
        int newLevel = age >= chargeAt[2] ? 3 : age >= chargeAt[1] ? 2 : age >= chargeAt[0] ? 1 : 0;
        if (newLevel > level) levelUp(newLevel);

        Vector c = anchor();
        Vector fwd = player.getEyeLocation().getDirection();
        Vector u = fwd.clone().crossProduct(new Vector(0, 1, 0));
        if (u.lengthSquared() < 1e-4) u = new Vector(1, 0, 0); else u.normalize();
        Vector v = fwd.clone().crossProduct(u).normalize();
        double radius = 2.2 + level * 1.1;
        spinA += 0.28 + level * 0.1;
        for (int k = 0; k < orbit.size(); k++) {
            Piece p = orbit.get(k);
            double layer = (k % 3 - 1) * 0.5 * level;                // 3 lớp quỹ đạo
            double a = p.a + spinA * (k % 2 == 0 ? 1 : -0.7);
            double rr = radius * (1 + (k % 3) * 0.18);
            Vector tgt = c.clone().add(u.clone().multiply(Math.cos(a) * rr)).add(v.clone().multiply(Math.sin(a) * rr)).add(fwd.clone().multiply(layer));
            p.pos.add(tgt.subtract(p.pos).multiply(0.3));
        }
        // lõi phát sáng + hạt theo cấp
        Location cl = c.toLocation(world);
        Color col = level >= 3 ? Color.fromRGB(255, 80, 40) : level == 2 ? Color.fromRGB(255, 200, 60) : Color.fromRGB(230, 230, 230);
        for (int k = 0; k < 8 + level * 6; k++) {
            double a = Util.rnd() * Util.TAU, rr = Util.rnd(0.3, radius);
            Fx.dustT(cl.clone().add(u.clone().multiply(Math.cos(a) * rr)).add(v.clone().multiply(Math.sin(a) * rr)), col, Color.fromRGB(70, 60, 60), 1.3f, 1, 0.03);
        }
        if (level >= 2) world.spawnParticle(Particle.FLAME, cl, 2 + level * 2, radius * .3, radius * .3, radius * .3, 0.02, null, true);
        if (level >= 3) world.spawnParticle(Particle.LAVA, cl, 1, radius * .4, radius * .4, radius * .4, 0, null, true);
        // vòng năng lượng dưới chân (hiệu ứng lơ lửng)
        for (int k = 0; k < 20; k++) {
            double a = k * Util.TAU / 20 + age * 0.15;
            Fx.dustT(player.getLocation().add(Math.cos(a) * (1.6 + level * 0.4), 0.1, Math.sin(a) * (1.6 + level * 0.4)), col, Color.WHITE, 1.2f, 1, 0.02);
        }
        if (age % 4 == 0) sound(cl, Sound.BLOCK_STONE_PLACE, 0.8f, 0.4f + level * 0.25f);
        if (age % 10 == 0) plugin.wand().setCharge(player, (int) (100.0 * Math.min(1, age / (double) chargeAt[2])));
        player.sendActionBar(Component.text("Stone Cannon  ", NamedTextColor.GRAY)
                .append(Component.text(level == 0 ? "gồng..." : "LV " + level + (level < 3 ? " ▸" : " MAX"), levelColor(Math.max(1, level)))));
        if (released || age >= maxHold) beginCompress();
    }

    private void levelUp(int nl) {
        level = nl;
        int total = (int) lv(level, "gather-blocks", 14 * level * level);
        int want = Math.max(0, total - orbitCount);
        gatherBlocks(want);
        orbitCount += want;
        Location pl = player.getLocation();
        wave(pl, 5 + level * 3, 12, 0.25f + level * 0.1f, level >= 3 ? Material.RED_CONCRETE : level == 2 ? Material.ORANGE_CONCRETE : Material.WHITE_CONCRETE);
        sound(pl, Sound.BLOCK_ANVIL_LAND, 1f, 0.5f + level * 0.3f);
        sound(pl, Sound.ENTITY_IRON_GOLEM_REPAIR, 1.3f, 0.5f + level * 0.2f);
        plugin.packetFx().shake(player, 0.25f * level, 6 + level * 2);
        player.showTitle(Title.title(Component.empty(), Component.text("LV " + level, levelColor(level)),
                Title.Times.times(Duration.ofMillis(0), Duration.ofMillis(500), Duration.ofMillis(200))));
    }

    private void gatherBlocks(int want) {
        if (want <= 0) return;
        List<Block> picks = new ArrayList<>();
        Location f = player.getLocation();
        for (int a = 0; a < want * 4 && picks.size() < want; a++) {
            double ang = Util.rnd() * Util.TAU, rad = 2 + Util.rnd() * (5 + level * 2);
            int x = (int) Math.floor(f.getX() + Math.cos(ang) * rad), z = (int) Math.floor(f.getZ() + Math.sin(ang) * rad);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            Block bl = world.getBlockAt(x, groundY(x, z), z);
            if (!bl.getType().isAir() && !bl.isLiquid() && seen.add(bl.getBlockKey())) picks.add(bl);
        }
        terrain.carve(picks, rem -> {
            Piece pc = swarm.spawn(rem.block().getLocation().add(.5, .5, .5), rem.data(), (float) (0.8 + level * 0.15));
            if (pc != null) { pc.a = Util.rnd() * Util.TAU; orbit.add(pc); }
        });
        // nếu địa hình bị tắt/không đủ block: dựng khối "ảo" để vẫn đẹp
        for (int k = 0; k < want - picks.size(); k++) {
            Piece pc = swarm.spawn(player.getLocation().add(0, 1, 0), Bukkit.createBlockData(Material.STONE), (float) (0.8 + level * 0.15));
            if (pc != null) { pc.a = Util.rnd() * Util.TAU; orbit.add(pc); }
        }
    }

    // ---------- COMPRESS: nén đá thành đạn ----------
    private void beginCompress() {
        phase = Phase.COMPRESS;
        phaseAge = 0;
        speed = lv(level, "speed", 2.4 + level * 0.4);
        pierceR = lv(level, "pierce-radius", 1.2 + level * 1.0);
        pierceBudget = (int) lv(level, "pierce-blocks", 700 * level * level);
        damage = lv(level, "damage", 60 * level * level);
        craterR = lv(level, "crater-radius", 5 + (level - 1) * 5);
        craterDmg = lv(level, "crater-damage", 50 * level * level);
        size = lv(level, "size", 1.9 + (level - 1) * 1.6);
        sound(player.getLocation(), Sound.ENTITY_WARDEN_SONIC_CHARGE, 2f, 0.8f);
    }

    private void compress() {
        double g = Math.min(1, phaseAge / 10.0);
        Vector c = anchor();
        for (Piece p : orbit) p.pos.add(c.clone().subtract(p.pos).multiply(0.25 + 0.5 * g));
        world.spawnParticle(Particle.BLOCK, c.toLocation(world), 6, 1.2, 1.2, 1.2, 0, Material.STONE.createBlockData(), true);
        if (phaseAge < 10) return;
        for (Piece p : new ArrayList<>(orbit)) swarm.kill(p);
        orbit.clear();
        dir = player.getEyeLocation().getDirection().normalize();
        pos = anchor();
        Material outer = level >= 3 ? Material.OBSIDIAN : level == 2 ? Material.DEEPSLATE : Material.STONE;
        Material inner = level >= 3 ? Material.MAGMA_BLOCK : level == 2 ? Material.BLACKSTONE : Material.DEEPSLATE;
        shell = Fx.block(scope, pos.toLocation(world), Bukkit.createBlockData(outer), (float) size, (float) size, (float) size, new Quaternionf(), 1);
        core = Fx.bright(Fx.block(scope, pos.toLocation(world), Bukkit.createBlockData(inner), (float) (size * 0.6), (float) (size * 0.6), (float) (size * 0.6), new Quaternionf(), 1));
        sound(pos.toLocation(world), Sound.ENTITY_WARDEN_SONIC_BOOM, 2f, 0.9f - level * 0.1f);
        plugin.packetFx().shake(player, 0.4f + level * 0.2f, 8);
        wave(pos.toLocation(world), 6 + level * 3, 10, 0.25f + level * 0.1f, Material.WHITE_CONCRETE);
        player.removePotionEffect(PotionEffectType.LEVITATION);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 100, 0, false, false, false));
        phase = Phase.FIRE;
        phaseAge = 0;
    }

    // ---------- FIRE ----------
    private void fire() {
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
                    if (Util.rnd() < 0.12) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(),
                            dir.clone().multiply(0.4).add(new Vector(Util.rnd(-.5, .5), Util.rnd(.1, .6), Util.rnd(-.5, .5))), 18);
                });
            }
            for (Entity e : world.getNearbyEntities(pl, pierceR + 1.5, pierceR + 1.5, pierceR + 1.5)) {
                if (!(e instanceof LivingEntity le) || e.equals(player) || e instanceof org.bukkit.entity.ArmorStand) continue;
                if (e instanceof Player && !plugin.settings().affectPlayers()) continue;
                if (hit.add(e.getUniqueId())) {
                    le.damage(dm(damage), player);
                    le.setVelocity(dir.clone().multiply(1.6 + level * 0.4).setY(0.5));
                }
            }
            world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, pl, 2, .25, .25, .25, 0.01, null, true);
            world.spawnParticle(Particle.LARGE_SMOKE, pl, 2, .35, .35, .35, 0.02, null, true);
            if (level >= 2) world.spawnParticle(Particle.FLAME, pl, 3, size * .2, size * .2, size * .2, 0.03, null, true);
            if (pierceUsed >= pierceBudget || travelled >= range) impact = true;
        }
        // vệt xoắn quanh đạn
        Vector u = dir.clone().crossProduct(new Vector(0, 1, 0));
        if (u.lengthSquared() < 1e-4) u = new Vector(1, 0, 0); else u.normalize();
        Vector w2 = dir.clone().crossProduct(u).normalize();
        Color c1 = level >= 3 ? Color.fromRGB(255, 120, 40) : level == 2 ? Color.fromRGB(255, 210, 90) : Color.fromRGB(230, 220, 200);
        for (int k = 0; k < 10 + level * 3; k++) {
            double a = phaseAge * 0.9 + k * 0.63, back = k * 0.35;
            double rad = size * 0.75 + 0.3;
            Location tp = pos.toLocation(world).add(u.clone().multiply(Math.cos(a) * rad)).add(w2.clone().multiply(Math.sin(a) * rad)).subtract(dir.clone().multiply(back));
            Fx.dustT(tp, c1, Color.fromRGB(90, 90, 90), 1.2f, 1, 0.02);
        }
        if (shell != null) {
            spinAngle += 0.6f;
            float sz = (float) size;
            shell.teleport(pos.toLocation(world));
            Fx.animate(shell, Fx.centered(new Vector3f(sz, sz, sz), new Quaternionf().rotateAxis(spinAngle, 0.6f, 0.3f, 0.7f)), 1);
            if (core != null) {
                core.teleport(pos.toLocation(world));
                Fx.animate(core, Fx.centered(new Vector3f(sz * .6f, sz * .6f, sz * .6f), new Quaternionf().rotateAxis(-spinAngle * 1.3f, 0.2f, 1f, 0.4f)), 1);
            }
        }
        if (phaseAge % 3 == 0) sound(pos.toLocation(world), Sound.ENTITY_BREEZE_WIND_BURST, 0.8f, 0.6f);
        if (impact) crater();
    }

    private void crater() {
        Location c = pos.toLocation(world);
        List<Block> blocks = sphereSolid(c, craterR, 1.0);
        terrain.carve(blocks, rem -> {
            if (Util.rnd() < 0.22) swarm.debris(rem.block().getLocation().add(.5, .5, .5), rem.data(),
                    debrisVelocity(c, rem.block().getLocation(), 0.9 + level * 0.3, 0.8 + level * 0.3), 26);
        });
        damageArea(c, craterR + 4, craterDmg, 1.8 + level * 0.5, true);
        world.spawnParticle(Particle.EXPLOSION_EMITTER, c, 2 + level * 2, craterR * .15, craterR * .15, craterR * .15, 0, null, true);
        world.spawnParticle(Particle.CLOUD, c, 60 * level, craterR * .4, craterR * .3, craterR * .4, 0.15, null, true);
        sound(c, Sound.ENTITY_GENERIC_EXPLODE, 2f + level, 0.6f);
        wave(c, craterR * 3.2, 14 + level * 2, 0.5f + level * 0.2f, Material.LIGHT_GRAY_CONCRETE);
        if (level >= 2) wave(c, craterR * 2.2, 12, 0.4f, Material.ORANGE_CONCRETE);
        if (level >= 3) { wave(c, craterR * 1.5, 10, 0.3f, Material.RED_CONCRETE); world.strikeLightningEffect(c); }
        shake(c, 50, 0.6f + level * 0.15f, 14);
        if (shell != null) { scope.remove(shell); shell = null; }
        if (core != null) { scope.remove(core); core = null; }
        phase = Phase.DEBRIS;
        phaseAge = 0;
    }
}
