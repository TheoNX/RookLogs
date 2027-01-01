package io.github.theonx.rooklogs.polar;

import io.papermc.paper.command.brigadier.CommandSourceStack;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.jspecify.annotations.Nullable;

/** A player or the console, whose command came through Polar and not through Paper. */
record PolarSource(CommandSender sender) implements CommandSourceStack {

    @Override
    public Location getLocation() {
        return sender instanceof Entity entity
                ? entity.getLocation()
                : Bukkit.getWorlds().getFirst().getSpawnLocation();
    }

    @Override
    public CommandSender getSender() {
        return sender;
    }

    @Override
    public @Nullable Entity getExecutor() {
        return sender instanceof Entity entity ? entity : null;
    }

    @Override
    public CommandSourceStack withLocation(Location location) {
        return this;
    }

    @Override
    public CommandSourceStack withExecutor(Entity executor) {
        return this;
    }
}
