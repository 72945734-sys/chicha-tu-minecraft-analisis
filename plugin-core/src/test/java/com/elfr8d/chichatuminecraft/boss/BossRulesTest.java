package com.elfr8d.chichatuminecraft.boss;

import com.elfr8d.chichatuminecraft.util.ItemUtil;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BossRulesTest {

    @Test
    void rejectsContainersAndNonSolidSupportBlocks() {
        assertTrue(BossSpawnManager.isContainerMaterialName("CHEST"));
        assertTrue(BossSpawnManager.isContainerMaterialName("trapped_chest"));
        assertTrue(BossSpawnManager.isContainerMaterialName("ENDER_CHEST"));
        assertTrue(BossSpawnManager.isContainerMaterialName("BARREL"));
        assertTrue(BossSpawnManager.isContainerMaterialName("BLUE_SHULKER_BOX"));
        assertTrue(BossSpawnManager.isContainerMaterialName("HOPPER"));
        assertTrue(BossSpawnManager.isContainerMaterialName("FURNACE"));
        assertFalse(BossSpawnManager.isContainerMaterialName("DEEPSLATE"));
        assertFalse(BossSpawnManager.isContainerMaterialName("END_STONE"));

        assertFalse(BossSpawnManager.isValidSupportBlock("CHEST", true, false, true));
        assertFalse(BossSpawnManager.isValidSupportBlock("BARREL", true, false, false));
        assertFalse(BossSpawnManager.isValidSupportBlock("STONE", true, false, true));
        assertFalse(BossSpawnManager.isValidSupportBlock("AIR", false, false, false));
        assertFalse(BossSpawnManager.isValidSupportBlock("WATER", false, true, false));
        assertTrue(BossSpawnManager.isValidSupportBlock("DEEPSLATE", true, false, false));
        assertTrue(BossSpawnManager.isValidSupportBlock("END_STONE", true, false, false));
    }

    @Test
    void validatesVerticalClearanceAndOpenSkyForSafeSpawn() {
        boolean[] clear4 = new boolean[]{false, false, false, false};
        boolean[] blockedHead = new boolean[]{false, false, true, false};

        // Valid support + 4 clear blocks (cave boss with ceiling higher up)
        assertTrue(BossSpawnManager.isSafeSpawnColumn(true, 4, clear4, true, false));
        // Invalid if open sky is required (e.g. Amaru) and solid block exists above
        assertFalse(BossSpawnManager.isSafeSpawnColumn(true, 4, clear4, true, true));
        // Valid if open sky is required and no solid block exists above
        assertTrue(BossSpawnManager.isSafeSpawnColumn(true, 4, clear4, false, true));
        // Invalid if any block within required vertical clearance is solid
        assertFalse(BossSpawnManager.isSafeSpawnColumn(true, 4, blockedHead, false, false));
        // Invalid if support block is invalid (e.g. chest / air / liquid)
        assertFalse(BossSpawnManager.isSafeSpawnColumn(false, 4, clear4, false, false));
        // Invalid if clearance array is shorter than required clearance
        assertFalse(BossSpawnManager.isSafeSpawnColumn(true, 5, clear4, false, false));
    }

    @Test
    void enforcesLineOfSightOrPriorDamageAggroForWallSkills() {
        UUID engaged = UUID.randomUUID();
        UUID bystander = UUID.randomUUID();
        Set<UUID> attackers = Set.of(engaged);

        assertTrue(BossCombatManager.canSkillAffectPlayer(true, false));
        assertTrue(BossCombatManager.canSkillAffectPlayer(false, true));
        assertFalse(BossCombatManager.canSkillAffectPlayer(false, false));

        // Direct LOS allows skill/target even without prior damage
        assertTrue(BossCombatManager.canSkillAffectPlayer(bystander, true, attackers));
        // Without LOS, only players who previously damaged the boss can be hit through walls
        assertTrue(BossCombatManager.canSkillAffectPlayer(engaged, false, attackers));
        assertFalse(BossCombatManager.canSkillAffectPlayer(bystander, false, attackers));
        assertFalse(BossCombatManager.canSkillAffectPlayer(null, false, attackers));
        assertFalse(BossCombatManager.canSkillAffectPlayer(engaged, false, null));
    }

    @Test
    void protectsNewPlayersUnderFourHoursAndActiveAmuletHolders() {
        int fourHoursTicks = BossSpawnManager.MIN_PLAYTIME_TICKS_FOR_BOSS;
        assertEquals(288_000, fourHoursTicks);

        // Player < 4h is protected regardless of amulet
        assertTrue(BossSpawnManager.isPlayerProtectedFromBossSpawn(0, false));
        assertTrue(BossSpawnManager.isPlayerProtectedFromBossSpawn(fourHoursTicks - 1, false));
        assertTrue(BossSpawnManager.isPlayerProtectedFromBossSpawn(fourHoursTicks - 1, true));

        // Player >= 4h without amulet or with inactive amulet can spawn bosses
        assertFalse(BossSpawnManager.isPlayerProtectedFromBossSpawn(fourHoursTicks, false));
        assertFalse(BossSpawnManager.isPlayerProtectedFromBossSpawn(fourHoursTicks + 10_000, false));

        // Player >= 4h with active amulet is protected
        assertTrue(BossSpawnManager.isPlayerProtectedFromBossSpawn(fourHoursTicks, true));
        assertTrue(BossSpawnManager.isPlayerProtectedFromBossSpawn(fourHoursTicks + 100_000, true));

        // Pure PDC state transitions for ACTIVO / INACTIVO
        assertTrue(ItemUtil.isAmuletStateActive(ItemUtil.AMULET_STATE_ACTIVE));
        assertFalse(ItemUtil.isAmuletStateActive(ItemUtil.AMULET_STATE_INACTIVE));
        assertFalse(ItemUtil.isAmuletStateActive(null));
        assertEquals(ItemUtil.AMULET_STATE_INACTIVE, ItemUtil.nextAmuletState(ItemUtil.AMULET_STATE_ACTIVE));
        assertEquals(ItemUtil.AMULET_STATE_ACTIVE, ItemUtil.nextAmuletState(ItemUtil.AMULET_STATE_INACTIVE));
        assertEquals(ItemUtil.AMULET_STATE_ACTIVE, ItemUtil.nextAmuletState(null));
    }

    @Test
    void enforcesOpenSkySpecAndIgnoresOnlyAirAndTreeLeaves() {
        assertTrue(BossSpawnManager.EL_TUNCHE.requireOpenSky());
        assertTrue(BossSpawnManager.CHULLACHAQUI.requireOpenSky());
        assertTrue(BossSpawnManager.AMARU.requireOpenSky());
        assertTrue(BossSpawnManager.CENTINELA_VACIO.requireOpenSky());
        assertFalse(BossSpawnManager.EL_MUKI.requireOpenSky());
        assertFalse(BossSpawnManager.SUPAY_AZUFRE.requireOpenSky());
        assertEquals(5, BossSpawnManager.SUPAY_AZUFRE.requiredClearance());

        assertFalse(BossSpawnManager.isSkyObstruction("AIR", true));
        assertFalse(BossSpawnManager.isSkyObstruction("CAVE_AIR", true));
        assertFalse(BossSpawnManager.isSkyObstruction("OAK_LEAVES", false));
        assertFalse(BossSpawnManager.isSkyObstruction("DARK_OAK_LEAVES", false));
        assertFalse(BossSpawnManager.isSkyObstruction("JUNGLE_LEAVES", false));

        assertTrue(BossSpawnManager.isSkyObstruction("STONE", false));
        assertTrue(BossSpawnManager.isSkyObstruction("DIRT", false));
        assertTrue(BossSpawnManager.isSkyObstruction("GLASS", false));
        assertTrue(BossSpawnManager.isSkyObstruction("WATER", false));
        assertTrue(BossSpawnManager.isSkyObstruction("OAK_LOG", false));
        assertTrue(BossSpawnManager.isSkyObstruction("OAK_PLANKS", false));
    }
}
