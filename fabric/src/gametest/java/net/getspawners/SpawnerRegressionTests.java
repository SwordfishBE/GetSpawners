package net.getspawners;

import net.fabricmc.fabric.api.permission.v1.PermissionContext;
import net.fabricmc.fabric.api.permission.v1.PermissionEvents;
import net.fabricmc.fabric.api.permission.v1.PermissionNode;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.Permissions;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class SpawnerRegressionTests {
    private static final BlockPos POS = new BlockPos(1, 1, 1);

    @GameTest
    public void placementIsImmediate(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack stack = SpawnerItemUtil.createSpawnerItem(EntityTypes.ZOMBIE, 2);
        place(helper, player, stack);
        assertType(helper, EntityTypes.ZOMBIE);
        helper.assertTrue(stack.getCount() == 1, "Successful placement consumes exactly one spawner");
        helper.succeed();
    }

    @GameTest
    public void blockedPlacementDoesNotRetypeExistingSpawner(GameTestHelper helper) {
        helper.setBlock(POS, Blocks.SPAWNER);
        helper.getBlockEntity(POS, SpawnerBlockEntity.class).setEntityId(EntityTypes.SKELETON, helper.getLevel().getRandom());
        ItemStack stack = SpawnerItemUtil.createSpawnerItem(EntityTypes.ZOMBIE, 2);
        place(helper, player(helper), stack);
        helper.assertTrue(stack.getCount() == 2, "Failed placement must not consume the stack");
        helper.runAfterDelay(6, () -> {
            assertType(helper, EntityTypes.SKELETON);
            helper.succeed();
        });
    }

    @GameTest
    public void lastDurabilityHitKeepsTypeAndSuppressesXp(GameTestHelper helper) {
        helper.setBlock(POS, Blocks.SPAWNER);
        var world = helper.getLevel();
        var pos = helper.absolutePos(POS);
        var state = world.getBlockState(pos);
        var spawner = helper.getBlockEntity(POS, SpawnerBlockEntity.class);
        spawner.setEntityId(EntityTypes.SKELETON, world.getRandom());
        ServerPlayer player = player(helper);
        ItemStack tool = silkTool(helper);
        tool.setDamageValue(tool.getMaxDamage() - 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(world, player, pos, state, spawner);
        ItemStack toolBeforeBreak = tool.copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var drops = Block.getDrops(state, world, pos, spawner, player, toolBeforeBreak);
        helper.assertTrue(drops.size() == 1 && SpawnerItemUtil.isSpawnerItemOfType(drops.getFirst(), EntityTypes.SKELETON),
                "Last tool hit must produce exactly one correctly typed spawner");
        state.spawnAfterBreak(world, pos, toolBeforeBreak, true, player);
        helper.assertEntityNotPresent(EntityTypes.EXPERIENCE_ORB);
        PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(world, player, pos, state, spawner);
        helper.assertFalse(GetSpawnersMod.shouldSuppressExperience(world, pos), "XP state must be consumed");
        helper.succeed();
    }

    @GameTest
    public void repeatedPlacementAndBreakNeverMixTypes(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        var world = helper.getLevel();
        var pos = helper.absolutePos(POS);
        for (int i = 0; i < 32; i++) {
            EntityType<?> type = i % 2 == 0 ? EntityTypes.ZOMBIE : EntityTypes.SKELETON;
            place(helper, player, SpawnerItemUtil.createSpawnerItem(type, 1));
            assertType(helper, type);
            ItemStack tool = silkTool(helper);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            var state = world.getBlockState(pos);
            var spawner = world.getBlockEntity(pos);
            PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(world, player, pos, state, spawner);
            var drops = Block.getDrops(state, world, pos, spawner, player, tool);
            helper.assertTrue(drops.size() == 1 && SpawnerItemUtil.isSpawnerItemOfType(drops.getFirst(), type), "Rapid break must keep its own type");
            world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(world, player, pos, state, spawner);
        }
        helper.runAfterDelay(10, () -> {
            helper.assertItemEntityNotPresent(Items.SPAWNER);
            helper.succeed();
        });
    }

    @GameTest
    public void ordinaryMiningStillDropsXp(GameTestHelper helper) {
        helper.setBlock(POS, Blocks.SPAWNER);
        var world = helper.getLevel();
        var pos = helper.absolutePos(POS);
        var state = world.getBlockState(pos);
        var player = player(helper);
        var tool = new ItemStack(Items.DIAMOND_PICKAXE);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        var drops = Block.getDrops(state, world, pos, world.getBlockEntity(pos), player, tool);
        helper.assertTrue(drops.stream().noneMatch(stack -> stack.is(Items.SPAWNER)), "Ordinary mining must not drop a spawner");
        state.spawnAfterBreak(world, pos, tool, true, player);
        helper.assertEntityPresent(EntityTypes.EXPERIENCE_ORB);
        helper.succeed();
    }

    @GameTest
    public void transientStateExpires(GameTestHelper helper) {
        helper.setBlock(POS, Blocks.SPAWNER);
        var world = helper.getLevel();
        var pos = helper.absolutePos(POS);
        helper.getBlockEntity(POS, SpawnerBlockEntity.class).setEntityId(EntityTypes.ZOMBIE, world.getRandom());
        var player = player(helper);
        var tool = silkTool(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(world, player, pos, world.getBlockState(pos), world.getBlockEntity(pos));
        Block.getDrops(world.getBlockState(pos), world, pos, world.getBlockEntity(pos), player, tool);
        helper.runAfterDelay(2, () -> {
            helper.assertFalse(GetSpawnersMod.shouldSuppressExperience(world, pos), "Unconsumed XP state must expire after the tick");
            helper.assertTrue(GetSpawnersMod.getDirectTypedSpawnerDrop(world, pos, null, player, tool).isEmpty(), "Unconsumed type cache must expire");
            helper.succeed();
        });
    }

    @GameTest
    public void retypingPreservesSettingsAndStack(GameTestHelper helper) {
        ItemStack original = SpawnerItemUtil.createSpawnerItem(EntityTypes.ZOMBIE, 32);
        original.set(DataComponents.CUSTOM_NAME, Component.literal("Custom spawner"));
        var data = original.get(DataComponents.BLOCK_ENTITY_DATA);
        var tag = data.copyTagWithoutId();
        tag.putShort("MinSpawnDelay", (short) 77);
        original.set(DataComponents.BLOCK_ENTITY_DATA, TypedEntityData.of(data.type(), tag));
        ItemStack changed = SpawnerItemUtil.withSpawnerItemType(original, EntityTypes.SKELETON);
        helper.assertTrue(changed.getCount() == 32, "Retyping keeps stack size");
        helper.assertTrue(changed.get(DataComponents.CUSTOM_NAME).equals(original.get(DataComponents.CUSTOM_NAME)), "Retyping keeps name");
        helper.assertTrue(changed.get(DataComponents.BLOCK_ENTITY_DATA).copyTagWithoutId().getShort("MinSpawnDelay").orElse((short) 0) == 77,
                "Retyping keeps custom spawner settings");
        helper.assertTrue(SpawnerItemUtil.isSpawnerItemOfType(original, EntityTypes.ZOMBIE), "Original stack must not be mutated");
        helper.assertTrue(SpawnerItemUtil.isSpawnerItemOfType(changed, EntityTypes.SKELETON), "Retyped stack must contain requested mob");
        helper.succeed();
    }

    private static ServerPlayer player(GameTestHelper helper) {
        return (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
    }

    @GameTest
    public void allSpawnEggTypesRoundTrip(GameTestHelper helper) {
        var registry = SpawnerTypeRegistry.create();
        int tested = 0;
        for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            if (item instanceof net.minecraft.world.item.SpawnEggItem) {
                var egg = new ItemStack(item);
                var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.stream()
                        .filter(candidate -> net.minecraft.world.item.SpawnEggItem.spawnsEntity(egg, candidate))
                        .findFirst().orElseThrow();
                var id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type);
                helper.assertTrue(registry.resolve(id.toString()).filter(found -> found == type).isPresent(),
                        "Spawn egg type must be available in commands: " + id);
                helper.assertTrue(registry.keys().contains(id.getPath()), "Spawn egg type must be listed: " + id);
                helper.assertTrue(SpawnerItemUtil.isSpawnerItemOfType(SpawnerItemUtil.createSpawnerItem(type, 1), type),
                        "Spawn egg type must survive the spawner item roundtrip: " + id);
                tested++;
            }
        }
        GetSpawnersMod.LOGGER.info("Snapshot spawn egg regression passed for {} entity types", tested);
        helper.succeed();
    }

    @GameTest
    public void frostbitePlacementAndMining(GameTestHelper helper) {
        var id = net.minecraft.resources.Identifier.withDefaultNamespace("frostbite");
        var type = SpawnerTypeRegistry.create().resolve(id.toString()).orElseThrow();
        var player = player(helper);
        place(helper, player, SpawnerItemUtil.createSpawnerItem(type, 1));
        assertType(helper, type);
        var tool = silkTool(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        var world = helper.getLevel();
        var pos = helper.absolutePos(POS);
        var drops = Block.getDrops(world.getBlockState(pos), world, pos, world.getBlockEntity(pos), player, tool);
        helper.assertTrue(drops.size() == 1 && SpawnerItemUtil.isSpawnerItemOfType(drops.getFirst(), type),
                "Frostbite spawner must keep its type when placed and mined");
        helper.succeed();
    }

    @GameTest
    public void minecraftVersionBounds(GameTestHelper helper) throws Exception {
        var metadata = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(GetSpawnersMod.MOD_ID).orElseThrow().getMetadata();
        var dependency = metadata.getDependencies().stream().filter(dep -> dep.getModId().equals("minecraft")).findFirst().orElseThrow();
        for (String id : new String[]{"26.4-snapshot-8", "26.4-snapshot-10", "26.4-pre-1", "26.4-rc-1", "26.4", "26.4.1-rc-1", "26.4.1"}) {
            helper.assertTrue(dependency.matches(normalizeMinecraftVersion(id)), "Supported Minecraft version rejected: " + id);
        }
        for (String id : new String[]{"26.3", "26.4-snapshot-1", "26.4-snapshot-6", "26.4-snapshot-7", "26.4.2-pre-1", "26.4.2", "26.5-snapshot-1", "26.5", "27.1"}) {
            helper.assertFalse(dependency.matches(normalizeMinecraftVersion(id)), "Unsupported Minecraft version accepted: " + id);
        }
        helper.succeed();
    }

    private static net.fabricmc.loader.api.Version normalizeMinecraftVersion(String id) throws Exception {
        return net.fabricmc.loader.api.Version.parse(net.fabricmc.loader.impl.game.minecraft.McVersionLookup.normalizeVersion(
                id, net.fabricmc.loader.impl.game.minecraft.McVersionLookup.getRelease(id)));
    }

    @GameTest
    public void updateCheckerUsesRawSnapshotId(GameTestHelper helper) throws Exception {
        var method = ModrinthUpdateChecker.class.getDeclaredMethod("currentMinecraftVersion");
        method.setAccessible(true);
        var minecraft = net.minecraft.SharedConstants.getCurrentVersion();
        helper.assertTrue(minecraft.id().equals(method.invoke(null)), "Modrinth requires the raw Minecraft release ID");
        helper.succeed();
    }

    @GameTest
    public void namespacedSetCommandAndConfigPermissions(GameTestHelper helper) throws Exception {
        var original = GetSpawnersMod.loadConfigForEditing();
        var edited = original.copy();
        var player = connectedPlayer(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, SpawnerItemUtil.createSpawnerItem(EntityTypes.ZOMBIE, 16));
        try {
            edited.useLuckPerms = false;
            edited.allowEveryoneSetCommand = false;
            GetSpawnersMod.applyEditedConfig(edited);
            helper.assertFalse(PermissionHelper.canUseCommand(player.createCommandSourceStack(), "getspawners.set", edited, false),
                    "Non-OP players must not have access when the config toggle is disabled");
            edited.allowEveryoneSetCommand = true;
            GetSpawnersMod.applyEditedConfig(edited);
            int result = runCommand(player.createCommandSourceStack(), "gs set minecraft:skeleton");
            helper.assertTrue(result == 1, "Namespaced type must parse and execute");
            helper.assertTrue(SpawnerItemUtil.isSpawnerItemOfType(player.getMainHandItem(), EntityTypes.SKELETON)
                    && player.getMainHandItem().getCount() == 16, "Command must change the full held stack");
            edited.useLuckPerms = true;
            PermissionHelper.refreshState(edited);
            helper.assertTrue(PermissionHelper.canUseCommand(player.createCommandSourceStack(), "getspawners.set", edited, true),
                    "Missing LuckPerms must fall back to the config toggle");
        } finally {
            GetSpawnersMod.applyEditedConfig(original);
        }
        helper.succeed();
    }

    @GameTest
    public void restrictedCommandsKeepConfigAndAdminAccess(GameTestHelper helper) {
        var original = GetSpawnersMod.loadConfigForEditing();
        var edited = original.copy();
        var player = connectedPlayer(helper);
        var source = player.createCommandSourceStack().withPermission(permission -> permission == Permissions.COMMANDS_ENTITY_SELECTORS);
        var admin = source.withPermission(permission -> permission == Permissions.COMMANDS_ADMIN
                || permission == Permissions.COMMANDS_ENTITY_SELECTORS);
        player.setItemInHand(InteractionHand.MAIN_HAND, SpawnerItemUtil.createSpawnerItem(EntityTypes.ZOMBIE, 1));
        String[] commands = {"types", "reload", "give @s minecraft:skeleton 2", "set minecraft:skeleton"};
        try {
            edited.useLuckPerms = false;
            edited.allowEveryoneGiveCommand = false;
            edited.allowEveryoneSetCommand = false;
            edited.allowEveryoneTypesCommand = false;
            GetSpawnersMod.applyEditedConfig(edited);
            for (String command : commands) {
                helper.assertTrue(runCommand(source, "gs " + command) == 0, "Restricted command must deny a non-admin: " + command);
            }
            helper.assertTrue(typeSuggestions(player).isEmpty(), "Denied set command must not disclose mob suggestions");
            helper.assertTrue(SpawnerItemUtil.isSpawnerItemOfType(player.getMainHandItem(), EntityTypes.ZOMBIE)
                    && player.getInventory().countItem(Items.SPAWNER) == 1, "Denied commands must not change the inventory");
            for (String command : commands) {
                helper.assertTrue(runCommand(admin, "getspawners " + command) == 1, "Admin must be able to run: " + command);
            }
            helper.assertTrue(player.getInventory().countItem(Items.SPAWNER) == 3, "Authorized give must deliver exactly two spawners");
            helper.assertTrue(runCommand(admin, "gs give @s minecraft:skeleton 65") == 0, "Give amount must remain limited to 64");
            edited.allowEveryoneGiveCommand = true;
            edited.allowEveryoneSetCommand = true;
            edited.allowEveryoneTypesCommand = true;
            GetSpawnersMod.applyEditedConfig(edited);
            for (String command : commands) {
                helper.assertTrue(runCommand(source, "gs " + command) == (command.equals("reload") ? 0 : 1),
                        "Config toggles must grant only the corresponding commands: " + command);
            }
            helper.assertTrue(typeSuggestions(player).contains("frostbite"), "Allowed set must suggest Frostbite for a matching prefix");
        } finally {
            GetSpawnersMod.applyEditedConfig(original);
        }
        helper.succeed();
    }

    @GameTest
    public void fabricPermissionProviderKeepsExistingNodes(GameTestHelper helper) throws Exception {
        var original = GetSpawnersMod.loadConfigForEditing();
        var edited = original.copy();
        var player = connectedPlayer(helper);
        var source = player.createCommandSourceStack().withPermission(PermissionSet.NO_PERMISSIONS);
        var admin = source.withPermission(permission -> permission == Permissions.COMMANDS_ADMIN);
        var decision = new java.util.concurrent.atomic.AtomicReference<Boolean>();
        var uuid = player.getUUID();
        PermissionEvents.ON_REQUEST.register(new PermissionEvents.OnRequest() {
            @Override
            public <T> T handlePermissionRequest(PermissionContext context, PermissionNode<T> node) {
                Boolean value = decision.get();
                if (!uuid.equals(context.uuid()) || value == null) return null;
                return switch (node.key().toString()) {
                    case "getspawners:set", "getspawners:mine", "getspawners:nosilk" -> node.cast(value);
                    default -> null;
                };
            }
        });
        try {
            edited.useLuckPerms = true;
            edited.allowEveryoneSetCommand = true;
            edited.noSilkTouchSpawners = true;
            GetSpawnersMod.applyEditedConfig(edited);
            // Simulate an installed provider without requiring an incompatible LuckPerms JAR.
            var active = PermissionHelper.class.getDeclaredField("luckPermsActive");
            active.setAccessible(true);
            active.setBoolean(null, true);
            player.setItemInHand(InteractionHand.MAIN_HAND, SpawnerItemUtil.createSpawnerItem(EntityTypes.ZOMBIE, 1));
            String command = "gs set minecraft:skeleton";
            helper.assertTrue(runCommand(source, command) == 0, "Undefined permission must deny non-admin despite config toggle");
            helper.assertTrue(runCommand(admin, command) == 1, "Undefined command permission must retain admin fallback");
            helper.assertFalse(PermissionHelper.canMineSpawner(player, true), "Undefined mine permission must deny");
            helper.assertFalse(PermissionHelper.canBypassSilk(player, edited), "Undefined nosilk permission must deny despite config toggle");
            decision.set(true);
            helper.assertTrue(runCommand(source, command) == 1, "Provider grant for getspawners:set must permit the command");
            helper.assertTrue(PermissionHelper.canMineSpawner(player, true), "Provider grant for getspawners:mine must allow mining");
            helper.assertTrue(PermissionHelper.canBypassSilk(player, edited), "Provider grant for getspawners:nosilk must bypass Silk Touch");
            decision.set(false);
            helper.assertTrue(runCommand(admin, command) == 0, "Explicit denial must override admin fallback");
            helper.assertFalse(PermissionHelper.canMineSpawner(player, true), "Explicit mine denial must deny");
            helper.assertFalse(PermissionHelper.canBypassSilk(player, edited), "Explicit nosilk denial must deny");
        } finally {
            decision.set(null);
            GetSpawnersMod.applyEditedConfig(original);
        }
        helper.succeed();
    }

    @GameTest
    public void canceledBreakClearsTransientState(GameTestHelper helper) {
        helper.setBlock(POS, Blocks.SPAWNER);
        var world = helper.getLevel();
        var pos = helper.absolutePos(POS);
        var spawner = helper.getBlockEntity(POS, SpawnerBlockEntity.class);
        spawner.setEntityId(EntityTypes.ZOMBIE, world.getRandom());
        var player = connectedPlayer(helper);
        var tool = silkTool(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(world, player, pos, world.getBlockState(pos), spawner);
        PlayerBlockBreakEvents.CANCELED.invoker().onBlockBreakCanceled(world, player, pos, world.getBlockState(pos), spawner);
        helper.assertTrue(GetSpawnersMod.getDirectTypedSpawnerDrop(world, pos, null, player, tool).isEmpty(),
                "Canceled break must not leave cached type data behind");
        helper.assertFalse(GetSpawnersMod.shouldSuppressExperience(world, pos), "Canceled break must not leave XP suppression behind");
        helper.succeed();
    }

    @GameTest
    public void updateCheckerRejectsIncompatibleRelease(GameTestHelper helper) throws Exception {
        var method = ModrinthUpdateChecker.class.getDeclaredMethod("extractLatestVersion", String.class, String.class);
        method.setAccessible(true);
        String versions = """
                [{"version_number":"99.0.0","date_published":"2026-10-19T00:00:00Z",
                  "version_type":"release","loaders":["neoforge"],"game_versions":["26.3"]},
                 {"version_number":"98.0.0","date_published":"2026-10-18T00:00:00Z",
                  "version_type":"release","loaders":["fabric"],"game_versions":["26.2"]}]
                """;
        var result = (java.util.Optional<?>) method.invoke(null, versions, "26.3");
        helper.assertTrue(result.isEmpty(), "An incompatible loader or game version must never be recommended");
        helper.succeed();
    }

    private static ItemStack silkTool(GameTestHelper helper) {
        ItemStack tool = new ItemStack(Items.DIAMOND_PICKAXE);
        tool.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
        return tool;
    }

    private static java.util.List<String> typeSuggestions(ServerPlayer player) {
        var context = new net.minecraft.commands.ServerPlayerSuggestionContext(player);
        return player.level().getServer().getCommands().suggestionBox().parse("gs set fro", context)
                .computeSuggestions().join().getList().stream().map(com.mojang.brigadier.suggestion.Suggestion::getText).toList();
    }

    private static int runCommand(net.minecraft.commands.CommandSourceStack source, String command) {
        int[] result = {0};
        source.getServer().getCommands().performPrefixedCommand(source.withCallback((success, value) -> {
            if (success) result[0] = value;
        }), command);
        return result[0];
    }

    private static ServerPlayer connectedPlayer(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        helper.runBeforeTestEnd(() -> helper.getLevel().getServer().getPlayerList().remove(player));
        return player;
    }

    private static void place(GameTestHelper helper, ServerPlayer player, ItemStack stack) {
        helper.setBlock(POS.below(), Blocks.STONE);
        var world = helper.getLevel();
        var support = helper.absolutePos(POS.below());
        var hit = new BlockHitResult(Vec3.atCenterOf(support).add(0, 0.5, 0), Direction.UP, support, false);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        UseBlockCallback.EVENT.invoker().interact(player, world, InteractionHand.MAIN_HAND, hit);
        ((BlockItem) Items.SPAWNER).place(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit));
    }

    private static void assertType(GameTestHelper helper, EntityType<?> expected) {
        var spawner = helper.getBlockEntity(POS, SpawnerBlockEntity.class);
        helper.assertTrue(SpawnerItemUtil.readEntityTypeFromBlockEntityNbt(spawner.saveWithFullMetadata(helper.getLevel().registryAccess()))
                .filter(type -> type == expected).isPresent(), "Placed spawner must have the requested type immediately");
    }
}
