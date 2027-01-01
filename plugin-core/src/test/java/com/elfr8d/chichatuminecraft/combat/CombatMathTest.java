package com.elfr8d.chichatuminecraft.combat;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CombatMathTest {

    @Test
    void pvpScalingIsExactly65Percent() {
        assertEquals(6.5, WeaponAbilityListener.computeAbilityDamage(10.0, true, false, false), 0.001);
        assertEquals(3.9, WeaponAbilityListener.computeAbilityDamage(6.0, true, true, false), 0.001);
        // PvE with Ceviche against Boss gets +10%
        assertEquals(11.0, WeaponAbilityListener.computeAbilityDamage(10.0, false, true, true), 0.001);
        // PvE without Boss stays at 100%
        assertEquals(10.0, WeaponAbilityListener.computeAbilityDamage(10.0, false, true, false), 0.001);
    }

    @Test
    void combinedMaxHealthNeverExceeds30HpCeiling() {
        // Base 20
        assertEquals(20.0, ArmorSetManager.computeEffectiveMaxHealth(false, 0.0), 0.001);
        // Tungsten 4p (+4) = 24
        assertEquals(24.0, ArmorSetManager.computeEffectiveMaxHealth(true, 0.0), 0.001);
        // Cucardas max (+6) = 26
        assertEquals(26.0, ArmorSetManager.computeEffectiveMaxHealth(false, 6.0), 0.001);
        // Tungsten (+4) + Cucardas (+6) = 30
        assertEquals(30.0, ArmorSetManager.computeEffectiveMaxHealth(true, 6.0), 0.001);
        // Even if excessive value passed, clamped at 30.0 HP
        assertEquals(30.0, ArmorSetManager.computeEffectiveMaxHealth(true, 15.0), 0.001);
    }

    @Test
    void manaPoolCostReductionAndCooldownReduction() {
        // Base 100 + Cobalt 4p (40) + Rank N4 (10) = 150
        assertEquals(150.0, ManaManager.computeMaxMana(40.0, 10), 0.001);
        // Magic 2p reduces mana cost by 15% (20 -> 17.0)
        assertEquals(17.0, ManaManager.applyCostReduction(20.0, 0.15), 0.001);
        // Magic 4p reduces cooldown by 15% (10000ms -> 8500ms)
        assertEquals(8500L, WeaponAbilityListener.computeCooldownMs(10_000L, 0.15));
    }
}
