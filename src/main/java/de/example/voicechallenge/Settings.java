package de.example.voicechallenge;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;

/** Werte aus der config.yml (werden nur beim Start gelesen). */
public final class Settings {

    /** Wen ein gesagtes Wort trifft. */
    public enum Target { BOTH, SELF, OTHER }

    public final Target target;
    public final long cooldownMillis;
    /** Ausgeschaltete Woerter, normalisiert (siehe {@link WordKeys#normalize}). */
    public final Set<String> disabled;
    public final boolean debugLog;
    public final boolean chatTrigger;

    private Settings(Target target, long cooldownMillis, Set<String> disabled, boolean debugLog, boolean chatTrigger) {
        this.target = target;
        this.cooldownMillis = cooldownMillis;
        this.disabled = disabled;
        this.debugLog = debugLog;
        this.chatTrigger = chatTrigger;
    }

    public static Settings load(FileConfiguration c, Logger log) {
        Target target = Target.BOTH;
        String raw = c.getString("target", "BOTH");
        try {
            target = Target.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            log.warning("target: \"" + raw + "\" ist ungueltig (BOTH, SELF oder OTHER) - nehme BOTH.");
        }
        double seconds = Math.max(0, c.getDouble("cooldown-seconds", 3));
        Set<String> disabled = new HashSet<>();
        for (String w : c.getStringList("disabled-words")) {
            if (w != null && !w.isBlank()) {
                disabled.add(WordKeys.normalize(w));
            }
        }
        return new Settings(target, Math.round(seconds * 1000), disabled,
                c.getBoolean("debug-log", false), c.getBoolean("chat-trigger", false));
    }
}
