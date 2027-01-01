package io.github.theonx.rooklogs.entry;

/**
 * Makes one line, without what databases refuse: NUL in PostgreSQL, half a surrogate pair in all of them.
 * Old colour codes go as well, since the game still follows them in any text.
 */
public final class Text {

    private static final char COLOUR_SIGN = '\u00a7';
    private static final String COLOURS = "0123456789abcdefABCDEFklmnorxKLMNORX";

    private Text() {}

    public static String clean(String text, int max) {
        StringBuilder clean = new StringBuilder(Math.min(text.length(), max));
        for (int index = 0; index < text.length(); ) {
            int character = text.codePointAt(index);
            int length = Character.charCount(character);
            if (clean.length() + length > max) {
                break;
            }
            boolean half = length == 1 && Character.isSurrogate((char) character);
            if (COLOURS.indexOf(character) >= 0 && endsWithColourSign(clean)) {
                clean.setLength(clean.length() - 1);
            } else if (character != 0 && Character.isISOControl(character)) {
                addSpace(clean);
            } else if (character != 0 && !half) {
                clean.appendCodePoint(character);
            }
            index += length;
        }
        return clean.toString();
    }

    private static boolean endsWithColourSign(StringBuilder text) {
        return !text.isEmpty() && text.charAt(text.length() - 1) == COLOUR_SIGN;
    }

    private static void addSpace(StringBuilder text) {
        if (!text.isEmpty() && text.charAt(text.length() - 1) != ' ') {
            text.append(' ');
        }
    }
}
