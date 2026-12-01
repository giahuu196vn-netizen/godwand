package dev.godwand.wand;

import dev.godwand.GodWandPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/** Tạo / đọc / ghi trạng thái God Wand trong PersistentDataContainer (skill đang chọn, cooldown, charge). */
public final class WandItem {

    private final GodWandPlugin plugin;
    private final NamespacedKey keyWand, keySkill, keyCharge;

    public WandItem(GodWandPlugin plugin) {
        this.plugin = plugin;
        this.keyWand = new NamespacedKey(plugin, "wand");
        this.keySkill = new NamespacedKey(plugin, "skill");
        this.keyCharge = new NamespacedKey(plugin, "charge");
    }

    private NamespacedKey cdKey(SkillId id) { return new NamespacedKey(plugin, "cd_" + id.key()); }

    public ItemStack create() {
        Material mat = Material.matchMaterial(plugin.getConfig().getString("wand.material", "BLAZE_ROD"));
        ItemStack item = new ItemStack(mat == null ? Material.BLAZE_ROD : mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(MiniMessage.miniMessage()
                .deserialize(plugin.getConfig().getString("wand.name", "God Wand"))
                .decoration(TextDecoration.ITALIC, false));
        NamespacedKey model = NamespacedKey.fromString(plugin.getConfig().getString("wand.item-model", ""));
        if (model != null) meta.setItemModel(model);
        meta.setUnbreakable(true);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(keyWand, PersistentDataType.BYTE, (byte) 1);
        pdc.set(keySkill, PersistentDataType.STRING, SkillId.SPATIAL_PATH.key());
        pdc.set(keyCharge, PersistentDataType.INTEGER, 0);
        item.setItemMeta(meta);
        writeLore(item, SkillId.SPATIAL_PATH);
        return item;
    }

    public boolean isWand(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(keyWand, PersistentDataType.BYTE);
    }

    public SkillId skill(ItemStack item) {
        if (!isWand(item)) return SkillId.SPATIAL_PATH;
        String s = item.getItemMeta().getPersistentDataContainer().get(keySkill, PersistentDataType.STRING);
        SkillId id = s == null ? null : SkillId.byKey(s);
        return id == null ? SkillId.SPATIAL_PATH : id;
    }

    public SkillId skill(Player p) { return skill(p.getInventory().getItemInMainHand()); }

    public void setSkill(Player p, SkillId id) {
        ItemStack item = p.getInventory().getItemInMainHand();
        if (!isWand(item)) return;
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(keySkill, PersistentDataType.STRING, id.key());
        item.setItemMeta(meta);
        writeLore(item, id);
        p.getInventory().setItemInMainHand(item);
    }

    /** Thời điểm (epoch ms) kỹ năng sẵn sàng lại. */
    public long cooldownUntil(Player p, SkillId id) {
        ItemStack item = p.getInventory().getItemInMainHand();
        if (!isWand(item)) return 0;
        Long v = item.getItemMeta().getPersistentDataContainer().get(cdKey(id), PersistentDataType.LONG);
        return v == null ? 0 : v;
    }

    public void setCooldown(Player p, SkillId id, long untilMs) {
        ItemStack item = p.getInventory().getItemInMainHand();
        if (!isWand(item)) return;
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(cdKey(id), PersistentDataType.LONG, untilMs);
        item.setItemMeta(meta);
        p.getInventory().setItemInMainHand(item);
    }

    /** Ghi % charge (0-100) vào wand để HUD / resource pack (item model range_dispatch) đọc được. */
    public void setCharge(Player p, int percent) {
        ItemStack item = p.getInventory().getItemInMainHand();
        if (!isWand(item)) return;
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(keyCharge, PersistentDataType.INTEGER, percent);
        item.setItemMeta(meta);
        p.getInventory().setItemInMainHand(item);
    }

    private void writeLore(ItemStack item, SkillId id) {
        ItemMeta meta = item.getItemMeta();
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("Kỹ năng: ", NamedTextColor.GRAY)
                .append(Component.text(id.display(), id.color())).decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text(id.description(), NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, false));
        lore.add(Component.empty());
        lore.add(Component.text("F: vòng chọn  |  Chuột phải: dùng", NamedTextColor.DARK_GRAY)
                .decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("Shift+Chuột phải: kỹ năng kế tiếp", NamedTextColor.DARK_GRAY)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);
        item.setItemMeta(meta);
    }
}
