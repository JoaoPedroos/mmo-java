package com.mmo.server.world;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class CombatStatsTest {

    @Test
    void acc1000VsEva2000NeverHits() {
        CombatStats attacker = new CombatStats(100, 20, 1000, 900, 0.25f, 1.75f);
        CombatStats highEvaMob = new CombatStats(50, 40, 1500, 2000, 0.10f, 1.75f);

        assertEquals(0.0f, CombatResolver.computeHitChance(1000, 2000), 1e-6f);

        Random rng = new Random(42L);
        for (int i = 0; i < 500; i++) {
            CombatResolver.Outcome out = CombatResolver.resolve(attacker, highEvaMob, 1.5f, rng);
            assertFalse(out.hit(), "Quem tem ACC 1000 nunca deve acertar monstro com EVA 2000");
            assertEquals(0, out.damage());
        }
    }

    @Test
    void higherAccuracyScalesHitChanceSmoothlyUpToCap() {
        float low = CombatResolver.computeHitChance(1200, 2000);   // ratio 0.60 -> ~17%
        float mid = CombatResolver.computeHitChance(1500, 2000);   // ratio 0.75 -> ~42.5%
        float equal = CombatResolver.computeHitChance(2000, 2000); // ratio 1.00 -> 85%
        float high = CombatResolver.computeHitChance(3000, 2000);  // ratio 1.50 -> 98% cap

        assertTrue(low > 0.0f && low < mid);
        assertTrue(mid < equal);
        assertEquals(CombatResolver.EQUAL_STAT_HIT_CHANCE, equal, 1e-5f);
        assertEquals(CombatResolver.MAX_HIT_CHANCE, high, 1e-5f);
    }

    @Test
    void defenseMitigatesDamageMonotonicallyAndNeverDropsBelowOneOnHit() {
        int dmgNoDef = CombatResolver.computeMitigatedDamage(100.0f, 0);
        int dmgLowDef = CombatResolver.computeMitigatedDamage(100.0f, 50);
        int dmgHighDef = CombatResolver.computeMitigatedDamage(100.0f, 200);
        int dmgExtremeDef = CombatResolver.computeMitigatedDamage(10.0f, 5000);

        assertEquals(100, dmgNoDef);
        assertTrue(dmgLowDef < dmgNoDef);
        assertTrue(dmgHighDef < dmgLowDef);
        assertEquals(1, dmgExtremeDef);
    }

    @Test
    void critMultipliesDamageWhenTriggered() {
        CombatStats alwaysCrit = new CombatStats(100, 0, 2500, 500, 1.0f, 2.0f);
        CombatStats target = new CombatStats(10, 0, 500, 500, 0.0f, 1.75f);

        // Guaranteed hit on seed where first float < 0.98
        Random rng = new Random(1L);
        CombatResolver.Outcome out = CombatResolver.resolve(alwaysCrit, target, 1.0f, rng);
        assertTrue(out.hit());
        assertTrue(out.critical());
        assertEquals(200, out.damage());
    }
}
