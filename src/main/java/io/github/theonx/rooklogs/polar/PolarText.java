package io.github.theonx.rooklogs.polar;

import java.util.regex.Pattern;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.jspecify.annotations.Nullable;

/** Removes the formatting that Polar has in its texts. */
final class PolarText {

    private static final Pattern NEW_LINE = Pattern.compile("(?i)<(?:newline|br)>|\\\\n");
    private static final Pattern LEGACY = Pattern.compile("(?i)[§&][0-9a-fk-orx]");

    // the hover of Polar's alert, which has the player and the client before what the check says
    private static final String DEBUG = "Debug info:";
    private static final String BUTTON = "Click to teleport";

    private PolarText() {}

    static String details(@Nullable String hover) {
        String text = plain(hover);
        String own = text.substring(text.contains(DEBUG) ? text.indexOf(DEBUG) + DEBUG.length() : 0);
        return own.replace(BUTTON, "").strip();
    }

    static String plain(@Nullable String text) {
        if (text == null) {
            return "";
        }
        String lines = LEGACY.matcher(NEW_LINE.matcher(text).replaceAll("\n")).replaceAll("");
        return MiniMessage.miniMessage().stripTags(lines).strip();
    }
}
