package com.facumc.anuncios;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class MenuAnuncios implements Listener {

    private final FacuAnuncios plugin;
    private final GestorAnuncios gestor;
    private final Map<UUID, String> editando = new HashMap<>();

    public MenuAnuncios(FacuAnuncios plugin, GestorAnuncios gestor) {
        this.plugin = plugin;
        this.gestor = gestor;
    }

    public void abrirMenuPrincipal(Player jugador) {
        editando.remove(jugador.getUniqueId());
        Inventory inv = Bukkit.createInventory(null, 54, plugin.color("&8Anuncios - Selecciona uno"));

        int slot = 0;
        for (Map.Entry<String, FileConfiguration> entry : gestor.getConfigs().entrySet()) {
            if (slot >= 54) break;
            String id = entry.getKey();
            FileConfiguration cfg = entry.getValue();

            boolean act = cfg.getBoolean("activado", true);
            String tipo = cfg.getString("tipo", "CHAT").toUpperCase();
            List<String> msgs = cfg.getStringList("mensajes");
            List<String> mundos = cfg.getStringList("mundos");

            Material mat = tipo.equals("BOSSBAR") ? Material.DRAGON_HEAD : (act ? Material.WRITABLE_BOOK : Material.BOOK);
            ItemStack item = new ItemStack(mat);
            ItemMeta meta = item.getItemMeta();
            meta.displayName(plugin.color("&e&lAnuncio: &f" + id));

            List<Component> lore = new ArrayList<>();
            lore.add(plugin.color("&7Archivo: &f" + id + ".yml"));
            lore.add(plugin.color("&7Estado: " + (act ? "&aActivado" : "&cDesactivado")));
            lore.add(plugin.color("&7Formato: " + (tipo.equals("BOSSBAR") ? "&dBarra del Dragón" : "&bChat")));
            lore.add(plugin.color("&7Mundos: &b" + (mundos.isEmpty() ? "Ninguno" : String.join(", ", mundos))));
            lore.add(Component.empty());
            for (String l : msgs) {
                lore.add(plugin.color(" &8» &r" + l));
            }
            lore.add(Component.empty());
            lore.add(plugin.color("&aClic izquierdo: &7Elegir mundos"));
            lore.add(plugin.color("&dClic derecho: &7Cambiar Chat / Barra"));
            lore.add(plugin.color("&eShift + Clic: &7Activar / Desactivar"));

            meta.lore(lore);
            item.setItemMeta(meta);
            inv.setItem(slot++, item);
        }

        jugador.openInventory(inv);
    }

        public void abrirMenuMundos(Player jugador, String id) {
        FileConfiguration cfg = gestor.getConfigAnuncio(id);
        if (cfg == null) return;

        editando.put(jugador.getUniqueId(), id);
        Inventory inv = Bukkit.createInventory(null, 54, plugin.color("&8Mundos de: &6" + id));

        List<String> activos = cfg.getStringList("mundos");
        int slot = 0;

        for (World w : Bukkit.getWorlds()) {
            if (slot >= 45) break;
            String nombre = w.getName();
            boolean ok = activos.stream().anyMatch(m -> m.equalsIgnoreCase(nombre));

            ItemStack item = new ItemStack(ok ? Material.LIME_WOOL : Material.RED_WOOL);
            ItemMeta meta = item.getItemMeta();
            meta.displayName(plugin.color((ok ? "&a&l" : "&c&l") + nombre));

            List<Component> lore = new ArrayList<>();
            lore.add(plugin.color("&7Estado: " + (ok ? "&aACTIVADO" : "&cDESACTIVADO")));
            lore.add(plugin.color("&eClic para cambiar"));
            meta.lore(lore);

            item.setItemMeta(meta);
            inv.setItem(slot++, item);
        }

        ItemStack volver = new ItemStack(Material.ARROW);
        ItemMeta metaV = volver.getItemMeta();
        metaV.displayName(plugin.color("&c« Volver"));
        volver.setItemMeta(metaV);
        inv.setItem(49, volver);

        jugador.openInventory(inv);
    }

    @EventHandler
    public void alClic(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;

        String titulo = LegacyComponentSerializer.legacySection().serialize(e.getView().title());
        boolean p1 = titulo.contains("Anuncios - Selecciona uno");
        boolean p2 = titulo.contains("Mundos de:");
        if (!p1 && !p2) return;

        e.setCancelled(true);
        ItemStack it = e.getCurrentItem();
        if (it == null || it.getType() == Material.AIR || !it.hasItemMeta()) return;

        String nom = LegacyComponentSerializer.legacySection().serialize(it.getItemMeta().displayName());

        if (p1) {
            String id = nom.replace("§e§lAnuncio: §f", "").trim();
            FileConfiguration cfg = gestor.getConfigAnuncio(id);
            if (cfg == null) return;

            if (e.isShiftClick()) {
                cfg.set("activado", !cfg.getBoolean("activado", true));
                gestor.guardar(id);
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
                abrirMenuPrincipal(p);
            } else if (e.isRightClick()) {
                String t = cfg.getString("tipo", "CHAT").toUpperCase();
                cfg.set("tipo", t.equals("BOSSBAR") ? "CHAT" : "BOSSBAR");
                gestor.guardar(id);
                p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.5f);
                abrirMenuPrincipal(p);
            } else {
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
                abrirMenuMundos(p, id);
            }
            return;
        }

        if (p2) {
            if (it.getType() == Material.ARROW) {
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
                abrirMenuPrincipal(p);
                return;
            }

            String id = editando.get(p.getUniqueId());
            FileConfiguration cfg = gestor.getConfigAnuncio(id);
            if (id == null || cfg == null) return;

            String mundo = nom.replace("§a§l", "").replace("§c§l", "").trim();
            List<String> mundos = new ArrayList<>(cfg.getStringList("mundos"));

            if (!mundos.removeIf(m -> m.equalsIgnoreCase(mundo))) {
                mundos.add(mundo);
            }

            cfg.set("mundos", mundos);
            gestor.guardar(id);
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
            abrirMenuMundos(p, id);
        }
    }
}
