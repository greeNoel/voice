package de.example.voicechallenge.game;

import de.example.voicechallenge.ChallengeLink;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.ServerTickManager;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Alles, was laenger anhaelt und wieder zurueckgesetzt werden muss:
 * Spieltempo, Spielergroesse, Einfrieren, kurzzeitiger Abenteuermodus.
 * Groesse und Einfrieren sind "transiente" Attribut-Modifier - sie werden
 * nie gespeichert und sind nach Neustart/Relog automatisch weg.
 */
public final class LastingEffects {

    public static final float TPS_SLOW = 5f;
    public static final float TPS_NORMAL = 20f;
    public static final float TPS_FAST = 60f;
    /** Scale-Attribut erlaubt 0.0625 bis 16 = 2^-4 bis 2^4 */
    private static final int MAX_SCALE_STEPS = 4;

    private final Plugin plugin;
    private final ChallengeLink link;
    private final NamespacedKey scaleKey;
    private final NamespacedKey freezeKey;

    private final Map<UUID, Integer> scaleSteps = new HashMap<>();
    private final Map<UUID, BukkitTask> freezeTasks = new HashMap<>();
    private final Map<UUID, BukkitTask> chillTasks = new HashMap<>();
    private final Map<UUID, BukkitTask> modeTasks = new HashMap<>();
    private final Map<UUID, GameMode> previousMode = new HashMap<>();

    public LastingEffects(Plugin plugin, ChallengeLink link) {
        this.plugin = plugin;
        this.link = link;
        this.scaleKey = new NamespacedKey(plugin, "scale");
        this.freezeKey = new NamespacedKey(plugin, "freeze");
    }

    // ---------------------------------------------------------------- Spieltempo

    /** "langsam": direkt auf sehr langsam. */
    public void slow() {
        Bukkit.getServerTickManager().setTickRate(TPS_SLOW);
    }

    /** "schnell": eine Stufe hoch (langsam -> normal -> sehr schnell). */
    public void faster() {
        ServerTickManager tm = Bukkit.getServerTickManager();
        float rate = tm.getTickRate();
        if (rate < (TPS_SLOW + TPS_NORMAL) / 2) {
            tm.setTickRate(TPS_NORMAL);
        } else if (rate < (TPS_NORMAL + TPS_FAST) / 2) {
            tm.setTickRate(TPS_FAST);
        }
    }

    // ---------------------------------------------------------------- Groesse

    /** +1 = doppelt so gross, -1 = halb so gross (begrenzt auf 0.0625 bis 16). */
    public void scale(Player p, int step) {
        int steps = Math.max(-MAX_SCALE_STEPS, Math.min(MAX_SCALE_STEPS, scaleSteps.getOrDefault(p.getUniqueId(), 0) + step));
        AttributeInstance attr = p.getAttribute(Attribute.SCALE);
        if (attr == null) {
            return;
        }
        attr.removeModifier(scaleKey);
        if (steps == 0) {
            scaleSteps.remove(p.getUniqueId());
            return;
        }
        scaleSteps.put(p.getUniqueId(), steps);
        double factor = Math.pow(2, steps);
        attr.addTransientModifier(new AttributeModifier(scaleKey, factor - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    // ---------------------------------------------------------------- Einfrieren

    /** Komplett eingefroren (keine Bewegung, kein Springen). */
    public void freeze(Player p, int seconds) {
        for (Attribute a : new Attribute[]{Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH}) {
            AttributeInstance attr = p.getAttribute(a);
            if (attr != null) {
                attr.removeModifier(freezeKey);
                attr.addTransientModifier(new AttributeModifier(freezeKey, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            }
        }
        p.setVelocity(new Vector(0, Math.min(0, p.getVelocity().getY()), 0));
        UUID id = p.getUniqueId();
        cancel(freezeTasks.remove(id));
        freezeTasks.put(id, Bukkit.getScheduler().runTaskLater(plugin, () -> {
            freezeTasks.remove(id);
            Player online = Bukkit.getPlayer(id);
            if (online != null) {
                unfreeze(online);
            }
        }, seconds * 20L));
    }

    private void unfreeze(Player p) {
        for (Attribute a : new Attribute[]{Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH}) {
            AttributeInstance attr = p.getAttribute(a);
            if (attr != null) {
                attr.removeModifier(freezeKey);
            }
        }
    }

    /**
     * Eingefroren wie im Pulverschnee (Frost-Rand, langsamer).
     * hurt = voll eingefroren (macht Frostschaden), sonst knapp darunter.
     */
    public void chill(Player p, int seconds, boolean hurt) {
        p.setFreezeTicks(hurt ? p.getMaxFreezeTicks() : p.getMaxFreezeTicks() - 1);
        p.lockFreezeTicks(true);
        UUID id = p.getUniqueId();
        cancel(chillTasks.remove(id));
        chillTasks.put(id, Bukkit.getScheduler().runTaskLater(plugin, () -> {
            chillTasks.remove(id);
            Player online = Bukkit.getPlayer(id);
            if (online != null) {
                unchill(online);
            }
        }, seconds * 20L));
    }

    private void unchill(Player p) {
        p.lockFreezeTicks(false);
        p.setFreezeTicks(0);
    }

    // ---------------------------------------------------------------- Abenteuermodus

    /** "Spiel": kurz Abenteuermodus (kein Abbauen), danach wieder Survival. */
    public void adventure(Player p, int seconds) {
        UUID id = p.getUniqueId();
        if (p.getGameMode() == GameMode.SURVIVAL) {
            previousMode.put(id, GameMode.SURVIVAL);
            link.silenceGameModeChange(p);
            p.setGameMode(GameMode.ADVENTURE);
        } else if (!previousMode.containsKey(id)) {
            return; // war schon von sich aus im Abenteuermodus
        }
        cancel(modeTasks.remove(id));
        modeTasks.put(id, Bukkit.getScheduler().runTaskLater(plugin, () -> {
            modeTasks.remove(id);
            Player online = Bukkit.getPlayer(id);
            if (online != null) {
                restoreMode(online);
            }
        }, seconds * 20L));
    }

    private void restoreMode(Player p) {
        GameMode before = previousMode.remove(p.getUniqueId());
        // nur zuruecksetzen, wenn niemand anderes inzwischen den Modus geaendert hat (z.B. Spectator nach Tod)
        if (before != null && p.getGameMode() == GameMode.ADVENTURE) {
            link.silenceGameModeChange(p);
            p.setGameMode(before);
        }
    }

    // ---------------------------------------------------------------- Aufraeumen

    /** Pause, Reset, Tod, Plugin-Stopp: alles zuruecksetzen. */
    public void resetAll() {
        ServerTickManager tm = Bukkit.getServerTickManager();
        if (tm.getTickRate() != TPS_NORMAL) {
            tm.setTickRate(TPS_NORMAL);
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            reset(p);
        }
        scaleSteps.clear();
        previousMode.clear();
        freezeTasks.values().forEach(LastingEffects::cancel);
        chillTasks.values().forEach(LastingEffects::cancel);
        modeTasks.values().forEach(LastingEffects::cancel);
        freezeTasks.clear();
        chillTasks.clear();
        modeTasks.clear();
    }

    /** Ein Spieler: Groesse 1, aufgetaut, Spielmodus zurueck. */
    public void reset(Player p) {
        UUID id = p.getUniqueId();
        AttributeInstance scale = p.getAttribute(Attribute.SCALE);
        if (scale != null) {
            scale.removeModifier(scaleKey);
        }
        scaleSteps.remove(id);
        unfreeze(p);
        cancel(freezeTasks.remove(id));
        if (chillTasks.containsKey(id) || p.isFreezeTickingLocked()) {
            unchill(p);
        }
        cancel(chillTasks.remove(id));
        cancel(modeTasks.remove(id));
        restoreMode(p);
    }

    private static void cancel(BukkitTask task) {
        if (task != null) {
            task.cancel();
        }
    }
}
