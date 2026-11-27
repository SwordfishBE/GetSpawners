package net.getspawners;

import net.fabricmc.fabric.api.permission.v1.PermissionContextOwner;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;

public final class PermissionHelper {
    private static volatile boolean luckPermsInstalled;
    private static volatile boolean luckPermsActive;

    private PermissionHelper() {
    }

    public static void refreshState(GetSpawnersConfig config) {
        luckPermsInstalled = FabricLoader.getInstance().isModLoaded("luckperms");
        luckPermsActive = config.useLuckPerms && luckPermsInstalled;
    }

    public static boolean isLuckPermsAvailable() {
        return luckPermsInstalled;
    }

    public static boolean isUsingLuckPerms(GetSpawnersConfig config) {
        return config.useLuckPerms && luckPermsActive;
    }

    public static boolean canUseCommand(
            CommandSourceStack source,
            String permission,
            GetSpawnersConfig config,
            boolean allowEveryoneWhenConfigMode
    ) {
        if (!isUsingLuckPerms(config)) {
            return allowEveryoneWhenConfigMode || source.permissions().hasPermission(Permissions.COMMANDS_ADMIN);
        }

        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return true;
        }

        return checkPlayer(player, permission, source.permissions().hasPermission(Permissions.COMMANDS_ADMIN));
    }

    public static boolean canMineSpawner(ServerPlayer player, boolean useLuckPerms) {
        if (!useLuckPerms || !luckPermsActive) {
            return true;
        }

        return checkPlayer(player, "getspawners.mine", false);
    }

    public static boolean canBypassSilk(ServerPlayer player, GetSpawnersConfig config) {
        if (!config.useLuckPerms || !luckPermsActive) {
            return config.noSilkTouchSpawners;
        }

        return checkPlayer(player, "getspawners.nosilk", false);
    }

    private static boolean checkPlayer(ServerPlayer player, String permission, boolean fallback) {
        // LuckPerms maps Fabric's namespace:path back to the existing namespace.path node.
        Identifier id = Identifier.parse(permission.replaceFirst("\\.", ":"));
        return ((PermissionContextOwner) player).checkPermission(id, fallback);
    }
}
