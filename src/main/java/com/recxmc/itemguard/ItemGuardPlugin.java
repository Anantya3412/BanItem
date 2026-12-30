package com.recxmc.itemguard;

import org.bukkit.*;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.command.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.stream.Collectors;

public final class ItemGuardPlugin extends JavaPlugin implements Listener, TabCompleter {
    @Override public void onEnable() {
        saveDefaultConfig();
        for (String cmd : List.of("itemban", "itemunban", "itemlimit", "enchantlimit", "enchant")) {
            Objects.requireNonNull(getCommand(cmd)).setTabCompleter(this);
            getCommand(cmd).setExecutor(this::execute);
        }
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("RecXMC ItemGuard 1.1.0 enabled.");
    }

    private boolean execute(CommandSender s, Command c, String label, String[] a) {
        String cmd = c.getName().toLowerCase(Locale.ROOT);
        if (!s.hasPermission("recxmc.itemguard.admin")) { s.sendMessage(ChatColor.RED + "No permission."); return true; }
        if (cmd.equals("itemban") || cmd.equals("itemunban")) {
            if (a.length != 1) return usage(s, "/" + cmd + " <item>");
            Material m = material(a[0]);
            if (m == null) { s.sendMessage(ChatColor.RED + "Unknown item. Use tab suggestions."); return true; }
            List<String> list = new ArrayList<>(getConfig().getStringList("banned-items"));
            list.removeIf(x -> x.equalsIgnoreCase(m.name()));
            if (cmd.equals("itemban")) list.add(m.name());
            getConfig().set("banned-items", list); saveConfig();
            s.sendMessage(color("&a" + m.name() + (cmd.equals("itemban") ? " banned." : " unbanned.")));
            return true;
        }
        if (cmd.equals("itemlimit")) {
            if (a.length != 2) return usage(s, "/itemlimit <item> <amount>");
            Material m = material(a[0]); Integer amount = integer(a[1]);
            if (m == null || amount == null || amount < 0) { s.sendMessage(ChatColor.RED + "Invalid item or amount."); return true; }
            getConfig().set("item-limits." + m.name(), amount); saveConfig();
            s.sendMessage(color("&aServer-wide limit for " + m.name() + " set to " + amount + "."));
            return true;
        }
        if (cmd.equals("enchantlimit")) {
            if (a.length != 2) return usage(s, "/enchantlimit <enchantment> <level>");
            Enchantment e = enchant(a[0]); Integer level = integer(a[1]);
            if (e == null || level == null || level < 1 || level > e.getMaxLevel()) {
                s.sendMessage(ChatColor.RED + "Invalid enchantment or level. Maximum: " + (e == null ? "?" : e.getMaxLevel())); return true;
            }
            getConfig().set("enchantment-limits." + e.getKey(), level); saveConfig();
            s.sendMessage(color("&aMaximum " + e.getKey() + " level set to " + level + "."));
            return true;
        }
        if (cmd.equals("enchant")) {
            if (a.length == 2 && a[0].equalsIgnoreCase("ban")) {
                Enchantment e = enchant(a[1]);
                if (e == null) { s.sendMessage(ChatColor.RED + "Unknown enchantment."); return true; }
                List<String> list = new ArrayList<>(getConfig().getStringList("banned-enchantments"));
                if (list.stream().noneMatch(x -> x.equalsIgnoreCase(e.getKey().toString()))) list.add(e.getKey().toString());
                getConfig().set("banned-enchantments", list); saveConfig();
                s.sendMessage(color("&cBanned enchantment " + e.getKey() + "."));
                return true;
            }
            if (a.length == 2 && a[0].equalsIgnoreCase("unban")) {
                Enchantment e = enchant(a[1]);
                if (e == null) { s.sendMessage(ChatColor.RED + "Unknown enchantment."); return true; }
                List<String> list = new ArrayList<>(getConfig().getStringList("banned-enchantments"));
                list.removeIf(x -> x.equalsIgnoreCase(e.getKey().toString()));
                getConfig().set("banned-enchantments", list); saveConfig();
                s.sendMessage(color("&aUnbanned " + e.getKey() + ".")); return true;
            }
            return usage(s, "/enchant <ban|unban> <enchantment>");
        }
        return true;
    }

    private boolean usage(CommandSender s, String msg) { s.sendMessage(color("&eUsage: " + msg)); return true; }
    private static Integer integer(String x) { try { return Integer.parseInt(x); } catch (Exception ex) { return null; } }
    private static Material material(String x) { return Material.matchMaterial(x); }
    private static Enchantment enchant(String x) {
        String key = x.toLowerCase(Locale.ROOT).replace(' ', '_');
        if (!key.contains(":")) key = "minecraft:" + key;
        NamespacedKey nk = NamespacedKey.fromString(key);
        if (nk != null) { Enchantment e = Enchantment.getByKey(nk); if (e != null) return e; }
        for (Enchantment e : Enchantment.values())
            if (e.getKey().getKey().equalsIgnoreCase(x) || e.getKey().toString().equalsIgnoreCase(x)) return e;
        return null;
    }
    private static String color(String s) { return ChatColor.translateAlternateColorCodes('&', s); }
    private boolean banned(Material m) { return getConfig().getStringList("banned-items").stream().anyMatch(x -> x.equalsIgnoreCase(m.name())); }
    private int limit(Material m) { return getConfig().getInt("item-limits." + m.name(), -1); }

    // Scan loaded inventories and dropped items for a live server-wide count.
    private int countServer(Material material) {
        int total = 0;
        for (Player p : Bukkit.getOnlinePlayers()) total += count(p.getInventory(), material);
        for (World w : Bukkit.getWorlds()) {
            for (Chunk chunk : w.getLoadedChunks()) {
                for (BlockState state : chunk.getTileEntities()) if (state instanceof Container container)
                    total += count(container.getInventory(), material);
                for (Item item : chunk.getEntities().length == 0 ? new Item[0] :
                        Arrays.stream(chunk.getEntities()).filter(e -> e instanceof Item).map(e -> (Item)e).toArray(Item[]::new))
                    if (item.getItemStack().getType() == material) total += item.getItemStack().getAmount();
            }
        }
        return total;
    }
    private int count(Inventory inv, Material m) {
        int n = 0; for (ItemStack it : inv.getContents()) if (it != null && it.getType() == m) n += it.getAmount(); return n;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void craft(PrepareItemCraftEvent e) {
        ItemStack result = e.getInventory().getResult(); if (result == null) return;
        Material m = result.getType();
        if (banned(m) || fullForCraft(m, result.getAmount())) e.getInventory().setResult(null);
    }
    private boolean fullForCraft(Material m, int amount) { int max = limit(m); return max >= 0 && countServer(m) + amount > max; }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void pickup(EntityPickupItemEvent e) {
        Material m = e.getItem().getItemStack().getType();
        if (banned(m)) { e.setCancelled(true); return; }
        int max = limit(m);
        if (max >= 0 && countServer(m) >= max) e.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void click(InventoryClickEvent e) {
        ItemStack current = e.getCurrentItem();
        if (current != null && !current.getType().isAir() && banned(current.getType())) {
            e.setCancelled(true); return;
        }
        ItemStack cursor = e.getCursor();
        if (cursor != null && !cursor.getType().isAir() && banned(cursor.getType())) e.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void drag(InventoryDragEvent e) {
        ItemStack old = e.getOldCursor();
        if (old != null && banned(old.getType())) e.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void place(BlockPlaceEvent e) { if (banned(e.getItemInHand().getType())) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void enchant(EnchantItemEvent e) {
        e.getEnchantsToAdd().entrySet().removeIf(x -> isEnchantBanned(x.getKey()));
        e.getEnchantsToAdd().replaceAll((en, lvl) -> Math.min(lvl, getConfig().getInt("enchantment-limits." + en.getKey(), en.getMaxLevel())));
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void anvil(PrepareAnvilEvent e) {
        ItemStack result = e.getResult(); if (result == null || !result.hasItemMeta()) return;
        boolean changed = false;
        for (Enchantment en : new HashSet<>(result.getEnchantments().keySet())) {
            if (isEnchantBanned(en)) { result.removeEnchantment(en); changed = true; }
            else {
                int max = getConfig().getInt("enchantment-limits." + en.getKey(), en.getMaxLevel());
                if (result.getEnchantmentLevel(en) > max) {
                    result.removeEnchantment(en); if (max > 0) result.addUnsafeEnchantment(en, max); changed = true;
                }
            }
        }
        if (changed) e.setResult(result);
    }
    private boolean isEnchantBanned(Enchantment e) {
        return getConfig().getStringList("banned-enchantments").stream().anyMatch(x -> x.equalsIgnoreCase(e.getKey().toString()));
    }

    @Override public List<String> onTabComplete(CommandSender s, Command c, String alias, String[] a) {
        String cmd = c.getName().toLowerCase(Locale.ROOT);
        if (cmd.equals("itemban") || cmd.equals("itemunban") || cmd.equals("itemlimit")) {
            if (a.length == 1) return filter(Arrays.stream(Material.values()).filter(Material::isItem).map(Enum::name).collect(Collectors.toList()), a[0]);
            if (cmd.equals("itemlimit") && a.length == 2) return List.of("1","2","3","4","8","16","32","64");
        }
        if (cmd.equals("enchantlimit")) {
            if (a.length == 1) return filter(Arrays.stream(Enchantment.values()).map(x -> x.getKey().getKey()).collect(Collectors.toList()), a[0]);
            if (a.length == 2) {
                Enchantment e = enchant(a[0]); if (e == null) return List.of();
                List<String> levels = new ArrayList<>(); for (int i=1;i<=e.getMaxLevel();i++) levels.add(String.valueOf(i));
                return filter(levels, a[1]);
            }
        }
        if (cmd.equals("enchant")) {
            if (a.length == 1) return filter(List.of("ban","unban"), a[0]);
            if (a.length == 2 && (a[0].equalsIgnoreCase("ban") || a[0].equalsIgnoreCase("unban")))
                return filter(Arrays.stream(Enchantment.values()).map(x -> x.getKey().getKey()).collect(Collectors.toList()), a[1]);
        }
        return List.of();
    }
    private List<String> filter(Collection<String> values, String prefix) {
        return values.stream().filter(x -> x.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))).sorted().limit(100).toList();
    }
}
