package de.example.voicechallenge;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Schreibweisen der Woerter: Schluessel, Vergleichsform und Varianten fuer das Sprachmodell. */
public final class WordKeys {

    /** Uebliche andere Schreibweisen, falls das Modell die Listen-Schreibweise nicht kennt. */
    private static final Map<String, List<String>> ALIASES = Map.of(
            "okay", List.of("ok", "okey"),
            "boom", List.of("bumm", "bum"));

    private WordKeys() {
    }

    /** Schluessel eines Wortes: klein geschrieben, Umlaute bleiben ("Hölle" -> "hölle"). */
    public static String key(String word) {
        return word.trim().toLowerCase(Locale.ROOT);
    }

    /** Vergleichsform fuer Chat und Config: ae/oe/ue/ss statt Umlaut/ß ("Hölle" -> "hoelle"). */
    public static String normalize(String word) {
        return key(word).replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss");
    }

    /**
     * Moegliche Schreibweisen im Vokabular des Sprachmodells, beste zuerst:
     * "groß" -> [groß, gross], "Hölle" -> [hölle, hoelle].
     */
    public static List<String> modelSpellings(String key) {
        Set<String> out = new LinkedHashSet<>();
        out.add(key);
        out.add(key.replace("ß", "ss"));
        out.add(normalize(key));
        out.addAll(ALIASES.getOrDefault(key, List.of()));
        return new ArrayList<>(out);
    }

    /** Zerlegt Chat-Text in Woerter (Buchstaben inkl. Umlaute). */
    public static List<String> tokens(String text) {
        List<String> out = new ArrayList<>();
        for (String t : text.split("[^\\p{L}]+")) {
            if (!t.isEmpty()) {
                out.add(normalize(t));
            }
        }
        return out;
    }
}
