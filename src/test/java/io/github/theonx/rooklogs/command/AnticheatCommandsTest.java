package io.github.theonx.rooklogs.command;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.brigadier.tree.CommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;

class AnticheatCommandsTest {

    private final AnticheatCommands commands = new AnticheatCommands(null, null, null, new AdminCommands(
            null, null, new WebhookCommands(null, null), new ImportCommand(null, null, null), null, null, null));

    private static Set<String> allowed(CommandNode<CommandSourceStack> logs, String permission) {
        CommandSender sender = fake(CommandSender.class, permission::equals);
        CommandSourceStack source = fake(CommandSourceStack.class, _ -> sender);
        return logs.canUse(source)
                ? logs.getChildren().stream()
                        .filter(child -> child.canUse(source))
                        .map(CommandNode::getName)
                        .collect(Collectors.toSet())
                : Set.of();
    }

    private static <T> T fake(Class<T> type, Function<Object, Object> answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (_, _, arguments) ->
                answer.apply(arguments == null ? "" : arguments[0])));
    }

    @Test
    void eachPermissionOnlyOpensItsPart() {
        for (CommandNode<CommandSourceStack> logs : List.of(commands.rookLogs("logs"), commands.allLogs("ac"))) {
            assertEquals(Set.of("status"), allowed(logs, "rooklogs.status"));
            assertEquals(Set.of("webhook"), allowed(logs, "rooklogs.webhook"));
            assertEquals(Set.of("reload"), allowed(logs, "rooklogs.reload"));
            assertEquals(Set.of("import"), allowed(logs, "rooklogs.import"));
            assertEquals(Set.of("info", "player"), allowed(logs, "rooklogs.rook"));
        }
    }

    @Test
    void polarIsOnlyListedWhereItBelongs() {
        assertEquals(Set.of("info", "player"), allowed(commands.allLogs("ac"), "rooklogs.polar"));
        assertEquals(Set.of(), allowed(commands.rookLogs("logs"), "rooklogs.polar"));
    }
}
