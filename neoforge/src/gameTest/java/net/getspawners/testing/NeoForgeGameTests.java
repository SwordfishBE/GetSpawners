package net.getspawners.testing;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.StructureUtils;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.getspawners.GetSpawnersMod;
import net.getspawners.SpawnerItemUtil;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLConstructModEvent;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.nio.file.Path;
import java.util.function.Consumer;

@Mod(NeoForgeGameTests.MOD_ID)
public final class NeoForgeGameTests {
    static final String MOD_ID = "getspawners_test";

    public NeoForgeGameTests(IEventBus bus) {
        var functions = DeferredRegister.create(Registries.TEST_FUNCTION, MOD_ID);
        functions.register("diamond", () -> (Consumer<GameTestHelper>) BeaconMiningScenario::diamond);
        functions.register("netherite", () -> (Consumer<GameTestHelper>) BeaconMiningScenario::netherite);
        functions.register("set_permissions", () -> (Consumer<GameTestHelper>) NeoForgeGameTests::setPermissions);
        functions.register(bus);
        bus.addListener((FMLConstructModEvent event) -> event.enqueueWork(() ->
                StructureUtils.testStructuresSourceDir = Path.of(System.getProperty("getspawners.testStructures"))));
        bus.addListener(NeoForgeGameTests::registerTests);
    }

    private static void registerTests(RegisterGameTestsEvent event) {
        var environment = event.registerEnvironment(id("default"), new TestEnvironmentDefinition.AllOf());
        var data = new TestData<>(environment, Level.OVERWORLD, id("beacon_mining"),
                1200, 0, true, Rotation.NONE, false, 1, 1, true, 2);
        String[] cases = Boolean.parseBoolean(System.getenv("GETSPAWNERS_LUCKPERMS_TEST"))
                ? new String[]{"diamond", "netherite"}
                : new String[]{"diamond", "netherite", "set_permissions"};
        for (String name : cases) {
            event.registerTest(id(name),
                    new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id(name)), data));
        }
    }

    private static void setPermissions(GameTestHelper helper) {
        var original = GetSpawnersMod.loadConfigForEditing();
        var config = original.copy();
        var player = helper.makeMockServerPlayerInLevel();
        var source = player.createCommandSourceStack().withPermission(PermissionSet.NO_PERMISSIONS);
        player.setItemInHand(InteractionHand.MAIN_HAND, SpawnerItemUtil.createSpawnerItem(BeaconMiningScenario.type("zombie"), 2));
        try {
            config.useLuckPerms = false;
            config.allowEveryoneSetCommand = false;
            GetSpawnersMod.applyEditedConfig(config);
            helper.assertTrue(runCommand(source, "gs set minecraft:skeleton") == 0, "Non-admin set must be denied");
            helper.assertTrue(SpawnerItemUtil.isSpawnerItemOfType(player.getMainHandItem(), BeaconMiningScenario.type("zombie")),
                    "Denied set must not change the stack");
            var admin = source.withPermission(permission -> permission == Permissions.COMMANDS_ADMIN);
            helper.assertTrue(runCommand(admin, "gs set minecraft:skeleton") == 1, "Admin set must succeed");
            config.allowEveryoneSetCommand = true;
            GetSpawnersMod.applyEditedConfig(config);
            helper.assertTrue(runCommand(source, "gs set minecraft:pig") == 1, "Config must allow non-admin set");
            helper.assertTrue(SpawnerItemUtil.isSpawnerItemOfType(player.getMainHandItem(), BeaconMiningScenario.type("pig"))
                    && player.getMainHandItem().getCount() == 2, "Allowed set must change the type without changing the count");
        } finally {
            GetSpawnersMod.applyEditedConfig(original);
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }

    private static int runCommand(CommandSourceStack source, String command) {
        int[] result = {0};
        source.getServer().getCommands().performPrefixedCommand(source.withCallback((success, value) -> {
            if (success) result[0] = value;
        }), command);
        return result[0];
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
