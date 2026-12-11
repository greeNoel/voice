package de.example.voicechallenge.game;

import de.example.voicechallenge.ChallengeLink;
import de.example.voicechallenge.Messages;
import de.example.voicechallenge.Settings;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Prueft ein erkanntes Wort (Timer, Welt, Spielmodus, Abklingzeit), meldet
 * es im Chat und fuehrt die Wirkung aus. Laeuft immer auf dem Main-Thread.
 */
public final class WordTrigger {

    private final ChallengeLink link;
    private final WordRegistry words;
    private final Messages messages;
    private final Settings settings;
    private final Logger log;
    /** "uuid|wort" -> Zeitpunkt (ms) des letzten Ausloesens */
    private final Map<String, Long> lastTrigger = new HashMap<>();

    public WordTrigger(ChallengeLink link, WordRegistry words, Messages messages, Settings settings, Logger log) {
        this.link = link;
        this.words = words;
        this.messages = messages;
        this.settings = settings;
        this.log = log;
    }

    /** Darf dieser Spieler gerade ausloesen bzw. getroffen werden? */
    public boolean inChallenge(Player p) {
        GameMode m = p.getGameMode();
        return p.isOnline() && !p.isDead() && link.isPlayWorld(p.getWorld())
                && (m == GameMode.SURVIVAL || m == GameMode.ADVENTURE);
    }

    public List<Player> challengePlayers() {
        List<Player> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (inChallenge(p)) {
                out.add(p);
            }
        }
        return out;
    }

    /** Ein Wort wurde gesagt (Spracherkennung oder Chat-Test). */
    public void heard(UUID speakerId, String key) {
        Player speaker = Bukkit.getPlayer(speakerId);
        Word word = words.get(key);
        if (speaker == null || word == null || !words.isActive(word)) {
            return;
        }
        if (!link.isRunning() || !inChallenge(speaker)) {
            return;
        }
        List<Player> players = challengePlayers();
        List<Player> targets = switch (settings.target) {
            case SELF -> List.of(speaker);
            case OTHER -> players.stream().filter(p -> !p.equals(speaker)).toList();
            case BOTH -> players;
        };
        if (!word.global() && targets.isEmpty()) {
            return; // z.B. OTHER, aber niemand sonst in der Challenge
        }

        long now = System.currentTimeMillis();
        String cooldownKey = speakerId + "|" + key;
        Long last = lastTrigger.get(cooldownKey);
        if (last != null && now - last < settings.cooldownMillis) {
            return;
        }
        lastTrigger.put(cooldownKey, now);

        Bukkit.broadcast(messages.text("word", "player", speaker.getName(), "word", word.name()));
        try {
            word.effect().accept(new Ctx(speaker, targets, players, settings.target, log));
        } catch (RuntimeException e) {
            log.log(Level.WARNING, "Fehler bei Wort \"" + word.name() + "\"", e);
        }
    }

    /** Abklingzeiten vergessen (z.B. beim Verlassen). */
    public void forget(UUID player) {
        lastTrigger.keySet().removeIf(k -> k.startsWith(player + "|"));
    }
}
