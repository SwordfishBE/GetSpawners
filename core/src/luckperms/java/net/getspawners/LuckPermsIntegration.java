package net.getspawners;

import net.luckperms.api.LuckPermsProvider;
import net.minecraft.server.level.ServerPlayer;

final class LuckPermsIntegration {
    private LuckPermsIntegration() {
    }

    static net.luckperms.api.model.user.User loadedUser(ServerPlayer player) {
        final net.luckperms.api.LuckPerms api;
        try {
            api = LuckPermsProvider.get();
        } catch (IllegalStateException unavailable) {
            return null;
        }
        return api.getUserManager().getUser(player.getUUID());
    }

    static boolean check(ServerPlayer player, String permission, boolean fallback) {
        var user = loadedUser(player);
        if (user == null) {
            return false;
        }
        var api = LuckPermsProvider.get();
        var options = api.getContextManager().getQueryOptions(user)
                .orElseGet(api.getContextManager()::getStaticQueryOptions);
        return switch (user.getCachedData().getPermissionData(options).checkPermission(permission)) {
            case TRUE -> true;
            case FALSE -> false;
            case UNDEFINED -> fallback;
        };
    }
}
