package net.getspawners;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.getspawners.testing.BeaconMiningScenario;
import net.minecraft.gametest.framework.GameTestHelper;

public class BeaconMiningTests {
    @GameTest(structure = "getspawners-test:beacon_mining", skyAccess = true, maxTicks = 1200)
    public void diamondHasteTwoEfficiencyFive(GameTestHelper helper) {
        BeaconMiningScenario.diamond(helper);
    }

    @GameTest(structure = "getspawners-test:beacon_mining", skyAccess = true, maxTicks = 1200)
    public void netheriteHasteTwoEfficiencyFive(GameTestHelper helper) {
        BeaconMiningScenario.netherite(helper);
    }
}
