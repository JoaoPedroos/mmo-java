# Relatorio de QA e Seguranca - mmo-java

Dono exclusivo de alteracao: `mmo-qa-security`.

## Status Atual do Build
- **Ultimo comando executado:** `./gradlew test --rerun-tasks` (Gradle 9.9.3, Java 21) — **BUILD SUCCESSFUL**
- **Cobertura de testes automatizados:** **111/111 testes passando** (0 falhas, 0 erros, 0 ignorados):
  - `mmo-shared`: 37 testes (`EntityModelTest`: 4, `PacketCodecTest`: 33)
  - `mmo-server`: 35 testes (`WorldConfigLoaderTest`: 1, `GameWorldTest`: 11, `ClassForgeAndMarketTest`: 3, `PlayerPersistenceAndRegenTest`: 3, `MmoNettyServerTest`: 1, `ServerSecurityAdversarialTest`: 16)
  - `mmo-client`: 39 testes (`CameraAndMeshTest`: 5, `GlbModelLoaderTest`: 4, `StylizedVisualsTest`: 5, `AutoCombatAndHudTest`: 8, `HudModalManagerTest`: 2, `AvataraGameplayAndVfxTest`: 3, `ClientWorldStateTest`: 6, `MmoTcpClientTest`: 2, `ClientSecurityAdversarialTest`: 4)
- **Parecer da Sprint 12 (Edicao AVATARA — Overhaul 3D Esculpido, Camera 2.5D Quarter-View, Click-to-Move, VFX & UI Dark-Gold):** **APROVADA** (zero bugs criticos ou altos abertos)

## Matriz Validada na Sprint 12 (Edicao AVATARA Completa)

| Vetor / Invariante | Modulo | Evidencia Automatizada | Resultado |
| :--- | :--- | :--- | :--- |
| Mapa Medieval 3D Esculpido v2 (`/assets/maps/medieval_map.glb`, 122.938 triangulos esculpidos CC0 KayKit + Dungeon, apenas 3 draw calls por atlas + terreno 2048x2048 com AO assado) | `mmo-client` | `GlbModelLoaderTest` | PASSOU |
| 5 Avatares 3D Esculpidos por Classe (`hero_adventurer.glb`, `hero_knight.glb`, `hero_arcanist.glb`, `hero_blacksmith.glb`, `hero_legendary.glb`) + Bau Dourado (`boss_chest_gold.glb`) com troca visual ao vivo | `mmo-client` | `GlbModelLoaderTest` | PASSOU |
| Nova Classe `ARCANISTA` (`+28% Dano`, `+15 HP Max`, requisito Combate Nv.2 ou 1 Skill Despertada) integrada no servidor e no modal `[C] AVATAR` | `mmo-server` / `mmo-client` | `ClassForgeAndMarketTest`, `HudModalManagerTest` | PASSOU |
| Camera tripla estilo AVATARA (`AVATARA_QUARTER` 2.5D isometrica 40 graus/FOV 38, `FREE_ORBITAL`, `TOP_DOWN_ARCADE`), raycast tela->chao, Click-to-Move, Target Lock e Click-to-Interact | `mmo-client` | `AvataraGameplayAndVfxTest`, `StylizedVisualsTest` | PASSOU |
| Pool fixo zero-alocacao `CombatVfxManager` (ondas 3D de skill, impacto, cura e ascensao de Avatar) + HUD Dark-Gold com Poder de Combate (`CP`), Nametags 3D->2D e Tracker de Missao Ativa | `mmo-client` | `AvataraGameplayAndVfxTest` | PASSOU |
| Regressao completa Sprints 3 a 11.5 | Todos | 107 testes anteriores intactos | PASSOU |

## Bugs e Vulnerabilidades Abertas

| ID | Severidade | Modulo | Descricao / Reproducao | Skill Responsavel | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| - | - | - | Nenhum bug critico, alto ou medio aberto nas Sprints 3 a 12. | - | - |

## Observacoes Preventivas para Sprints Futuras (Sem Bloqueio)
- **Mapa Medieval `.glb` do Blender:** Assim que o usuario disponibilizar o arquivo `.glb` do mapa, otimizar via `gltf-transform` + `meshoptimizer` e salvar em `mmo-client/src/main/resources/assets/maps/medieval_map.glb` (ja plugado automaticamente em `MmoClientMain`).
- **Animacoes Skeletal `.glb` (Mixamo) & Novos Modelos 3D:** Estender `GlbModelLoader` com `JOINTS_0`/`WEIGHTS_0` para animar Heroi, Ferreiro e Bosses.
- **Modulo `mmo-web3` (Seal/Unseal):** Integrar contrato inteligente ERC-721 assincrono fora do tick usando `PlayerEntity.entityId()`, `ForgedWeapon.itemId()` e `EntityState.SEALED`.