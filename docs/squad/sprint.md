# Quadro da Sprint - mmo-java

## Sprint Ativa
- **Sprint:** Sprint 7 - HUD In-Game de MMORPG & Combate Automatico (`B`) — **CONCLUIDA / APROVADA**
- **Objetivo:** Elevar a experiencia visual e jogavel do `mmo-client` com HUD completa desenhada na tela em OpenGL 3.3 (`lwjgl-stb` + paineis estilizados: card de status com barra de HP, Aco Sombrio e Maestrias, barra de alvo/interacao contextual, hotbar de skills `1..6` com raridade e cooldown, log de combate/despertar na tela e banner de alerta de Despertar) e modo de **Combate Automatico (`B`)** 100% sujeito a validacao autoritativa do `mmo-server`.
- **Modo de execucao:** Por portoes tecnicos (S7-T01 Plano & Gradle -> S7-T02 HUD + Auto-Combate `mmo-client` -> S7-T03 QA Headless).

## Fila de Tarefas e Handoffs (Sprint 7)

| ID | Tarefa | Skill Dona | Status | Depende de | Proxima Skill |
| :--- | :--- | :--- | :--- | :--- | :--- |
| S7-T01 | Definir corte MVP da Sprint 7 (100% `mmo-client`, zero alteracao de protocolo) e adicionar `lwjgl-stb` com nativos | `mmo-tech-lead` | CONCLUIDO | Sprint 6 | `mmo-client-engine` |
| S7-T02 | Implementar `HudState`, `AutoCombatController` (`B`), `HudRenderer` OpenGL 3.3 (`STBEasyFont`) e integracao sem alocacoes em `MmoClientMain` | `mmo-client-engine` | CONCLUIDO | S7-T01 | `mmo-qa-security` |
| S7-T03 | Testes JUnit 5 headless de Auto-Combate, rotacao de skills, cancelamento manual WASD e `HudState` + parecer em `docs/squad/qa-report.md` | `mmo-qa-security` | CONCLUIDO | S7-T02 | `mmo-tech-lead` |

## Historico de Sprints Concluidas
- **[Sprint 1 & 2]** Monorepo Gradle, `mmo-shared` inicial e `mmo-client` OpenGL 3.3 com camera orbital concluidos.
- **[Sprint 3 - APROVADA]** Servidor autoritativo Netty 20 ticks/s (`mmo-server`), contratos binarios (`mmo-shared`), Goblin, sincronizacao TCP (`mmo-client`) e QA (69/69 testes, commit `47da96d`).
- **[Sprint 4 - APROVADA]** Visual 3D estilizado (Avatara/Arcade) + camera dupla `V` + `gradle-wrapper.jar` no Gradle 9.9.3 (74/74 testes, commits `4f6f80d`..`b3acde0`).
- **[Sprint 5 - APROVADA]** Combate 100% autoritativo MVP, barras de HP 3D, morte/respawn do Goblin (20s) e QA anti-cheat (82/82 testes, commit `b5ba6ae`).
- **[Sprint 6 - APROVADA]** Visao oficial (`docs/design/game-vision.md`), mineracao de Aco Sombrio (`E`), maestrias por acao, despertar de skills por sorte (`2..6`), refino com quebra no Ferreiro e QA (87/87 testes, commit `9ff625f`).
- **[Sprint 7 - APROVADA]** HUD 2D in-game em OpenGL 3.3 (`lwjgl-stb`), hotbar `1..6` com raridade/cooldowns, log/banner de Despertar e Combate Automatico (`B`) subordinado ao servidor (92/92 testes).

## Log de Passagem de Bastao (Handoffs)
- **[Handoff S7-T01 -> mmo-client-engine]** `mmo-tech-lead` definiu a Sprint 7 como 100% `mmo-client` (zero mudanca em `mmo-shared` ou `mmo-server`), usando `lwjgl-stb` oficial da BOM `3.3.4` (com nativos multiplataforma) para renderizacao de HUD 2D de alta legibilidade e `AutoCombatController` enviando apenas `MOVE_REQUEST`/`ATTACK_REQUEST` padrao.
- **[Handoff S7-T02 -> mmo-qa-security]** `mmo-client-engine` concluiu `ClientSkillMeta`, `HudState`, `AutoCombatController`, `HudRenderer` (single draw call + `MemoryUtil.memFree`), tecla `B` em `EngineWindow` e integracao em `MmoClientMain`.
- **[Handoff S7-T03 -> mmo-tech-lead]** `mmo-qa-security` validou `AutoCombatAndHudTest` e a regressao completa (`92/92` testes verdes em `./gradlew test --rerun-tasks`), aprovando a Sprint 7 em `docs/squad/qa-report.md`.
