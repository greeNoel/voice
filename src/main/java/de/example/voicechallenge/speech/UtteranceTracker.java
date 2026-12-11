package de.example.voicechallenge.speech;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Doppel-Schutz fuer eine Aeusserung: Vosk liefert waehrend des Sprechens
 * Teilergebnisse ("hoch", "hoch runter", ...) und am Ende ein Endergebnis.
 * Ein Wort loest erst aus, wenn es oefter vorkommt als bisher ausgeloest -
 * so loest "hoch" aus Teil- und Endergebnis genau einmal aus.
 */
final class UtteranceTracker {

    private final Map<String, Integer> fired = new HashMap<>();

    /**
     * @param text   erkannter Text (Woerter durch Leerzeichen getrennt, z.B. "[unk] hoch")
     * @param tokens Vokabular-Schreibweise -> Wort-Schluessel
     * @return neu auszuloesende Wort-Schluessel in der gesagten Reihenfolge
     */
    List<String> update(String text, Map<String, String> tokens) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return out;
        }
        Map<String, Integer> seen = new HashMap<>();
        for (String token : text.trim().split("\\s+")) {
            String key = tokens.get(token);
            if (key == null) {
                continue; // [unk] oder nicht in der Liste
            }
            int count = seen.merge(key, 1, Integer::sum);
            if (count > fired.getOrDefault(key, 0)) {
                fired.put(key, count);
                out.add(key);
            }
        }
        return out;
    }

    /** Neue Aeusserung beginnt. */
    void reset() {
        fired.clear();
    }
}
