# Quadro da Sprint - mmo-java

## Sprint Ativa
- **Sprint:** Sprint 4 - Visual Estilizado (Avatara/Arcade) & Camera Dupla (Top-Down / Livre) — **CONCLUIDA E APROVADA**
- **Objetivo:** Evoluir a camada visual do `mmo-client` para estetica 3D estilizada leve (cel-shading toon, terreno de campo iniciante, sombras de contato, modelos compostos de Heroi/Goblin/NPC/Ruinas e animacao procedural de caminhada) com alternancia suave de camera (`FREE_ORBITAL` <-> `TOP_DOWN_ARCADE` na tecla `V`), mantendo 100% intactos o protocolo `mmo-shared` e a autoridade do `mmo-server`.
- **Modo de execucao:** Por portoes tecnicos (Gate 1: Plano Tech Lead; Gate 2: Implementacao Visual `mmo-client`; Gate 3: Validacao QA headless).

## Fila de Tarefas e Handoffs (Sprint 4)

| ID | Tarefa | Skill Dona | Status | Depende de | Proxima Skill |
| :--- | :--- | :--- | :--- | :--- | :--- |
| S4-T01 | Definir corte MVP da Sprint 4 (100% visual em `mmo-client`, zero mudanca de contrato) | `mmo-tech-lead` | CONCLUIDO | Sprint 3 | `mmo-client-engine` |
| S4-T02 | Implementar camera dupla (`V`), shader cel-shading toon, modelos estilizados (Heroi/Goblin/Terreno/Sombras) e animacao procedural em `mmo-client` | `mmo-client-engine` | CONCLUIDO | S4-T01 | `mmo-qa-security` |
| S4-T03 | Validar camera dupla, geometria/normais das malhas estilizadas e testes headless JUnit 5 + parecer em `qa-report.md` | `mmo-qa-security` | CONCLUIDO | S4-T02 | `mmo-tech-lead` |

## Historico de Sprints Concluidas
- **[Sprint 1 & 2]** Monorepo Gradle, `mmo-shared` inicial e `mmo-client` OpenGL 3.3 com camera orbital concluidos.
- **[Sprint 3 - APROVADA]** Servidor autoritativo Netty 20 ticks/s (`mmo-server`), contratos binarios completos com `UUID`/`EntityType`/`EntityState` (`mmo-shared`), ficha e spawn do Goblin (`docs/design/goblin.md`, `data/entities.json`), sincronizacao TCP + interpolacao visual (`mmo-client`) e auditoria adversarial `mmo-qa-security` (69/69 testes verdes, commit `47da96d`).
- **[Sprint 4 - APROVADA]** Visual 3D estilizado leve (Avatara/Arcade) em `mmo-client`: shader Cel-Shading Toon com rim-light e neblina de horizonte, terreno de planicie iniciante, modelos compostos (Heroi com espada/escudo/capa, Goblin com orelhas pontudas/olhos amarelos/clava, NPC, pilares de ruina), sombras de contato, animacao procedural de caminhada e alternancia suave de camera (`FREE_ORBITAL` <-> `TOP_DOWN_ARCADE` na tecla `V`). 74/74 testes verdes.

## Log de Passagem de Bastao (Handoffs)
- **[Handoff S4-T01 -> mmo-client-engine]** `mmo-tech-lead` definiu o escopo da Sprint 4 como puramente visual em `mmo-client` (zero alteracao em `mmo-shared` ou `mmo-server`).
- **[Handoff S4-T02 -> mmo-qa-security]** `mmo-client-engine` implementou `OrbitalCamera.Mode` (`FREE_ORBITAL`/`TOP_DOWN_ARCADE` na tecla `V` em `EngineWindow`), normais em `MeshData`/`Mesh`, `ShaderProgram.createStylizedToonShader()`, `StylizedModels` (terreno, Heroi local/remoto, Goblin, NPC, ruinas, sombra circular), animacao procedural em `VisualEntity` e integracao sem alocacoes por frame em `MmoClientMain`.
- **[Handoff S4-T03 -> Sprint 4 APROVADA]** `mmo-qa-security` adicionou `StylizedVisualsTest` (5 testes headless de camera dupla, normais unitarias/escalas e bobbing procedural), validou `gradle test --rerun-tasks` com **74/74 testes verdes** (0 falhas) e emitiu parecer **APROVADA** em `docs/squad/qa-report.md`. Bastao devolvido ao `mmo-tech-lead` para validacao visual do usuario e planejamento da Sprint 5 (Combate MVP + ideias de Equipamentos e Habilidades).
