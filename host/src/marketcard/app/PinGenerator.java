package marketcard.app;

import java.security.SecureRandom;

/**
 * Sinh ma PIN ngau nhien khi phat hanh the (thay cho viec nhan vien tu dat PIN).
 * Dung SecureRandom (bo sinh so ngau nhien an toan mat ma) va loai bo cac PIN de doan
 * nhu 000000, 123456, 654321. Chu the co the doi PIN sau o tab "Tai khoan chu the".
 */
public final class PinGenerator {

    /** Do dai PIN sinh ra (applet chap nhan 4-8 chu so). */
    public static final int LENGTH = 6;

    private static final SecureRandom RNG = new SecureRandom();

    private PinGenerator() {
    }

    public static String generate() {
        while (true) {
            char[] d = new char[LENGTH];
            for (int i = 0; i < LENGTH; i++) {
                d[i] = (char) ('0' + RNG.nextInt(10));
            }
            String pin = new String(d);
            if (!isWeak(pin)) {
                return pin;
            }
        }
    }

    /** PIN yeu: tat ca chu so giong nhau, hoac day tang/giam lien tiep (123456, 987654...). */
    static boolean isWeak(String pin) {
        boolean same = true;
        boolean up = true;
        boolean down = true;
        for (int i = 1; i < pin.length(); i++) {
            int diff = pin.charAt(i) - pin.charAt(i - 1);
            same &= diff == 0;
            up &= diff == 1;
            down &= diff == -1;
        }
        return same || up || down;
    }
}
