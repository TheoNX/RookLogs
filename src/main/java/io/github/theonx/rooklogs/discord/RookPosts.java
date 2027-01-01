package io.github.theonx.rooklogs.discord;

import io.github.theonx.rooklogs.config.PostKind;
import java.util.Set;

/** What Rook posts itself. {@code deletesRecordings}: a recording is gone from its storage after that. */
public record RookPosts(Set<PostKind> kinds, boolean deletesRecordings) {

    public static final RookPosts NONE = new RookPosts(Set.of(), false);
}
