# Quadro da Sprint - mmo-java

## Sprint Ativa
- **Sprint:** Sprint 3 - Servidor Autoritativo Netty & Sincronizacao de Entidades
- **Objetivo:** Subir servidor autoritativo em Netty com loop fixo de 20 ticks/s no modulo `mmo-server`, sincronizando movimentacao autoritativa de multiplos jogadores e 1 mob Goblin patrulhando com IA basica, conectando com o cliente LWJGL 3 (`mmo-client`).
- **Modo de execucao:** Por portoes tecnicos (Gate 1: Contratos e Protocolo; Gate 2: Design do Mob; Gate 3: Servidor Netty; Gate 4: Cliente e Sincronizacao; Gate 5: QA e Anti-Exploits).

## Fila de Tarefas e Handoffs

| ID | Tarefa | Skill Dona | Status | Depende de | Proxima Skill |
| :--- | :--- | :--- | :--- | :--- | :--- |
| T-01 | Especificar contratos de rede, enums e pacotes em `mmo-shared` | `mmo-tech-lead` | CONCLUIDO | - | `mmo-game-designer` |
| T-02 | Definir ficha, velocidade, raio de patrulha e spawn do Goblin em `data/entities.json` | `mmo-game-designer` | PENDENTE | T-01 | `mmo-server-engineer` |
| T-03 | Implementar loop 20 ticks/s, sessao Netty, patrulha autoritativa e broadcast no `mmo-server` | `mmo-server-engineer` | PENDENTE | T-01, T-02 | `mmo-client-engine` |
| T-04 | Conectar `mmo-client` via TCP ao servidor, tratar spawns, inputs e interpolacao visual | `mmo-client-engine` | PENDENTE | T-01, T-03 | `mmo-qa-security` |
| T-05 | Testes de integracao, anti-speedhack, rejeicao de NaN/crash e auditoria de seguranca | `mmo-qa-security` | PENDENTE | T-03, T-04 | `mmo-tech-lead` |

## Log de Passagem de Bastao (Handoffs)
- **[Sprint 1 & 2]** Monorepo Gradle, `mmo-shared` inicial e `mmo-client` OpenGL 3.3 com camera orbital concluidos.
- **[Handoff T-01 -> Aprovacao do Usuario]** `mmo-tech-lead` concluiu os contratos de rede em `docs/squad/contratos.md`, adicionou os enums `EntityType` e `EntityState`, implementou os pacotes `LOGIN_SUCCESS`, `ENTITY_SPAWN`, `ENTITY_DESPAWN` e ajustou `ENTITY_POSITION` com `UUID` no `mmo-shared`. Aguardando aprovacao do usuario para liberar as etapas de implementacao (`mmo-game-designer` / `mmo-server-engineer`).
