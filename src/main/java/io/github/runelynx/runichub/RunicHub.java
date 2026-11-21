package io.github.runelynx.runichub;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.logging.Level;

import net.milkbowl.vault.permission.Permission;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

import com.google.common.io.ByteArrayDataInput;
import com.google.common.io.ByteStreams;

/**
 * Runic Hub server plugin: Hub chat formatting.
 *
 * The Hub portals and the "Astrid" travel menu are handled by RunicUniverse
 * (which also sends players between servers through Bungee), so this plugin no
 * longer duplicates them.
 */
public class RunicHub extends JavaPlugin implements PluginMessageListener, Listener {

	private static Plugin instance;
	public String SERVER_NAME = "Unknown";
	public static Permission perms = null;

	/** Rank colors by lower-cased LuckPerms primary group (same ranks as Creative). */
	public static HashMap<String, ChatColor> rankColors = new HashMap<String, ChatColor>();
	private static final ChatColor DEFAULT_RANK_COLOR = ChatColor.BLUE;

	@Override
	public void onEnable() {

		instance = this;

		getServer().getPluginManager().registerEvents(this, this);

		getLogger().info("RunicHub plugin is loading..");

		getConfig().options().copyDefaults(true);
		saveConfig();

		SERVER_NAME = getConfig().getString("ServerName");

		if (!setupPermissions()) {
			getLogger().severe("Vault permission provider not found - chat ranks will show as default.");
		}

		getServer().getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");
		getServer().getMessenger().registerIncomingPluginChannel(this, "BungeeCord", this);

		for (Player p : Bukkit.getOnlinePlayers()) {
			p.sendMessage(ChatColor.LIGHT_PURPLE + "" + ChatColor.ITALIC + "...starting up RunicHub plugin...");
		}

		rankColors.put("default", ChatColor.BLUE);
		rankColors.put("builder", ChatColor.BLUE);
		rankColors.put("wanderer", ChatColor.DARK_GRAY);
		rankColors.put("staff", ChatColor.DARK_RED);
		rankColors.put("staff+", ChatColor.DARK_RED);

		getLogger().info("RunicHub plugin is loaded!");

		final MySQL MySQL = new MySQL(instance, getConfig().getString("dbHost"), "3306", "rpgame",
				getConfig().getString("dbUser"), getConfig().getString("dbPassword"));
		Connection z = MySQL.openConnection();
		try {
			if (z == null) {
				throw new SQLException("no connection");
			}
			z.createStatement();
			getLogger().info("Connected to MySQL successfully.");
			z.close();
		} catch (SQLException e) {
			getLogger().log(Level.SEVERE, "Failed MySQL connection test in onEnable: " + e.getMessage());
		}
		getLogger().log(Level.INFO, "Debug: " + getConfig().getString("debug"));
	}

	@Override
	public void onDisable() {
		for (Player p : Bukkit.getOnlinePlayers()) {
			p.sendMessage(ChatColor.DARK_RED + "" + ChatColor.ITALIC + "...shutting down RunicHub plugin...");
		}
	}

	public static Plugin getInstance() {
		return instance;
	}

	public void onPluginMessageReceived(String channel, Player player, byte[] message) {

		if (!channel.equals("BungeeCord")) {
			return;
		}

		ByteArrayDataInput in = ByteStreams.newDataInput(message);
		String subChannel = in.readUTF();
		if (!"ONLINE".equals(subChannel) && !"Chat".equals(subChannel)) {
			return; // e.g. replies to RunicUniverse's own Bungee requests
		}
		short len = in.readShort();
		byte[] msgbytes = new byte[len];
		in.readFully(msgbytes);

		DataInputStream msgin = new DataInputStream(new ByteArrayInputStream(msgbytes));
		try {
			msgin.readUTF();
			msgin.readShort();
		} catch (IOException e) {
			// payload from another plugin in a different format - ignore
		}
	}

	@EventHandler
	public void onPlayerChat(AsyncPlayerChatEvent event) {

		Player player = event.getPlayer();
		String group = (perms != null) ? perms.getPrimaryGroup(player) : null;
		if (group == null || group.isEmpty()) {
			group = "default";
		}
		ChatColor color = rankColors.getOrDefault(group.toLowerCase(), DEFAULT_RANK_COLOR);

		// Capitalize
		String groupName = group.substring(0, 1).toUpperCase() + group.substring(1);

		String staffPrefix = ChatColor.DARK_GRAY + "" + ChatColor.ITALIC + "HB ";
		if (player.hasPermission("rp.staff")) {
			if (player.hasPermission("rp.staffplus")) {
				staffPrefix += ChatColor.DARK_RED + "<Staff+> ";
			} else {
				staffPrefix += ChatColor.DARK_RED + "<Staff> ";
			}
		} else if (player.hasPermission("rp.guide")) {
			staffPrefix += ChatColor.DARK_GREEN + "<Guide> ";
		} else {
			groupName = "Wanderer";
		}

		event.setFormat(staffPrefix + color + groupName + ChatColor.GRAY + " " + color
				+ player.getDisplayName() + ChatColor.WHITE + ": %2$s");
	}

	private boolean setupPermissions() {
		if (getServer().getPluginManager().getPlugin("Vault") == null) {
			return false;
		}
		RegisteredServiceProvider<Permission> rsp = getServer().getServicesManager()
				.getRegistration(net.milkbowl.vault.permission.Permission.class);
		if (rsp == null) {
			return false;
		}
		perms = rsp.getProvider();
		return perms != null;
	}

}
