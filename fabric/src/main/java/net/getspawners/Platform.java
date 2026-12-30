package net.getspawners;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.permission.v1.PermissionContextOwner;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.Path;

public final class Platform implements ModInitializer {
    @Override
    public void onInitialize() {
        GetSpawnersMod.initialize();
    }

    static void registerEvents() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                GetSpawnersMod.registerCommands(dispatcher));
        PlayerBlockBreakEvents.BEFORE.register(GetSpawnersMod::beforeBreak);
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) ->
                GetSpawnersMod.afterBreak(world, pos));
        PlayerBlockBreakEvents.CANCELED.register((world, player, pos, state, blockEntity) ->
                GetSpawnersMod.afterBreak(world, pos));
        UseBlockCallback.EVENT.register((player, world, hand, hit) ->
                GetSpawnersMod.checkPlacement(player, world, hand));
        ServerTickEvents.END_SERVER_TICK.register(server -> GetSpawnersMod.clearTransientState());
        ServerLifecycleEvents.SERVER_STARTING.register(server -> GetSpawnersMod.clearTransientState());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> GetSpawnersMod.clearTransientState());
        ServerLifecycleEvents.SERVER_STARTED.register(server -> ModrinthUpdateChecker.checkOnceAsync());
    }

    static Path configDirectory() {
        return FabricLoader.getInstance().getConfigDir();
    }

    static boolean hasLuckPerms() {
        return FabricLoader.getInstance().isModLoaded("luckperms");
    }

    static boolean checkPermission(ServerPlayer player, String permission, boolean fallback) {
        if (hasLuckPerms() && LuckPermsIntegration.loadedUser(player) == null) {
            return false;
        }
        Identifier id = Identifier.parse(permission.replaceFirst("\\.", ":"));
        return ((PermissionContextOwner) player).checkPermission(id, fallback);
    }

    static String loader() {
        return "fabric";
    }

    static String version() {
        return FabricLoader.getInstance().getModContainer(GetSpawnersMod.MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
    }

    static int compareVersions(String first, String second) {
        try {
            return Version.parse(first).compareTo(Version.parse(second));
        } catch (VersionParsingException exception) {
            return -1;
        }
    }
}
