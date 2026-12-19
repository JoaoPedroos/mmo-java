# Quadro da Sprint - mmo-java

## Sprint Ativa
- **Sprint:** Sprint 6 - Economia Viva MVP (Mineracao de Aco Sombrio, Despertar de Skills por Sorte & Refino no Ferreiro) — **CONCLUIDA E APROVADA**
- **Objetivo:** Implementar o primeiro ciclo completo da visao do jogo (`docs/design/game-vision.md`): minerar Veios de Aco Sombrio no mapa subindo Maestria de Mineracao, despertar skills unicas por sorte (Comum -> Mitica em `data/skills.json`) ao abater Goblins, usar skills despertadas nas teclas `2..6` e refinar a arma no NPC Ferreiro na cidade (com aumento real de dano e risco de quebra em niveis altos).
- **Modo de execucao:** Por portoes tecnicos (S6-T01 Design -> S6-T02 Contratos -> S6-T03 Servidor -> S6-T04 Cliente -> S6-T05 QA).

## Fila de Tarefas e Handoffs (Sprint 6)

| ID | Tarefa | Skill Dona | Status | Depende de | Proxima Skill |
| :--- | :--- | :--- | :--- | :--- | :--- |
| S6-T01 | Registrar visao de jogo (`docs/design/game-vision.md`), catalogo de skills (`data/skills.json`) e economia/Ferreiro/Veios (`data/entities.json`) | `mmo-game-designer` | CONCLUIDO | Sprint 5 | `mmo-tech-lead` |
| S6-T02 | Adicionar `EntityType.RESOURCE_NODE (0x04)`, `0x23 INTERACT_REQUEST` e `0x24 PLAYER_PROGRESSION` em `docs/squad/contratos.md` e `mmo-shared` | `mmo-tech-lead` | CONCLUIDO | S6-T01 | `mmo-server-engineer` |
| S6-T03 | Implementar mineracao, despertar de skills por sorte, maestrias por acao e refino/quebra no Ferreiro no `mmo-server` | `mmo-server-engineer` | CONCLUIDO | S6-T01, S6-T02 | `mmo-client-engine` |
| S6-T04 | Renderizar Veios de Aco Sombrio e Ferreiro, adicionar tecla `E` (interagir), teclas `2..6` (skills despertadas) e HUD de status no titulo em `mmo-client` | `mmo-client-engine` | CONCLUIDO | S6-T02, S6-T03 | `mmo-qa-security` |
| S6-T05 | Testes adversariais anti-skill-hack, anti-flood/reach em mineracao/refino, bloqueio `SEALED` e parecer em `docs/squad/qa-report.md` | `mmo-qa-security` | CONCLUIDO | S6-T03, S6-T04 | `mmo-tech-lead` |

## Historico de Sprints Concluidas
- **[Sprint 1 & 2]** Monorepo Gradle, `mmo-shared` inicial e `mmo-client` OpenGL 3.3 com camera orbital concluidos.
- **[Sprint 3 - APROVADA]** Servidor autoritativo Netty 20 ticks/s (`mmo-server`), contratos binarios (`mmo-shared`), ficha/spawn do Goblin, sincronizacao TCP (`mmo-client`) e QA (69/69 testes, commit `47da96d`).
- **[Sprint 4 - APROVADA]** Visual 3D estilizado leve (Avatara/Arcade) + camera dupla `FREE_ORBITAL` / `TOP_DOWN_ARCADE` (`V`, yaw e pitch com limites) + `gradle-wrapper.jar` no Gradle 9.9.3 (74/74 testes, commits `4f6f80d`..`b3acde0`).
- **[Sprint 5 - APROVADA]** Combate 100% autoritativo MVP (`ATTACK_REQUEST`, `ENTITY_VITALS`, `COMBAT_HIT`), barras de HP 3D, morte/respawn do Goblin (20s) e auditoria anti-cheat (82/82 testes, commit `b5ba6ae`).
- **[Sprint 6 - APROVADA]** Visao oficial do jogo (`docs/design/game-vision.md`), Veios de Aco Sombrio mineraveis (`E`), Maestria de Mineracao/Combate por acao, Despertar de Skills unicas por sorte (`data/skills.json`, teclas `2..6`, incluindo skill Mitica *Ira do Ferreiro Lendario*), Refino de arma no NPC Ferreiro na cidade (com falha/regressao/quebra) e auditoria QA (87/87 testes verdes no Gradle 9.9.3).

## Log de Passagem de Bastao (Handoffs)
- **[Handoff S6-T01 -> mmo-tech-lead]** `mmo-game-designer` documentou a visao de longo prazo em `docs/design/game-vision.md`, criou `data/skills.json` (6 skills de `COMMON` a `MYTHIC`) e atualizou `data/entities.json` (Ferreiro em `(-4,-4)`, 2 Veios de Aco Sombrio e tabela de economia).
- **[Handoff S6-T02 -> mmo-server-engineer]** `mmo-tech-lead` adicionou `EntityType.RESOURCE_NODE`, `0x23 INTERACT_REQUEST` e `0x24 PLAYER_PROGRESSION` em `mmo-shared` + `docs/squad/contratos.md`.
- **[Handoff S6-T03 -> mmo-client-engine]** `mmo-server-engineer` implementou `SkillCatalog`/`SkillCatalogLoader`, `WorldObjectEntity`, mineracao, despertar de skills, maestrias e refino/quebra em `GameWorld` + `PlayerEntity`.
- **[Handoff S6-T04 -> mmo-qa-security]** `mmo-client-engine` implementou `StylizedModels.createOreVeinMesh()`, controles `E` (minerar/refinar) e `2..6` (skills despertadas) e status ao vivo no titulo da janela.
- **[Handoff S6-T05 -> Sprint 6 APROVADA]** `mmo-qa-security` adicionou testes adversariais (skill trancada, reach/flood em mineracao, refino sem minerio, `SEALED`, spoofing de `PLAYER_PROGRESSION`), validou **87/87 testes verdes** via `./gradlew test --rerun-tasks` e aprovou a Sprint 6 em `docs/squad/qa-report.md`.
