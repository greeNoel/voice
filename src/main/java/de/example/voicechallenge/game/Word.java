package de.example.voicechallenge.game;

import java.util.function.Consumer;

/**
 * Ein Wort aus der Liste.
 *
 * @param name   wie in der Liste geschrieben (fuer die Chat-Meldung), z.B. "Hölle"
 * @param key    klein geschrieben, z.B. "hölle"
 * @param global true = wirkt einmal fuer alle (Wetter, Zeit, Tempo ...), false = pro getroffenem Spieler
 * @param effect was passiert
 */
public record Word(String name, String key, boolean global, Consumer<Ctx> effect) {
}
