package io.github.theonx.rooklogs.polar;

import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.theonx.rooklogs.message.Messages;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;
import top.polar.api.PolarApi;
import top.polar.api.PolarApiAccessor;
import top.polar.api.event.CancellablePolarEvent;
import top.polar.api.event.listener.ListenerPriority;
import top.polar.api.event.listener.RegisteredListener;
import top.polar.api.exception.PolarNotLoadedException;
import top.polar.api.loader.LoaderApi;
import top.polar.api.user.event.CloudDetectionEvent;
import top.polar.api.user.event.DetectionAlertEvent;
import top.polar.api.user.event.MitigationEvent;
import top.polar.api.user.event.PunishmentEvent;

/** Connects to Polar. This class and those it uses are only loaded where Polar is installed. */
final class PolarHook {

    private static final Duration COMBINE = Duration.ofSeconds(1);
    private static final Duration COMBINE_MITIGATIONS = Duration.ofSeconds(5);
    private static final double LOWEST_MITIGATION = 5;

    private final PolarApi api;
    private final PolarOutput output;
    private final Consumer<Throwable> failed;
    private final List<RegisteredListener<?>> listeners = new CopyOnWriteArrayList<>();

    private PolarHook(PolarApi api, PolarOutput output, Consumer<Throwable> failed) {
        this.api = api;
        this.output = output;
        this.failed = failed;
    }

    static void whenLoaded(Runnable callback) {
        LoaderApi.registerEnableCallback(callback);
    }

    static PolarHook connect(PolarOutput output, Consumer<Throwable> failed) throws PolarNotLoadedException {
        @Nullable PolarApi api = PolarApiAccessor.access().get();
        if (api == null) {
            throw new PolarNotLoadedException();
        }
        return new PolarHook(api, output, failed);
    }

    void listen() {
        listen(DetectionAlertEvent.class, event -> output.add(PolarEntries.flag(event, now()), COMBINE));
        listen(CloudDetectionEvent.class, event -> output.add(PolarEntries.flag(event, now()), COMBINE));
        listen(PunishmentEvent.class, event -> output.add(
                PolarEntries.punishment(event, now()), Objects.requireNonNullElse(event.reason(), "")));
        listen(MitigationEvent.class, event -> {
            if (!event.verbose() && event.check().violationLevel() >= LOWEST_MITIGATION) {
                output.add(PolarEntries.flag(event, now()), COMBINE_MITIGATIONS);
            }
        });
    }

    void addCommand(Plugin plugin, LiteralCommandNode<CommandSourceStack> logs, Messages messages) {
        api.subcommands().registerSubcommand(new PolarSubcommandLogs(logs, messages), plugin);
    }

    private <E extends CancellablePolarEvent> void listen(Class<E> type, Consumer<E> listener) {
        Consumer<E> guarded = event -> {
            try {
                if (!event.cancelled()) {
                    listener.accept(event);
                }
            } catch (LinkageError unfit) {
                failed.accept(unfit);
            }
        };
        listeners.add(api.events().repository().registerListener(type, guarded, ListenerPriority.RUN_LAST));
    }

    void stop() {
        listeners.forEach(listener -> api.events().repository().unregisterListener(listener));
    }

    private static long now() {
        return System.currentTimeMillis();
    }
}
