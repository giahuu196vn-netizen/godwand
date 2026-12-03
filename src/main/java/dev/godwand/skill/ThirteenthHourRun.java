package dev.godwand.skill;

import dev.godwand.GodWandPlugin;
import dev.godwand.core.Fx;
import dev.godwand.core.RingFx;
import dev.godwand.core.Util;
import dev.godwand.wand.SkillId;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * The Thirteenth Hour: nhốt mọi mục tiêu trong khung lập phương, vòng ma pháp vàng-trắng + tia sáng thẳng đứng,
 * bầu trời đầy mặt đồng hồ La Mã & bánh răng (một đồng hồ trung tâm khổng lồ). Khung vỡ, chớp sáng, mục tiêu bị diệt,
 * thời gian trở lại; cuối chiêu có chiếc đồng hồ xoay nổi trước đầu người chơi.
 */
public final class ThirteenthHourRun extends SkillRun {
    private enum Phase { CAGE, CLOCKS, JUDGE, AFTER, WAIT }

    /** Mặt đồng hồ nằm ngang trên trời: vòng + 2 kim (+ 12 chữ số La Mã nếu numerals). */
    private final class Dial {
        final RingFx ring;
        final BlockDisplay hourHand, minHand;
        final TextDisplay[] nums;
        Dial(double r, boolean numerals) {
            Location at = sky;
            ring = new RingFx(scope, pc(r > 8 ? 40 : 20), r > 8 ? 0.25f : 0.14f, Bukkit.createBlockData(Material.YELLOW_CONCRETE), at);
            hourHand = Fx.bright(Fx.beam(scope, at, at.clone().add(0.1, 0, 0.1), 0.2f, Bukkit.createBlockData(Material.WHITE_CONCRETE)));
            minHand = Fx.bright(Fx.beam(scope, at, at.clone().add(0.1, 0, 0.1), 0.14f, Bukkit.createBlockData(Material.YELLOW_CONCRETE)));
            nums = numerals ? new TextDisplay[12] : new TextDisplay[0];
            for (int k = 0; k < nums.length; k++) nums[k] = Fx.flatText(scope, at, ROMAN[k], TextColor.color(0xF2D36B), 5f, 0);
        }
        void update(Location c, double r, double t, double speed) {
            ring.update(c, r, t * 0.2, 0, 0, r > 8 ? 0.25f : 0.14f, 2);
            double h = t * speed, m = t * speed * 12;
            Fx.updateBeam(hourHand, c, c.clone().add(Math.cos(h) * r * 0.5, 0.05, Math.sin(h) * r * 0.5), 0.2f, 2);
            Fx.updateBeam(minHand, c, c.clone().add(Math.cos(m) * r * 0.8, 0.05, Math.sin(m) * r * 0.8), 0.14f, 2);
            for (int k = 0; k < nums.length; k++) {
                double a = k * Util.TAU / 12 - Math.PI / 2;
                Fx.rotateFlatText(nums[k], c.clone().add(Math.cos(a) * r * 0.86, 0.04, Math.sin(a) * r * 0.86), (float) Math.max(0.2, r * 0.3), (float) (-a - Math.PI / 2));
            }
        }
    }

    private static final String[] ROMAN = {"XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI"};

    private final int cageTicks = i("cage-ticks", 80), clockTicks = i("clock-ticks", 180), afterTicks = i("after-ticks", 80);
    private final double radius = d("radius", 35), skyH = d("sky-height", 42), bigR = d("big-dial-radius", 18);
    private final int maxTargets = i("max-targets", 12), smallDials = i("small-dials", 7);
    private final double damage = d("damage", 100000);

    private final ChronoCages cages;
    private final RingFx ringA, ringB;
    private final BlockDisplay beam;
    private final List<Dial> dials = new ArrayList<>();
    private final Vector[] dialOff;
    private final Location sky, center;
    private ItemDisplay clock;
    private Phase phase = Phase.CAGE;
    private int phaseAge;

    public ThirteenthHourRun(GodWandPlugin plugin, Player p) {
        super(plugin, p, SkillId.THE_THIRTEENTH_HOUR);
        center = p.getLocation().clone();
        sky = center.clone().add(0, skyH, 0);
        cages = new ChronoCages(scope, world);
        ringA = new RingFx(scope, pc(36), 0.22f, Bukkit.createBlockData(Material.YELLOW_CONCRETE), center);
        ringB = new RingFx(scope, pc(28), 0.16f, Bukkit.createBlockData(Material.WHITE_CONCRETE), center);
        beam = Fx.bright(Fx.beam(scope, center, center.clone().add(0, 1, 0), 0.1f, Bukkit.createBlockData(Material.WHITE_CONCRETE)));
        dials.add(new Dial(bigR, true));
        int n = pc(smallDials);
        dialOff = new Vector[n];
        for (int k = 0; k < n; k++) {
            dials.add(new Dial(Util.rnd(4, 7), false));
            double a = k * Util.TAU / n + Util.rnd() * 0.4, r = Util.rnd(bigR + 6, bigR + 22);
            dialOff[k] = new Vector(Math.cos(a) * r, Util.rnd(-5, 8), Math.sin(a) * r);
        }
        int c = 0;
        for (LivingEntity le : world.getNearbyLivingEntities(center, radius)) {
            if (c >= pc(maxTargets)) break;
            if (le.equals(p) || le instanceof ArmorStand) continue;
            if (le instanceof Player && !hitPlayers()) continue;
            cages.add(le); c++;
        }
        p.sendActionBar(Component.text("Chronomancy's Ultimate is finally ready!", NamedTextColor.GOLD));
        sound(center, Sound.BLOCK_BEACON_DEACTIVATE, 3f, 0.5f);
    }

    @Override
    protected void onEnd(boolean cancelled) {
        cages.release();
        for (Player p : playersNear(center, 200)) p.resetPlayerTime();
        finishTerrain(bl -> { });
    }

    @Override
    protected boolean onTick() {
        phaseAge++;
        double rot = age * 0.05;
        switch (phase) {
            case CAGE -> {
                drawGround(Math.min(1, phaseAge / (double) cageTicks), rot);
                cages.update();
                night();
                if (phaseAge >= cageTicks) { phase = Phase.CLOCKS; phaseAge = 0; }
            }
            case CLOCKS -> {
                double p = Math.min(1, phaseAge / (double) clockTicks);
                drawGround(1, rot); cages.update(); night();
                drawClocks(Util.easeOut(Math.min(1, p * 2)), rot);
                Fx.updateBeam(beam, center, center.clone().add(0, skyH, 0), 0.5f, 2);
                if (phaseAge == 10) player.showTitle(Title.title(Component.text("THE THIRTEENTH HOUR", TextColor.color(0xF2D36B)), Component.empty(),
                        Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(2500), Duration.ofMillis(500))));
                if (phaseAge >= clockTicks) judge();
            }
            case JUDGE -> {
                drawGround(1, rot); drawClocks(1, rot * 3);
                if (phaseAge % 3 == 0) world.spawnParticle(Particle.END_ROD, center.clone().add(0, 3, 0), pc(30), 14, 8, 14, 0.2, null, true);
                if (phaseAge >= 40) { phase = Phase.AFTER; phaseAge = 0; }
            }
            case AFTER -> {
                double k = Math.max(0.02, 1 - phaseAge / (double) afterTicks);
                drawGround(k, rot); drawClocks(k, rot);
                if (clock != null) Fx.aimItem(clock, player.getEyeLocation().add(player.getEyeLocation().getDirection().multiply(2)).add(0, 1.2, 0),
                        new Vector(Math.cos(age * 0.2), 0.3, Math.sin(age * 0.2)), 1.6f, 1);
                world.spawnParticle(Particle.CHERRY_LEAVES, player.getLocation().add(0, 2, 0), pc(4), 3, 2, 3, 0.02, null, true);
                if (phaseAge >= afterTicks) { scope.clear(); phase = Phase.WAIT; phaseAge = 0; }
            }
            case WAIT -> { return phaseAge >= 20; }
        }
        return false;
    }

    private void night() {
        if (age % 10 == 0) {
            darken(center, 120, 18500);
            for (Player p : playersNear(center, 100)) plugin.packetFx().tint(p, TextColor.color(0x8A8F99), 2, 2, 14, 6);
        }
    }

    private void drawGround(double p, double rot) {
        double e = Util.easeOut(p);
        Location pl = center.clone().add(0, 0.08, 0);
        ringA.update(pl, 9 * e, rot, 0, 0, 0.22f, 2);
        ringB.update(pl, 5.5 * e, -rot * 1.5, 0, 0, 0.16f, 2);
        if (age % 3 == 0) for (int k = 0; k < pc(24); k++) {
            double a = rot + k * Util.TAU / pc(24);
            Fx.dustT(pl.clone().add(Math.cos(a) * 9 * e, 0.1, Math.sin(a) * 9 * e), Color.fromRGB(255, 240, 150), Color.WHITE, 1.3f, 1, 0.03);
        }
    }

    private void drawClocks(double e, double rot) {
        for (int k = 0; k < dials.size(); k++) {
            Dial d = dials.get(k);
            if (k == 0) d.update(sky, bigR * e + 0.1, rot * 8, 0.6);
            else d.update(sky.clone().add(dialOff[k - 1]), (4 + (k % 3)) * e + 0.1, rot * 8 * (k % 2 == 0 ? 1 : -1), 0.9);
        }
    }

    private void judge() {
        phase = Phase.JUDGE; phaseAge = 0;
        List<LivingEntity> victims = cages.targets();
        for (Location l : cages.shatter())
            swarm.debris(l, Bukkit.createBlockData(Material.WHITE_STAINED_GLASS), new Vector(Util.rnd(-.5, .5), Util.rnd(0, .5), Util.rnd(-.5, .5)), 30);
        for (LivingEntity le : victims) if (le.isValid()) { le.setNoDamageTicks(0); le.damage(dm(damage), player); }
        cages.release();
        player.showTitle(Title.title(Component.empty(), Component.text("Your time was never yours to keep.", TextColor.color(0xF2D36B)),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(2200), Duration.ofMillis(600))));
        screenFlash(center, 120, 0xFFF3B0, 3, 6);
        sound(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 5f, 0.7f);
        sound(center, Sound.BLOCK_BELL_RESONATE, 5f, 0.6f);
        wave(center, 40, 28, 0.6f, Material.WHITE_CONCRETE);
        wave(center, 26, 22, 0.4f, Material.YELLOW_CONCRETE);
        for (Player p : playersNear(center, 200)) p.resetPlayerTime();
        clock = Fx.item(scope, player.getEyeLocation(), new ItemStack(Material.CLOCK), 1.6f, 1);
    }
}
