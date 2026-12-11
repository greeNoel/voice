package de.example.voicechallenge;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Alle Texte aus messages.yml. Farbcodes mit &amp; und &amp;#RRGGBB,
 * {badge} wird durch das Server-Badge ersetzt (wie im Challenge-System).
 */
public final class Messages {

    private static final LegacyComponentSerializer SERIALIZER =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    private YamlConfiguration config = new YamlConfiguration();
    private String badge = "";

    public void load(JavaPlugin plugin) {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        config = YamlConfiguration.loadConfiguration(file);
        try (InputStream in = plugin.getResource("messages.yml")) {
            if (in != null) {
                config.setDefaults(YamlConfiguration.loadConfiguration(
                        new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (Exception ignored) {
            // Standardwerte sind nur ein Fallback
        }
        badge = config.getString("badge", "");
    }

    /** Text mit ersetzten Platzhaltern ({badge} + Paare aus Name/Wert). */
    public Component text(String key, String... placeholders) {
        String raw = config.getString(key, "&cFehlender Text: " + key);
        raw = raw.replace("{badge}", badge);
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            raw = raw.replace("{" + placeholders[i] + "}", placeholders[i + 1]);
        }
        return SERIALIZER.deserialize(raw);
    }

    /** "A", "A und B", "A, B und C" - jedes Element gruen, Trenner grau. */
    public static String joinGreen(List<String> parts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                sb.append(i == parts.size() - 1 ? " &7und " : "&7, ");
            }
            sb.append("&a").append(parts.get(i));
        }
        return sb.toString();
    }
}
