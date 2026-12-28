package com.facumc.anuncios;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class GestorAnuncios {

    private final FacuAnuncios plugin;
    private File carpeta;
    private final Map<String, FileConfiguration> configs = new LinkedHashMap<>();
    private final Map<String, File> archivos = new HashMap<>();
    private BukkitTask tarea;
    private int indice = 0;

    public GestorAnuncios(FacuAnuncios plugin) {
        this.plugin = plugin;
        cargarCarpeta();
    }

    public void recargar() {
        indice = 0;
        cargarCarpeta();
        iniciarTarea();
    }

    public int getCantidad() {
        return configs.size();
    }

    public Map<String, FileConfiguration> getConfigs() {
        return configs;
    }

    public FileConfiguration getConfigAnuncio(String id) {
        return configs.get(id);
    }

    public void cargarCarpeta() {
        configs.clear();
        archivos.clear();

        carpeta = new File(plugin.getDataFolder(), "anuncios");
        if (!carpeta.exists()) {
            carpeta.mkdirs();
            crearEjemplos();
        }

        File[] lista = carpeta.listFiles((dir, name) -> name.toLowerCase().endsWith(".yml"));
        if (lista != null) {
            Arrays.sort(lista);
            for (File f : lista) {
                String id = f.getName().substring(0, f.getName().length() - 4);
                configs.put(id, YamlConfiguration.loadConfiguration(f));
                archivos.put(id, f);
            }
        }
    }

    private void crearEjemplos() {
        File f1 = new File(carpeta, "kits.yml");
        FileConfiguration c1 = YamlConfiguration.loadConfiguration(f1);
        c1.set("activado", true);
        c1.set("tipo", "CHAT");
        c1.set("mundos", Arrays.asList("survival", "world"));
        c1.set("mensajes", List.of("&e¡Recuerda reclamar tus kits diarios usando &a/kits&e!"));

        File f2 = new File(carpeta, "tienda.yml");
        FileConfiguration c2 = YamlConfiguration.loadConfiguration(f2);
        c2.set("activado", true);
        c2.set("tipo", "BOSSBAR");
        c2.set("bossbar-color", "PURPLE");
        c2.set("bossbar-duracion", 10);
        c2.set("mundos", Arrays.asList("survival", "world"));
        c2.set("mensajes", List.of("&d&lTIENDA FACUMC &8» &fConsigue rangos como &dFACUMC+ &fen &e/tienda"));

        try {
            c1.save(f1);
            c2.save(f2);
        } catch (IOException e) {
            plugin.getLogger().severe("Error creando ejemplos: " + e.getMessage());
        }
    }

    public void guardar(String id) {
        File f = archivos.get(id);
        FileConfiguration c = configs.get(id);
        if (f == null || c == null) return;
        try {
            c.save(f);
        } catch (IOException e) {
            plugin.getLogger().severe("Error guardando " + id + ".yml: " + e.getMessage());
        }
    }

    public void detenerTarea() {
        if (tarea != null) {
            tarea.cancel();
        }
    }

    public void iniciarTarea() {
        detenerTarea();
        if (!plugin.getConfig().getBoolean("automaticos.activado", true)) return;

        long seg = plugin.getConfig().getLong("automaticos.intervalo-segundos", 300L);
        long ticks = Math.max(20L, seg * 20L);

        tarea = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (configs.isEmpty() || Bukkit.getOnlinePlayers().isEmpty()) return;

            List<String> ids = new ArrayList<>(configs.keySet());
            if (indice >= ids.size()) indice = 0;

            enviar(ids.get(indice++));
        }, ticks, ticks);
    }

    public void enviar(String id) {
        FileConfiguration cfg = configs.get(id);
        if (cfg == null || !cfg.getBoolean("activado", true)) return;

        List<String> lineas = cfg.getStringList("mensajes");
        List<String> mundos = cfg.getStringList("mundos");
        if (lineas.isEmpty() || mundos.isEmpty()) return;

        List<Player> jugadores = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            String w = p.getWorld().getName();
            if (mundos.stream().anyMatch(m -> m.equalsIgnoreCase(w))) {
                jugadores.add(p);
            }
        }
        if (jugadores.isEmpty()) return;

        String tipo = cfg.getString("tipo", "CHAT").toUpperCase();
        Sound sonido = obtenerSonido();

        if (tipo.equals("BOSSBAR")) {
            mostrarBossBar(cfg, lineas.get(0), jugadores, sonido);
        } else {
            mostrarChat(lineas, jugadores, sonido);
        }
    }

    private void mostrarChat(List<String> lineas, List<Player> jugadores, Sound sonido) {
        String prefijo = plugin.getConfig().getString("formato.prefijo", "&8[&6&lFACUMC&8] &r");
        boolean dec = plugin.getConfig().getBoolean("formato.lineas-decorativas", true);
        String lineaDec = plugin.getConfig().getString("formato.linea", "&8&m----------------------------------------");

        for (Player p : jugadores) {
            if (dec) {
                p.sendMessage(Component.empty());
                p.sendMessage(plugin.color(lineaDec));
            }
            for (int i = 0; i < lineas.size(); i++) {
                p.sendMessage(plugin.color((i == 0 ? prefijo : "") + lineas.get(i)));
            }
            if (dec) {
                p.sendMessage(plugin.color(lineaDec));
                p.sendMessage(Component.empty());
            }
            if (sonido != null) p.playSound(p.getLocation(), sonido, 1f, 1f);
        }
    }

    private void mostrarBossBar(FileConfiguration cfg, String texto, List<Player> jugadores, Sound sonido) {
        String colorStr = cfg.getString("bossbar-color", "PURPLE").toUpperCase();
        int duracion = Math.max(1, cfg.getInt("bossbar-duracion", 10));

        BossBar.Color barColor;
        try {
            barColor = BossBar.Color.valueOf(colorStr);
        } catch (IllegalArgumentException e) {
            barColor = BossBar.Color.PURPLE;
        }

        BossBar barra = BossBar.bossBar(plugin.color(texto), 1.0f, barColor, BossBar.Overlay.PROGRESS);
        for (Player p : jugadores) {
            p.showBossBar(barra);
            if (sonido != null) p.playSound(p.getLocation(), sonido, 1f, 1f);
        }

        long totalTicks = duracion * 20L;
        final long[] paso = {0};

        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            paso[0] += 2L;
            float prog = 1.0f - ((float) paso[0] / (float) totalTicks);
            if (prog <= 0f) {
                for (Player p : jugadores) {
                    if (p.isOnline()) p.hideBossBar(barra);
                }
                task.cancel();
            } else {
                barra.progress(Math.max(0f, Math.min(1f, prog)));
            }
        }, 2L, 2L);
    }

    private Sound obtenerSonido() {
        String s = plugin.getConfig().getString("formato.sonido", "ENTITY_EXPERIENCE_ORB_PICKUP");
        if (s == null || s.equalsIgnoreCase("NONE") || s.isEmpty()) return null;
        try {
            return Sound.valueOf(s.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
