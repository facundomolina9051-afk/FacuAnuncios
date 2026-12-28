package com.facumc.anuncios;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

public class FacuAnuncios extends JavaPlugin implements CommandExecutor {

    private GestorAnuncios gestor;
    private MenuAnuncios menu;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.gestor = new GestorAnuncios(this);
        this.menu = new MenuAnuncios(this, gestor);

        getServer().getPluginManager().registerEvents(menu, this);

        registrarComando("anuncios");
        registrarComando("anuncio");

        gestor.iniciarTarea();
        getLogger().info("FacuAnuncios activado! Anuncios cargados: " + gestor.getCantidad());
    }

    @Override
    public void onDisable() {
        if (gestor != null) {
            gestor.detenerTarea();
        }
    }

    private void registrarComando(String nombre) {
        PluginCommand cmd = getCommand(nombre);
        if (cmd != null) {
            cmd.setExecutor(this);
        }
    }

    public Component color(String texto) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(texto);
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
                gestor.recargar();
                sender.sendMessage(Component.text("Recargado! Anuncios activos: " + gestor.getCantidad(), NamedTextColor.GREEN));
                return true;
            }

            if (!(sender instanceof Player jugador)) {
                sender.sendMessage(Component.text("Usa /anuncios reload en consola o abre el menu en el juego.", NamedTextColor.RED));
                return true;
            }

            menu.abrirMenuPrincipal(jugador);
            return true;
        }

        if (cmd.equals("anuncio")) {
            if (args.length == 0) {
                sender.sendMessage(Component.text("Uso: /anuncio <mensaje>", NamedTextColor.RED));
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
