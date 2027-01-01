package io.github.theonx.rooklogs.discord.send;

import org.jspecify.annotations.Nullable;

/** A post on Discord that can be edited, once it was sent. */
public final class Message {

    private volatile @Nullable String id;
    private volatile boolean startedOver;

    @Nullable String id() {
        return id;
    }

    void sent(String messageId, boolean isAnother) {
        id = messageId;
        startedOver |= isAnother;
    }

    void deleted() {
        id = null;
    }

    boolean isGone(Content content) {
        return content.alone() != null && (id == null || startedOver);
    }
}
