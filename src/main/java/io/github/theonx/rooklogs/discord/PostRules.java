package io.github.theonx.rooklogs.discord;

import io.github.theonx.rooklogs.config.DiscordConfig;
import io.github.theonx.rooklogs.config.PostConfig;
import io.github.theonx.rooklogs.config.PostKind;
import io.github.theonx.rooklogs.config.WebhookAddress;
import io.github.theonx.rooklogs.discord.post.Alert;
import io.github.theonx.rooklogs.discord.send.Webhooks;
import io.github.theonx.rooklogs.entry.Punishment;
import io.github.theonx.rooklogs.entry.Side;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Decides what is posted and where, from the config and from what Rook and PolarLogs post themselves. */
final class PostRules {

    private final Webhooks webhooks;
    private volatile DiscordConfig config;
    private volatile RookPosts rookPosts;
    private volatile Set<PostKind> polarLogsPosts = Set.of();

    PostRules(DiscordConfig config, RookPosts rookPosts, Webhooks webhooks) {
        this.config = config;
        this.rookPosts = rookPosts;
        this.webhooks = webhooks;
    }

    void start() {
        webhooks.use(config.webhooks());
    }

    void change(DiscordConfig changed) {
        config = changed;
        webhooks.use(changed.webhooks());
    }

    void change(RookPosts changed) {
        rookPosts = changed;
    }

    void changePolarLogs(Set<PostKind> changed) {
        polarLogsPosts = changed;
    }

    Discord.State state(PostKind kind, Side side) {
        if (config.post(kind).mode() == PostConfig.Mode.OFF) {
            return Discord.State.OFF;
        }
        if (isLeftToOthers(kind, side)) {
            return side == Side.ROOK ? Discord.State.POSTED_BY_ROOK : Discord.State.POSTED_BY_POLARLOGS;
        }
        if (address(kind).isEmpty()) {
            return Discord.State.NO_WEBHOOK;
        }
        return isWorking(kind) ? Discord.State.ON : Discord.State.REFUSED;
    }

    boolean includes(Alert alert, boolean isPostedByPolarLogs) {
        return isOn(PostKind.ALERTS, alert.side() == Side.ROOK ? rookPosts(PostKind.ALERTS) : isPostedByPolarLogs);
    }

    // Rook only posts the punishments of its own checks
    boolean includes(Punishment punishment, boolean isPostedByPolarLogs) {
        boolean isPostedByOthers = punishment.side() == Side.ROOK
                ? punishment.isOfOwnCheck() && rookPosts(PostKind.PUNISHMENTS)
                : isPostedByPolarLogs;
        return config.includes(punishment) && isOn(PostKind.PUNISHMENTS, isPostedByOthers);
    }

    private boolean isOn(PostKind kind, boolean isPostedByOthers) {
        PostConfig.Mode mode = config.post(kind).mode();
        return mode != PostConfig.Mode.OFF
                && !(mode == PostConfig.Mode.AUTO && isPostedByOthers)
                && isWorking(kind);
    }

    private boolean rookPosts(PostKind kind) {
        return rookPosts.kinds().contains(kind);
    }

    boolean rookDeletesRecordings() {
        return rookPosts.deletesRecordings();
    }

    Optional<WebhookAddress> address(PostKind kind) {
        return config.post(kind).webhook();
    }

    List<String> roles(PostKind kind) {
        return config.post(kind).roles();
    }

    boolean isWorking(WebhookAddress address) {
        return webhooks.find(address).filter(webhook -> !webhook.isOff()).isPresent();
    }

    private boolean isWorking(PostKind kind) {
        return address(kind).filter(this::isWorking).isPresent();
    }

    private boolean isLeftToOthers(PostKind kind, Side side) {
        Set<PostKind> theirs = side == Side.ROOK ? rookPosts.kinds() : polarLogsPosts;
        return config.post(kind).mode() == PostConfig.Mode.AUTO && theirs.contains(kind);
    }
}
