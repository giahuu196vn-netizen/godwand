package dev.godwand.core;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.concurrent.ThreadLocalRandom;

/** Một khối bay (BlockDisplay) có vị trí/vận tốc riêng - dùng cho xoáy, mảnh vỡ, khối bị hút. */
public final class Piece {
    public final BlockDisplay display;
    public final Vector pos;
    public final Vector vel = new Vector();
    public final float size;
    public int age, life = -1;
    public boolean ballistic, orbit;
    public double a, r, h;               // toạ độ trụ quanh lõi (khi orbit = true)
    private final Vector3f axis;
    private final float spinSpeed;
    private float angle;

    Piece(BlockDisplay display, Location l, float size) {
        this.display = display;
        this.pos = l.toVector();
        this.size = size;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        this.axis = new Vector3f(rnd.nextFloat() - 0.5f, rnd.nextFloat() + 0.1f, rnd.nextFloat() - 0.5f).normalize();
        this.spinSpeed = 0.1f + rnd.nextFloat() * 0.25f;
    }

    /** Biến thành mảnh vỡ rơi theo đạn đạo. */
    public void launch(Vector v, int life) {
        vel.copy(v);
        ballistic = true;
        orbit = false;
        this.life = life;
        this.age = 0;
    }

    void render(World w) {
        if (!display.isValid()) return;
        display.teleport(pos.toLocation(w));
        if ((age & 1) == 0) {
            angle += spinSpeed * 2;
            float s = size;
            if (life > 0 && life - age < 6) s = size * Math.max(0.05f, (life - age) / 6f);
            Quaternionf q = new Quaternionf().rotateAxis(angle, axis);
            Fx.animate(display, Fx.centered(new Vector3f(s, s, s), q), 2);
        }
    }
}
