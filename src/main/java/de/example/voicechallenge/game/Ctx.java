package de.example.voicechallenge.game;

import de.example.voicechallenge.Settings;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Ein ausgeloestes Wort.
 *
 * @param speaker wer es gesagt hat
 * @param targets wen es trifft (laut config "target")
 * @param players alle Spieler in der Challenge
 * @param mode    BOTH / SELF / OTHER
 */
public record Ctx(Player speaker, List<Player> targets, List<Player> players, Settings.Target mode, Logger log) {

    /** Wirkung fuer jeden getroffenen Spieler - ein Fehler bei einem stoppt die anderen nicht. */
    public void each(Consumer<Player> action) {
        for (Player p : targets) {
            if (!p.isOnline() || p.isDead()) {
                continue;
            }
            try {
                action.accept(p);
            } catch (RuntimeException e) {
                log.log(Level.WARNING, "Fehler bei Wort-Effekt fuer " + p.getName(), e);
            }
        }
    }
}
