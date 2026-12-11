package de.example.voicechallenge.speech;

/** Liest ein Text-Feld aus den kleinen JSON-Antworten von Vosk ({"partial" : "..."} / {"text" : "..."}). */
final class VoskJson {

    private VoskJson() {
    }

    static String field(String json, String name) {
        if (json == null) {
            return "";
        }
        int k = json.indexOf("\"" + name + "\"");
        if (k < 0) {
            return "";
        }
        int i = json.indexOf(':', k + name.length() + 2);
        if (i < 0) {
            return "";
        }
        i = json.indexOf('"', i + 1);
        if (i < 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (i = i + 1; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '"') {
                break;
            }
            if (c == '\\' && i + 1 < json.length()) {
                char e = json.charAt(++i);
                switch (e) {
                    case 'n', 'r', 't', 'b', 'f' -> sb.append(' ');
                    case 'u' -> {
                        if (i + 4 < json.length()) {
                            try {
                                sb.append((char) Integer.parseInt(json.substring(i + 1, i + 5), 16));
                            } catch (NumberFormatException ignored) {
                                // kaputte Escape-Sequenz ueberspringen
                            }
                            i += 4;
                        }
                    }
                    default -> sb.append(e);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString().trim();
    }
}
