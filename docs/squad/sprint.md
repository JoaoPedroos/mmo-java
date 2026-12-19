# Quadro da Sprint - mmo-java

## Sprint Ativa
- **Sprint:** Sprint 5 - Combate Autoritativo MVP, HP & Morte/Respawn do Goblin — **CONCLUIDA E APROVADA**
- **Objetivo:** Fechar o primeiro loop completo de combate autoritativo no `mmo-server` (ataque basico do Heroi e contra-ataque real do Goblin no estado `ATTACK`, validacao de alcance/cooldown no servidor, morte com `ENTITY_DESPAWN` e respawn automatico), sincronizando HP e feedback visual (barras de HP 3D + animacao de golpe/hit) no `mmo-client`.
- **Modo de execucao:** Por portoes tecnicos (Gate 1: Contratos `mmo-shared`; Gate 2: Balanceamento de Combate MVP; Gate 3: Combate Autoritativo `mmo-server`; Gate 4: Ataque/Barras HP/Feedback `mmo-client`; Gate 5: Auditoria QA Anti-Cheat).

## Fila de Tarefas e Handoffs (Sprint 5)

| ID | Tarefa | Skill Dona | Status | Depende de | Proxima Skill |
| :--- | :--- | :--- | :--- | :--- | :--- |
| S5-T01 | Especificar e implementar contratos binarios de combate (`ATTACK_REQUEST`, `ENTITY_VITALS`, `COMBAT_HIT`) em `mmo-shared` + testes JUnit 5 | `mmo-tech-lead` | CONCLUIDO | Sprint 4 | `mmo-game-designer` |
| S5-T02 | Definir parametros numericos do combate basico do Heroi (dano, alcance, cooldown, respawn) em `docs/design/combat-mvp.md` e `data/entities.json` | `mmo-game-designer` | CONCLUIDO | S5-T01 | `mmo-server-engineer` |
| S5-T03 | Implementar combate 100% autoritativo no `mmo-server` (cooldown/alcance, dano real do Goblin, morte/respawn e broadcast `ENTITY_VITALS`/`COMBAT_HIT`) | `mmo-server-engineer` | CONCLUIDO | S5-T01, S5-T02 | `mmo-client-engine` |
| S5-T04 | Implementar ataque no `mmo-client` (`Espaco`/`1`), barras de HP 3D sobre entidades e animacao visual de golpe/dano | `mmo-client-engine` | CONCLUIDO | S5-T01, S5-T03 | `mmo-qa-security` |
| S5-T05 | Testes adversariais anti-reach hack, anti-cooldown hack, combate `SEALED`/`BANNED` e parecer formal em `docs/squad/qa-report.md` | `mmo-qa-security` | CONCLUIDO | S5-T03, S5-T04 | `mmo-tech-lead` |

## Historico de Sprints Concluidas
- **[Sprint 1 & 2]** Monorepo Gradle, `mmo-shared` inicial e `mmo-client` OpenGL 3.3 com camera orbital concluidos.
- **[Sprint 3 - APROVADA]** Servidor autoritativo Netty 20 ticks/s (`mmo-server`), contratos binarios completos (`mmo-shared`), ficha/spawn do Goblin (`data/entities.json`), sincronizacao TCP (`mmo-client`) e auditoria QA (69/69 testes verdes, commit `47da96d`).
- **[Sprint 4 - APROVADA]** Visual 3D estilizado leve (Avatara/Arcade) + camera dupla `FREE_ORBITAL` / `TOP_DOWN_ARCADE` (tecla `V`, rotacao lateral e vertical com limites) + fix do `gradle-wrapper.jar` no Gradle 9.9.3 (74/74 testes verdes, commits `4f6f80d`..`b3acde0`).
- **[Sprint 5 - APROVADA]** Combate 100% autoritativo MVP (`0x20 ATTACK_REQUEST`, `0x21 ENTITY_VITALS`, `0x22 COMBAT_HIT`), dano/cooldown/alcance validados no servidor, morte/respawn do Goblin (20s) e respawn do Heroi em `(0,0,0)`, ataque por `Espaco`/`1`, barras de HP 3D e animacao visual de golpe/impacto no `mmo-client`, auditoria anti-cheat completa (82/82 testes verdes no Gradle 9.9.3).

## Log de Passagem de Bastao (Handoffs)
- **[Handoff S5-T01 -> mmo-game-designer]** `mmo-tech-lead` fechou contratos `0x20 ATTACK_REQUEST`, `0x21 ENTITY_VITALS` e `0x22 COMBAT_HIT` em `mmo-shared` + `docs/squad/contratos.md`.
- **[Handoff S5-T02 -> mmo-server-engineer]** `mmo-game-designer` definiu combate MVP em `docs/design/combat-mvp.md` e `data/entities.json` (`attackRange = 2.6`, `attackDamage = 25`, `attackCooldownMs = 700`).
- **[Handoff S5-T03 -> mmo-client-engine]** `mmo-server-engineer` implementou combate autoritativo em `GameWorld`, `PlayerEntity`, `ServerCommand.Attack` e `ClientSessionHandler`, com morte/respawn de Goblin e Heroi e testes em `GameWorldTest`.
- **[Handoff S5-T04 -> mmo-qa-security]** `mmo-client-engine` implementou ataque via `Espaco`/`1`, barras de HP 3D em `StylizedModels`/`MmoClientMain` e animacoes de golpe/impacto em `VisualEntity`/`ClientWorldState`.
- **[Handoff S5-T05 -> Sprint 5 APROVADA]** `mmo-qa-security` adicionou testes adversariais de combate (anti-reach, anti-cooldown flood, spoofing `S->C`, PvP bloqueado, `SEALED`/`BANNED`), validou **82/82 testes verdes** via `./gradlew test --rerun-tasks` e aprovou a Sprint 5 em `docs/squad/qa-report.md`. Pronto para planejar Sprint 6 (Equipamentos, Habilidades e Drops/Inventario).
