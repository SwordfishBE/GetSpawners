package net.getspawners.testing;

import net.getspawners.GetSpawnersMod;
import net.getspawners.GetSpawnersConfig;
import net.getspawners.PermissionHelper;
import net.getspawners.SpawnerItemUtil;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.node.Node;
import net.minecraft.commands.CommandSourceStack;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

final class LiveLuckPermsScenario {
    private LiveLuckPermsScenario() {
    }

    static void loadPlayer(ServerPlayer player) {
        LuckPermsProvider.get().getUserManager().loadUser(player.getUUID(), player.getGameProfile().name()).join();
    }

    static void verify(GameTestHelper helper, ServerPlayer player) {
        var user = LuckPermsProvider.get().getUserManager().getUser(player.getUUID());
        helper.assertTrue(user != null, "The real LuckPerms user must be loaded");
        var original = GetSpawnersMod.loadConfigForEditing();
        var config = original.copy();
        config.useLuckPerms = true;
        var ordinary = player.createCommandSourceStack().withPermission(PermissionSet.NO_PERMISSIONS);
        var admin = ordinary.withPermission(permission -> permission == Permissions.COMMANDS_ADMIN
                || permission == Permissions.COMMANDS_ENTITY_SELECTORS);
        try {
            GetSpawnersMod.applyEditedConfig(config);
            helper.assertTrue(PermissionHelper.isUsingLuckPerms(config), "LuckPerms must be the active permission provider");
            String[] commands = {"types", "give " + player.getGameProfile().name() + " minecraft:pig", "set minecraft:pig", "reload"};
            String[] nodes = {"types", "give", "set", "reload", "mine", "nosilk"};
            verifyMissingUser(helper, player, config);
            for (boolean grant : new boolean[]{true, false}) {
                for (int index = 0; index < nodes.length; index++) {
                    for (String action : nodes) {
                        boolean value = (index == nodes.length - 1 && action.equals("mine")) || (action.equals(nodes[index]) == grant);
                        var node = Node.builder("getspawners." + action);
                        user.data().remove(node.value(!value).build());
                        user.data().add(node.value(value).build());
                    }
                    user.getCachedData().invalidate();
                    if (index >= commands.length) {
                        verifyGameplay(helper, player, index == commands.length, grant);
                        continue;
                    }
                    String command = commands[index];
                    player.setItemInHand(InteractionHand.MAIN_HAND, SpawnerItemUtil.createSpawnerItem(BeaconMiningScenario.type("zombie"), 1));
                    helper.assertTrue(runCommand(grant ? ordinary : admin, "gs " + command) == (grant ? 1 : 0),
                            "Real LuckPerms decision must be " + grant + " for /gs " + command);
                    if (grant && nodes[index].equals("reload")) {
                        verifyInvalidReload(helper, ordinary, config);
                    }
                }
            }
            GetSpawnersMod.LOGGER.info("Real LuckPerms passed true/false checks for all six getspawners nodes");
        } finally {
            player.getInventory().clearContent();
            GetSpawnersMod.applyEditedConfig(original);
        }
    }

    private static void verifyMissingUser(GameTestHelper helper, ServerPlayer player, GetSpawnersConfig config) {
        var profile = new GameProfile(UUID.randomUUID(), "gs_unloaded");
        var cookie = CommonListenerCookie.createInitial(profile, false);
        var unloaded = new ServerPlayer(player.level().getServer(), player.level(), profile, cookie.clientInformation());
        var source = unloaded.createCommandSourceStack().withPermission(permission -> permission == Permissions.COMMANDS_ADMIN);
        helper.assertFalse(PermissionHelper.canUseCommand(source, "getspawners.set", config, true),
                "Missing LuckPerms data must deny even an admin");
    }

    private static void verifyInvalidReload(GameTestHelper helper, CommandSourceStack source, GetSpawnersConfig config) {
        try {
            var field = GetSpawnersConfig.class.getDeclaredField("CONFIG_PATH");
            field.setAccessible(true);
            Path path = (Path) field.get(null);
            String invalid = "{\"useLuckPerms\": null}";
            try {
                Files.writeString(path, invalid);
                helper.assertTrue(runCommand(source, "gs reload") == 0, "Invalid config must reject reload");
                helper.assertTrue(Files.readString(path).equals(invalid), "Invalid config must stay untouched");
                helper.assertTrue(GetSpawnersMod.loadConfigForEditing().useLuckPerms, "Reload must keep the active policy");
            } finally {
                GetSpawnersMod.applyEditedConfig(config);
            }
        } catch (ReflectiveOperationException | java.io.IOException exception) {
            throw new IllegalStateException("Could not test invalid config reload", exception);
        }
    }

    private static void verifyGameplay(GameTestHelper helper, ServerPlayer player, boolean mineNode, boolean grant) {
        var level = helper.getLevel();
        BlockPos relative = new BlockPos(14, 1, 8);
        BlockPos support = helper.absolutePos(relative.below());
        BlockPos pos = support.above();
        var zombie = BeaconMiningScenario.type("zombie");
        var originalSupport = level.getBlockState(support);
        level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        player.setPos(pos.getX() + 2.5, pos.getY(), pos.getZ() + 0.5);
        if (mineNode) {
            var stack = SpawnerItemUtil.createSpawnerItem(zombie, 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            var hit = new BlockHitResult(Vec3.atCenterOf(support).add(0, 0.5, 0), Direction.UP, support, false);
            player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(level.getBlockState(pos).is(Blocks.SPAWNER) == grant, "mine node must gate placement");
        }
        helper.setBlock(relative, Blocks.SPAWNER);
        ((net.minecraft.world.level.block.entity.SpawnerBlockEntity) level.getBlockEntity(pos)).setEntityId(zombie, level.getRandom());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        player.gameMode.destroyBlock(pos);
        var area = new AABB(pos).inflate(1.0);
        var drops = level.getEntitiesOfClass(ItemEntity.class, area);
        if (mineNode) {
            helper.assertTrue(level.getBlockState(pos).isAir() == grant, "mine node must gate breaking");
        } else {
            helper.assertTrue(level.getBlockState(pos).isAir(), "Player has mine permission");
            helper.assertTrue(drops.stream().anyMatch(drop -> SpawnerItemUtil.isSpawnerItemOfType(drop.getItem(), zombie)) == grant,
                    "nosilk node must gate the typed drop without Silk Touch");
        }
        drops.forEach(ItemEntity::discard);
        level.getEntitiesOfClass(ExperienceOrb.class, area).forEach(ExperienceOrb::discard);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(support, originalSupport);
    }

    private static int runCommand(CommandSourceStack source, String command) {
        int[] result = {0};
        source.getServer().getCommands().performPrefixedCommand(source.withCallback((success, value) -> {
            if (success) result[0] = value;
        }), command);
        return result[0];
    }
}
