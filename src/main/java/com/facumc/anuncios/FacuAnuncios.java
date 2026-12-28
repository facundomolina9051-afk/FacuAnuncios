package com.facumc.anuncios;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class FacuAnuncios extends JavaPlugin implements CommandExecutor, Listener {

    private File carpetaAnuncios;
    private final Map<String, FileConfiguration> anunciosCargados = new LinkedHashMap<>();
    private final Map<String, File> archivosAnuncios = new HashMap<>();

    private BukkitTask tareaAnuncios;
    private int indiceActual = 0;

    private final Map<UUID, String> editandoAnuncio = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        cargarCarpetaAnuncios();
        getServer().getPluginManager().registerEvents(this, this);

        registrarComando("anuncios");
        registrarComando("anuncio");

        iniciarAnunciosAutomaticos();
        getLogger().info("FacuAnuncios activado correctamente! Anuncios cargados: " + anunciosCargados.size());
    }

    @Override
    public void onDisable() {
        if (tareaAnuncios != null) {
            tareaAnuncios.cancel();
        }
    }

    private void registrarComando(String nombre) {
        PluginCommand cmd = getCommand(nombre);
        if (cmd != null) {
            cmd.setExecutor(this);
        }
    }

       public void cargarCarpetaAnuncios() {
        anunciosCargados.clear();
        archivosAnuncios.clear();

        carpetaAnuncios = new File(getDataFolder(), "anuncios");
        if (!carpetaAnuncios.exists()) {
            carpetaAnuncios.mkdirs();
            crearAnunciosDeEjemplo();
        }

        File[] archivos = carpetaAnuncios.listFiles((dir, nombre) -> nombre.toLowerCase().endsWith(".yml"));
        if (archivos != null) {
            Arrays.sort(archivos);
            for (File archivo : archivos) {
                String id = archivo.getName().substring(0, archivo.getName().length() - 4);
                FileConfiguration cfg = YamlConfiguration.loadConfiguration(archivo);
                anunciosCargados.put(id, cfg);
                archivosAnuncios.put(id, archivo);
            }
        }
    }

    private void crearAnunciosDeEjemplo() {
        File ejemploChat = new File(carpetaAnuncios, "kits.yml");
        FileConfiguration cfgChat = YamlConfiguration.loadConfiguration(ejemploChat);
        cfgChat.set("activado", true);
        cfgChat.set("tipo", "CHAT");
        cfgChat.set("mundos", Arrays.asList("survival", "world"));
        cfgChat.set("mensajes", List.of("&e¡Recuerda reclamar tus kits diarios usando &a/kits&e!"));

        File ejemploBossBar = new File(carpetaAnuncios, "tienda.yml");
        FileConfiguration cfgBoss = YamlConfiguration.loadConfiguration(ejemploBossBar);
        cfgBoss.set("activado", true);
        cfgBoss.set("tipo", "BOSSBAR");
        cfgBoss.set("bossbar-color", "PURPLE");
        cfgBoss.set("bossbar-duracion", 10);
        cfgBoss.set("mundos", Arrays.asList("survival", "world"));
        cfgBoss.set("mensajes", List.of("&d&lTIENDA FACUMC &8» &fConsigue rangos como &dFACUMC+ &fen &e/tienda"));

        try {
            cfgChat.save(ejemploChat);
            cfgBoss.save(ejemploBossBar);
        } catch (IOException e) {
            getLogger().severe("No se pudieron crear los anuncios de ejemplo: " + e.getMessage());
        }
    }

    public void guardarAnuncio(String id) {
        File archivo = archivosAnuncios.get(id);
        FileConfiguration cfg = anunciosCargados.get(id);
        if (archivo == null || cfg == null) return;
        try {
            cfg.save(archivo);
        } catch (IOException e) {
            getLogger().severe("No se pudo guardar el anuncio " + id + ".yml: " + e.getMessage());
        }
    }

    public void iniciarAnunciosAutomaticos() {
        if (tareaAnuncios != null) {
            tareaAnuncios.cancel();
        }

        if (!getConfig().getBoolean("automaticos.activado", true)) {
            return;
        }

        long segundos = getConfig().getLong("automaticos.intervalo-segundos", 300L);
        long ticks = Math.max(20L, segundos * 20L);

        tareaAnuncios = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (anunciosCargados.isEmpty() || Bukkit.getOnlinePlayers().isEmpty()) {
                return;
            }

            List<String> ids = new ArrayList<>(anunciosCargados.keySet());
            if (indiceActual >= ids.size()) {
                indiceActual = 0;
            }

            String idAnuncio = ids.get(indiceActual);
            indiceActual++;

            enviarAnuncioPorId(idAnuncio);
        }, ticks, ticks);
    }

      private void enviarAnuncioPorId(String id) {
        FileConfiguration cfg = anunciosCargados.get(id);
        if (cfg == null || !cfg.getBoolean("activado", true)) {
            return;
        }

        List<String> lineas = cfg.getStringList("mensajes");
        if (lineas.isEmpty()) return;

        List<String> mundosPermitidos = cfg.getStringList("mundos");
        if (mundosPermitidos.isEmpty()) return;

        String tipo = cfg.getString("tipo", "CHAT").toUpperCase();
        Sound sonido = obtenerSonido();

        List<Player> destinatarios = new ArrayList<>();
        for (Player jugador : Bukkit.getOnlinePlayers()) {
            String mundoJugador = jugador.getWorld().getName();
            if (mundosPermitidos.stream().anyMatch(m -> m.equalsIgnoreCase(mundoJugador))) {
                destinatarios.add(jugador);
            }
        }

        if (destinatarios.isEmpty()) return;

        if (tipo.equals("BOSSBAR")) {
            mostrarBossBar(cfg, lineas.get(0), destinatarios, sonido);
        } else {
            mostrarChat(lineas, destinatarios, sonido);
        }
    }

    private void mostrarChat(List<String> lineas, List<Player> destinatarios, Sound sonido) {
        String prefijo = getConfig().getString("formato.prefijo", "&8[&6&lFACUMC&8] &r");
        boolean usarDecoracion = getConfig().getBoolean("formato.lineas-decorativas", true);
        String lineaDecorativa = getConfig().getString("formato.linea", "&8&m----------------------------------------");

        for (Player jugador : destinatarios) {
            if (usarDecoracion) {
                jugador.sendMessage(Component.empty());
                jugador.sendMessage(color(lineaDecorativa));
            }

            for (int i = 0; i < lineas.size(); i++) {
                String texto = (i == 0 ? prefijo : "") + lineas.get(i);
                jugador.sendMessage(color(texto));
            }

            if (usarDecoracion) {
                jugador.sendMessage(color(lineaDecorativa));
                jugador.sendMessage(Component.empty());
            }

            if (sonido != null) {
                jugador.playSound(jugador.getLocation(), sonido, 1.0f, 1.0f);
            }
        }
    }

    private void mostrarBossBar(FileConfiguration cfg, String texto, List<Player> destinatarios, Sound sonido) {
        String colorNombre = cfg.getString("bossbar-color", "PURPLE").toUpperCase();
        int duracionSegundos = Math.max(1, cfg.getInt("bossbar-duracion", 10));

        BossBar.Color barColor;
        try {
            barColor = BossBar.Color.valueOf(colorNombre);
        } catch (IllegalArgumentException e) {
            barColor = BossBar.Color.PURPLE;
        }

        BossBar barra = BossBar.bossBar(color(texto), 1.0f, barColor, BossBar.Overlay.PROGRESS);

        for (Player jugador : destinatarios) {
            jugador.showBossBar(barra);
            if (sonido != null) {
                jugador.playSound(jugador.getLocation(), sonido, 1.0f, 1.0f);
            }
        }

        long totalTicks = duracionSegundos * 20L;
        final long[] transcurrido = {0};

        Bukkit.getScheduler().runTaskTimer(this, tarea -> {
            transcurrido[0] += 2L;
            float progreso = 1.0f - ((float) transcurrido[0] / (float) totalTicks);

            if (progreso <= 0.0f) {
                for (Player jugador : destinatarios) {
                    if (jugador.isOnline()) {
                        jugador.hideBossBar(barra);
                    }
                }
                tarea.cancel();
            } else {
                barra.progress(Math.max(0.0f, Math.min(1.0f, progreso)));
            }
        }, 2L, 2L);
    }

    private Sound obtenerSonido() {
        String nombreSonido = getConfig().getString("formato.sonido", "ENTITY_EXPERIENCE_ORB_PICKUP");
        if (nombreSonido == null || nombreSonido.equalsIgnoreCase("NONE") || nombreSonido.isEmpty()) {
            return null;
        }
        try {
            return Sound.valueOf(nombreSonido.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private Component color(String texto) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(texto);
    }

        private void enviarAnuncioPorId(String id) {
        FileConfiguration cfg = anunciosCargados.get(id);
        if (cfg == null || !cfg.getBoolean("activado", true)) {
            return;
        }

        List<String> lineas = cfg.getStringList("mensajes");
        if (lineas.isEmpty()) return;

        List<String> mundosPermitidos = cfg.getStringList("mundos");
        if (mundosPermitidos.isEmpty()) return;

        String tipo = cfg.getString("tipo", "CHAT").toUpperCase();
        Sound sonido = obtenerSonido();

        List<Player> destinatarios = new ArrayList<>();
        for (Player jugador : Bukkit.getOnlinePlayers()) {
            String mundoJugador = jugador.getWorld().getName();
            if (mundosPermitidos.stream().anyMatch(m -> m.equalsIgnoreCase(mundoJugador))) {
                destinatarios.add(jugador);
            }
        }

        if (destinatarios.isEmpty()) return;

        if (tipo.equals("BOSSBAR")) {
            mostrarBossBar(cfg, lineas.get(0), destinatarios, sonido);
        } else {
            mostrarChat(lineas, destinatarios, sonido);
        }
    }

    private void mostrarChat(List<String> lineas, List<Player> destinatarios, Sound sonido) {
        String prefijo = getConfig().getString("formato.prefijo", "&8[&6&lFACUMC&8] &r");
        boolean usarDecoracion = getConfig().getBoolean("formato.lineas-decorativas", true);
        String lineaDecorativa = getConfig().getString("formato.linea", "&8&m----------------------------------------");

        for (Player jugador : destinatarios) {
            if (usarDecoracion) {
                jugador.sendMessage(Component.empty());
                jugador.sendMessage(color(lineaDecorativa));
            }

            for (int i = 0; i < lineas.size(); i++) {
                String texto = (i == 0 ? prefijo : "") + lineas.get(i);
                jugador.sendMessage(color(texto));
            }

            if (usarDecoracion) {
                jugador.sendMessage(color(lineaDecorativa));
                jugador.sendMessage(Component.empty());
            }

            if (sonido != null) {
                jugador.playSound(jugador.getLocation(), sonido, 1.0f, 1.0f);
            }
        }
    }

    private void mostrarBossBar(FileConfiguration cfg, String texto, List<Player> destinatarios, Sound sonido) {
        String colorNombre = cfg.getString("bossbar-color", "PURPLE").toUpperCase();
        int duracionSegundos = Math.max(1, cfg.getInt("bossbar-duracion", 10));

        BossBar.Color barColor;
        try {
            barColor = BossBar.Color.valueOf(colorNombre);
        } catch (IllegalArgumentException e) {
            barColor = BossBar.Color.PURPLE;
        }

        BossBar barra = BossBar.bossBar(color(texto), 1.0f, barColor, BossBar.Overlay.PROGRESS);

        for (Player jugador : destinatarios) {
            jugador.showBossBar(barra);
            if (sonido != null) {
                jugador.playSound(jugador.getLocation(), sonido, 1.0f, 1.0f);
            }
        }

        long totalTicks = duracionSegundos * 20L;
        final long[] transcurrido = {0};

        Bukkit.getScheduler().runTaskTimer(this, tarea -> {
            transcurrido[0] += 2L;
            float progreso = 1.0f - ((float) transcurrido[0] / (float) totalTicks);

            if (progreso <= 0.0f) {
                for (Player jugador : destinatarios) {
                    if (jugador.isOnline()) {
                        jugador.hideBossBar(barra);
                    }
                }
                tarea.cancel();
            } else {
                barra.progress(Math.max(0.0f, Math.min(1.0f, progreso)));
            }
        }, 2L, 2L);
    }

    private Sound obtenerSonido() {
        String nombreSonido = getConfig().getString("formato.sonido", "ENTITY_EXPERIENCE_ORB_PICKUP");
        if (nombreSonido == null || nombreSonido.equalsIgnoreCase("NONE") || nombreSonido.isEmpty()) {
            return null;
        }
        try {
            return Sound.valueOf(nombreSonido.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private Component color(String texto) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(texto);
    }
Usa el código con precaución.

FacuAnuncios.java — Parte 4 de 4

java
    public void abrirMenuPrincipal(Player jugador) {
        editandoAnuncio.remove(jugador.getUniqueId());
        Inventory inv = Bukkit.createInventory(null, 54, color("&8Anuncios - Selecciona uno"));

        int slot = 0;
        for (Map.Entry<String, FileConfiguration> entrada : anunciosCargados.entrySet()) {
            if (slot >= 54) break;
            String id = entrada.getKey();
            FileConfiguration cfg = entrada.getValue();

            boolean activado = cfg.getBoolean("activado", true);
            String tipo = cfg.getString("tipo", "CHAT").toUpperCase();
            List<String> mensajes = cfg.getStringList("mensajes");
            List<String> mundos = cfg.getStringList("mundos");

            Material icono = tipo.equals("BOSSBAR") ? Material.DRAGON_HEAD : (activado ? Material.WRITABLE_BOOK : Material.BOOK);
            ItemStack item = new ItemStack(icono);
            ItemMeta meta = item.getItemMeta();
            meta.displayName(color("&e&lAnuncio: &f" + id));

            List<Component> lore = new ArrayList<>();
            lore.add(color("&7Archivo: &f" + id + ".yml"));
            lore.add(color("&7Estado: " + (activado ? "&aActivado" : "&cDesactivado")));
            lore.add(color("&7Formato: " + (tipo.equals("BOSSBAR") ? "&dBarra del Dragón (BossBar)" : "&bChat")));
            lore.add(color("&7Mundos activos: &b" + (mundos.isEmpty() ? "Ninguno" : String.join(", ", mundos))));
            lore.add(Component.empty());
            lore.add(color("&7Vista previa:"));
            for (String linea : mensajes) {
                lore.add(color(" &8» &r" + linea));
            }
            lore.add(Component.empty());
            lore.add(color("&aClic izquierdo: &7Elegir mundos"));
            lore.add(color("&dClic derecho: &7Cambiar Chat / Barra Dragón"));
            lore.add(color("&eShift + Clic: &7Activar / Desactivar"));

            meta.lore(lore);
            item.setItemMeta(meta);
            inv.setItem(slot++, item);
        }

        jugador.openInventory(inv);
    }

    public void abrirMenuMundos(Player jugador, String idAnuncio) {
        FileConfiguration cfg = anunciosCargados.get(idAnuncio);
        if (cfg == null) return;

        editandoAnuncio.put(jugador.getUniqueId(), idAnuncio);
        Inventory inv = Bukkit.createInventory(null, 54, color("&8Mundos de: &6" + idAnuncio));

        List<String> mundosActivos = cfg.getStringList("mundos");
        int slot = 0;

        for (World mundo : Bukkit.getWorlds()) {
            if (slot >= 45) break;
            String nombreMundo = mundo.getName();
            boolean estaActivo = mundosActivos.stream().anyMatch(m -> m.equalsIgnoreCase(nombreMundo));

            ItemStack item = new ItemStack(estaActivo ? Material.LIME_WOOL : Material.RED_WOOL);
            ItemMeta meta = item.getItemMeta();
            meta.displayName(color((estaActivo ? "&a&l" : "&c&l") + nombreMundo));

            List<Component> lore = new ArrayList<>();
            lore.add(color("&7Estado: " + (estaActivo ? "&aACTIVADO en este mundo" : "&cDESACTIVADO en este mundo")));
            lore.add(Component.empty());
            lore.add(color("&eHaz clic para cambiar"));

            meta.lore(lore);
            item.setItemMeta(meta);
            inv.setItem(slot++, item);
        }

        ItemStack volver = new ItemStack(Material.ARROW);
        ItemMeta metaVolver = volver.getItemMeta();
        metaVolver.displayName(color("&c« Volver a la lista de anuncios"));
        volver.setItemMeta(metaVolver);
        inv.setItem(49, volver);

        jugador.openInventory(inv);
    }

    @EventHandler
    public void alHacerClicEnMenu(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player jugador)) return;

        String titulo = LegacyComponentSerializer.legacySection().serialize(event.getView().title());
        boolean esMenuPrincipal = titulo.contains("Anuncios - Selecciona uno");
        boolean esMenuMundos = titulo.contains("Mundos de:");

        if (!esMenuPrincipal && !esMenuMundos) return;

        event.setCancelled(true);
        ItemStack clicado = event.getCurrentItem();
        if (clicado == null || clicado.getType() == Material.AIR || !clicado.hasItemMeta()) return;

        String nombreItem = LegacyComponentSerializer.legacySection().serialize(clicado.getItemMeta().displayName());

        if (esMenuPrincipal) {
            String id = nombreItem.replace("§e§lAnuncio: §f", "").trim();
            FileConfiguration cfg = anunciosCargados.get(id);
            if (cfg == null) return;

            if (event.isShiftClick()) {
                boolean actual = cfg.getBoolean("activado", true);
                cfg.set("activado", !actual);
                guardarAnuncio(id);
                jugador.playSound(jugador.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
                abrirMenuPrincipal(jugador);
            } else if (event.isRightClick()) {
                String tipoActual = cfg.getString("tipo", "CHAT").toUpperCase();
                String nuevoTipo = tipoActual.equals("BOSSBAR") ? "CHAT" : "BOSSBAR";
                cfg.set("tipo", nuevoTipo);
                guardarAnuncio(id);
                jugador.playSound(jugador.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.5f);
                abrirMenuPrincipal(jugador);
            } else {
                jugador.playSound(jugador.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
                abrirMenuMundos(jugador, id);
            }
            return;
        }

        if (esMenuMundos) {
            if (clicado.getType() == Material.ARROW) {
                jugador.playSound(jugador.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
                abrirMenuPrincipal(jugador);
                return;
            }

            String idAnuncio = editandoAnuncio.get(jugador.getUniqueId());
            FileConfiguration cfg = anunciosCargados.get(idAnuncio);
            if (idAnuncio == null || cfg == null) return;

            String nombreMundo = nombreItem.replace("§a§l", "").replace("§c§l", "").trim();
            List<String> mundos = new ArrayList<>(cfg.getStringList("mundos"));

            boolean existia = mundos.removeIf(m -> m.equalsIgnoreCase(nombreMundo));
            if (!existia) {
                mundos.add(nombreMundo);
            }

            cfg.set("mundos", mundos);
            guardarAnuncio(idAnuncio);

            jugador.playSound(jugador.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
            abrirMenuMundos(jugador, idAnuncio);
        }
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("facuanuncios.admin")) {
            sender.sendMessage(Component.text("No tienes permiso para usar este comando.", NamedTextColor.RED));
            return true;
        }

        String cmd = command.getName().toLowerCase();

        if (cmd.equals("anuncios")) {
            if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
                reloadConfig();
                cargarCarpetaAnuncios();
                indiceActual = 0;
                iniciarAnunciosAutomaticos();
                sender.sendMessage(Component.text("config.yml y carpeta anuncios/ recargados (" + anunciosCargados.size() + " anuncios)!", NamedTextColor.GREEN));
                return true;
            }

            if (!(sender instanceof Player jugador)) {
                sender.sendMessage(Component.text("Usa /anuncios reload desde consola o abre el menu dentro del juego.", NamedTextColor.RED));
                return true;
            }

            abrirMenuPrincipal(jugador);
            return true;
        }

        if (cmd.equals("anuncio")) {
            if (args.length == 0) {
                sender.sendMessage(Component.text("Uso: /anuncio <mensaje rapido>", NamedTextColor.RED));
                return true;
            }
            String prefijo = getConfig().getString("formato.prefijo", "&8[&6&lFACUMC&8] &r");
            Component msg = color(prefijo + String.join(" ", args));
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.sendMessage(msg);
            }
            return true;
        }

        return false;
    }
}
