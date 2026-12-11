package de.example.voicechallenge;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.logging.Logger;

/**
 * Verbindung zum Challenge-System: Timer-Zustand und Namen der Spielwelten.
 * <p>
 * Das Challenge-System hat (noch) keinen oeffentlichen Getter fuer den Timer,
 * deshalb wird das private Feld "timer" per Reflection gelesen und darauf
 * {@code TimerManager#isRunning()} aufgerufen.
 */
public final class ChallengeLink {

    private static final String PLUGIN_NAME = "Challenge-System";

    private final Logger log;
    private Object timer;
    private Method isRunning;
    private Method suppressGameModeMessage;
    private String playWorld = "spielwelt";
    private boolean warned;

    public ChallengeLink(Logger log) {
        this.log = log;
    }

    public void connect() {
        Plugin cs = Bukkit.getPluginManager().getPlugin(PLUGIN_NAME);
        if (cs == null) {
            log.warning(PLUGIN_NAME + " nicht gefunden - die Challenge bleibt inaktiv.");
            return;
        }
        playWorld = cs.getConfig().getString("play-world", "spielwelt");
        try {
            Field tf = cs.getClass().getDeclaredField("timer");
            tf.setAccessible(true);
            timer = tf.get(cs);
            isRunning = timer.getClass().getMethod("isRunning");
            log.info("Mit dem Timer vom " + PLUGIN_NAME + " verbunden (Spielwelt: " + playWorld + ").");
        } catch (ReflectiveOperationException | RuntimeException e) {
            timer = null;
            log.warning("Timer vom " + PLUGIN_NAME + " nicht lesbar - die Challenge bleibt inaktiv: " + e);
        }
        try {
            Class<?> gml = Class.forName("de.example.challengesystem.listeners.GameModeListener",
                    true, cs.getClass().getClassLoader());
            suppressGameModeMessage = gml.getMethod("suppressMessage", Player.class);
        } catch (ReflectiveOperationException | RuntimeException e) {
            suppressGameModeMessage = null; // dann kommt eben die normale Meldung
        }
    }

    /** Laeuft der Challenge-Timer? Ohne lesbaren Timer: nie. */
    public boolean isRunning() {
        if (timer == null) {
            return false;
        }
        try {
            return (boolean) isRunning.invoke(timer);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!warned) {
                warned = true;
                log.warning("Timer-Abfrage fehlgeschlagen: " + e);
            }
            return false;
        }
    }

    /** Unterdrueckt die Spielmodus-Meldung des Challenge-Systems (z.B. bei "Spiel"). */
    public void silenceGameModeChange(Player player) {
        if (suppressGameModeMessage == null) {
            return;
        }
        try {
            suppressGameModeMessage.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // nur Kosmetik
        }
    }

    public String overworldName() {
        return playWorld;
    }

    public World overworld() {
        return Bukkit.getWorld(playWorld);
    }

    public World nether() {
        return Bukkit.getWorld(playWorld + "_nether");
    }

    public World end() {
        return Bukkit.getWorld(playWorld + "_the_end");
    }

    /** Spielwelt, deren Nether oder End - nie Wartelobby oder Hauptwelt. */
    public boolean isPlayWorld(World world) {
        if (world == null) {
            return false;
        }
        String n = world.getName();
        return n.equals(playWorld) || n.equals(playWorld + "_nether") || n.equals(playWorld + "_the_end");
    }
}
