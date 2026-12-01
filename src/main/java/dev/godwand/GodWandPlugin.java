package dev.godwand;

import dev.godwand.command.GodWandCommand;
import dev.godwand.core.SkillManager;
import dev.godwand.listener.WandListener;
import dev.godwand.packet.PacketFx;
import dev.godwand.wand.WandItem;
import dev.godwand.wand.WheelManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class GodWandPlugin extends JavaPlugin {

    private Settings settings;
    private WandItem wand;
    private SkillManager skills;
    private WheelManager wheel;
    private PacketFx packetFx;
    private dev.godwand.core.TerrainHistory history;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = Settings.load(getConfig());
        wand = new WandItem(this);
        history = new dev.godwand.core.TerrainHistory(this);
        skills = new SkillManager(this);
        wheel = new WheelManager(this);
        packetFx = PacketFx.create(this);

        getServer().getPluginManager().registerEvents(new WandListener(this), this);
        var cmd = getCommand("godwand");
        if (cmd != null) {
            var handler = new GodWandCommand(this);
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }
        skills.start();
        wheel.start();
        getLogger().info("God Wand bật. PacketFx = " + packetFx.name());
    }

    @Override
    public void onDisable() {
        if (wheel != null) wheel.closeAll();
        if (skills != null) skills.shutdown();
    }

    public void reloadAll() {
        reloadConfig();
        settings = Settings.load(getConfig());
        packetFx = PacketFx.create(this);
    }

    public Settings settings() { return settings; }
    public WandItem wand() { return wand; }
    public SkillManager skills() { return skills; }
    public dev.godwand.core.TerrainHistory history() { return history; }
    public WheelManager wheel() { return wheel; }
    public PacketFx packetFx() { return packetFx; }
}
