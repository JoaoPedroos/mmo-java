package com.mmo.client.world;

import com.mmo.client.engine.camera.OrbitalCamera;
import com.mmo.client.engine.graphics.MeshData;
import com.mmo.client.engine.graphics.StylizedModels;
import com.mmo.client.hud.HudModalManager;
import com.mmo.client.hud.HudState;
import com.mmo.shared.model.EntityState;
import com.mmo.shared.model.EntityType;
import com.mmo.shared.protocol.Packet;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testes headless (zero OpenGL/GLFW) da Sprint 12 — Edicao AVATARA:
 * - Camera 2.5D Quarter-View (AVATARA_QUARTER), ciclo de 3 modos e raycast tela->chao
 * - Click-to-Move, Target Lock em monstros e Click-to-Interact em veios/baus
 * - Pool fixo livre de alocacoes CombatVfxManager e aneis magicos 3D
 * - Calculo de Poder de Combate (CP), Tracker de Missao Ativa e botoes rapidos da HUD
 */
class AvataraGameplayAndVfxTest {

    @Test
    void shouldCycleThreeAvataraCameraModesAndUnprojectScreenClickToGround() {
        OrbitalCamera cam = new OrbitalCamera();
        cam.snapToMode(OrbitalCamera.Mode.AVATARA_QUARTER);
        assertEquals(OrbitalCamera.Mode.AVATARA_QUARTER, cam.getMode());
        assertEquals(OrbitalCamera.AVATARA_PITCH_RAD, cam.getPitchRad(), 1e-4f);

        cam.setTarget(5.0f, 1.1f, -3.0f);
        cam.updateViewMatrix();
        cam.updateProjectionMatrix(1280f / 720f);

        float[] hitXZ = new float[2];
        assertTrue(cam.unprojectToGroundXZ(640f, 360f, 1280, 720, 0.0f, hitXZ));
        // Centro da tela aponta diretamente para a vizinhanca do heroi em (5, -3)
        assertEquals(5.0f, hitXZ[0], 2.5f);
        assertEquals(-3.0f, hitXZ[1], 2.5f);

        // Ciclo completo dos 3 modos de camera: AVATARA_QUARTER -> FREE_ORBITAL -> TOP_DOWN_ARCADE -> AVATARA_QUARTER
        assertEquals(OrbitalCamera.Mode.FREE_ORBITAL, cam.cycleAvataraModes());
        assertEquals(OrbitalCamera.Mode.TOP_DOWN_ARCADE, cam.cycleAvataraModes());
        assertEquals(OrbitalCamera.Mode.AVATARA_QUARTER, cam.cycleAvataraModes());
    }

    @Test
    void shouldSupportClickToMoveTargetLockOnMonsterAndWasdCancellation() {
        ClientWorldState world = new ClientWorldState();
        UUID playerId = UUID.randomUUID();
        UUID goblinId = UUID.randomUUID();
        UUID closeGoblinId = UUID.randomUUID();

        world.setLocalPlayerName("Grid");
        world.applyPacket(new Packet.LoginSuccess(playerId, 0f, 0f, 0f, 0f, 1L));
        world.applyPacket(new Packet.EntitySpawn(goblinId, EntityType.MONSTER, "Goblin", 8f, 0f, -6f, 0f, EntityState.ACTIVE));
        world.applyPacket(new Packet.EntityVitals(goblinId, 120, 120));
        world.applyPacket(new Packet.EntitySpawn(closeGoblinId, EntityType.MONSTER, "Goblin Perto", 1.6f, 0f, 0.5f, 0f, EntityState.ACTIVE));
        world.applyPacket(new Packet.EntityVitals(closeGoblinId, 120, 120));

        AvataraInteractionController ctrl = new AvataraInteractionController();
        HudState hud = new HudState();

        // 1. Clique em terreno livre inicia Click-to-Move
        ctrl.handleWorldClick(world, 4.0f, 5.0f);
        assertTrue(ctrl.hasMoveDestination());
        assertNull(ctrl.selectedTargetId());
        Packet.MoveRequest moveReq = ctrl.computeClickMoveRequest(world);
        assertNotNull(moveReq);
        assertTrue(moveReq.targetX() > 0.0f && moveReq.targetZ() > 0.0f);

        // 2. Clique proximo ao Goblin distante trava Target Lock e inicia perseguicao de combate
        ctrl.handleWorldClick(world, 7.6f, -5.8f);
        assertFalse(ctrl.hasMoveDestination());
        assertEquals(goblinId, ctrl.selectedTargetId());
        assertNotNull(ctrl.computeClickMoveRequest(world));
        assertNull(ctrl.computeClickAttackRequest(world, hud), "Ainda longe demais para atacar");

        // 3. Clique no Goblin ja dentro do alcance melee dispara AttackRequest no alvo selecionado!
        ctrl.handleWorldClick(world, 1.5f, 0.4f);
        assertEquals(closeGoblinId, ctrl.selectedTargetId());
        Packet.AttackRequest atk = ctrl.computeClickAttackRequest(world, hud);
        assertNotNull(atk);
        assertEquals(closeGoblinId, atk.targetEntityId());

        // 4. Movimento manual WASD cancela o auto-approach mantendo o Target Lock
        ctrl.cancelClickMovement();
        assertNull(ctrl.computeClickMoveRequest(world));
        assertEquals(closeGoblinId, ctrl.selectedTargetId());
    }

    @Test
    void shouldManageVfxPoolMagicRingsCombatPowerAndQuickHudButtons() {
        CombatVfxManager vfx = new CombatVfxManager();
        assertEquals(0, vfx.activeCount());

        vfx.spawn(CombatVfxManager.VfxStyle.ARCANE_BURST, 2f, 0f, -3f, 0.5f, 2.0f, 0.5f, 4.0f);
        vfx.spawn(CombatVfxManager.VfxStyle.EMERALD_HEAL, 0f, 0f, 0f, 0.4f, 1.5f, 0.6f, 3.0f);
        assertEquals(2, vfx.activeCount());

        vfx.update(0.25f);
        assertTrue(vfx.slotAt(0).currentScale() > 0.5f);
        vfx.update(0.50f);
        assertEquals(0, vfx.activeCount(), "Slots VFX expirados devem ser reciclados sem alocacoes");

        MeshData ring = StylizedModels.createMagicRingMesh(0.7f, 0.9f, 0.03f, 1.0f, 0.8f, 0.2f, true);
        assertTrue(ring.vertexCount() > 100);

        Packet.PlayerProgression prog = new Packet.PlayerProgression(
                3, 8, 2, 14, 15, 2, 42, List.of((short) 0, (short) 3)
        );
        int cp = HudState.computeCombatPower(prog, "FERREIRO LENDARIO", 290);
        assertTrue(cp > 1500, "Poder de Combate (CP) deve refletir nivel, refino, skills e classe Lendaria");

        String[] quest = HudState.computeActiveQuestLines(null, "APRENDIZ");
        assertEquals(2, quest.length);
        assertTrue(quest[0].contains("AVATAR"));

        HudModalManager modal = new HudModalManager();
        assertEquals(5, modal.buildButtons(1280, 720).size());
        assertEquals("LOCAL:AUTO", modal.handleClick(30f, 225f, 1280, 720));
        assertEquals("LOCAL:CAM", modal.handleClick(180f, 225f, 1280, 720));
        assertTrue(modal.isPointOverUi(30f, 195f, 1280, 720));
        assertFalse(modal.isPointOverUi(640f, 360f, 1280, 720));
    }
}
