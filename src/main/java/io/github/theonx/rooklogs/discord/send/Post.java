package io.github.theonx.rooklogs.discord.send;

import java.util.List;
import org.jspecify.annotations.Nullable;

public record Post(Importance importance, Message message, Content content, List<String> roles, @Nullable Upload upload) {

    /** A full queue drops the least important one. */
    public enum Importance {
        ALERT,
        RECORDING,
        BAN
    }

    public void dropped() {
        if (upload != null) {
            upload.delete();
        }
    }
}
