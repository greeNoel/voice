package de.example.voicechallenge.speech;

/**
 * 48 kHz -> 16 kHz: Mittelwert aus je 3 Samples. Uebrige Samples (falls ein
 * Paket nicht durch 3 teilbar ist) werden ins naechste Paket uebernommen.
 */
final class Downsampler {

    private final short[] carry = new short[2];
    private int carryLen;

    short[] process(short[] in) {
        int total = carryLen + in.length;
        int outLen = total / 3;
        short[] out = new short[outLen];
        for (int i = 0; i < outLen; i++) {
            int b = i * 3;
            out[i] = (short) ((sample(in, b) + sample(in, b + 1) + sample(in, b + 2)) / 3);
        }
        int rest = total - outLen * 3;
        short[] next = new short[rest];
        for (int i = 0; i < rest; i++) {
            next[i] = (short) sample(in, outLen * 3 + i);
        }
        System.arraycopy(next, 0, carry, 0, rest);
        carryLen = rest;
        return out;
    }

    void reset() {
        carryLen = 0;
    }

    private int sample(short[] in, int index) {
        return index < carryLen ? carry[index] : in[index - carryLen];
    }
}
