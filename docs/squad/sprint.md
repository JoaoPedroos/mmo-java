# Quadro da Sprint - mmo-java

## Sprint Ativa
- **Sprint:** Sprint 3 - Servidor Autoritativo Netty & Sincronizacao de Entidades
- **Objetivo:** Subir servidor autoritativo em Netty com loop fixo de 20 ticks/s no modulo `mmo-server`, sincronizando movimentacao autoritativa de multiplos jogadores e 1 mob Goblin patrulhando com IA basica, conectando com o cliente LWJGL 3 (`mmo-client`).
- **Modo de execucao:** Por portoes tecnicos (Gate 1: Contratos e Protocolo; Gate 2: Design do Mob; Gate 3: Servidor Netty; Gate 4: Cliente e Sincronizacao; Gate 5: QA e Anti-Exploits).

## Fila de Tarefas e Handoffs

| ID | Tarefa | Skill Dona | Status | Depende de | Proxima Skill |
| :--- | :--- | :--- | :--- | :--- | :--- |
| T-01 | Especificar contratos de rede, enums e pacotes em `mmo-shared` | `mmo-tech-lead` | CONCLUIDO | - | `mmo-game-designer` |
| T-02 | Definir ficha, velocidade, raio de patrulha e spawn do Goblin em `data/entities.json` | `mmo-game-designer` | CONCLUIDO | T-01 | `mmo-server-engineer` |
| T-03 | Implementar loop 20 ticks/s, sessao Netty, patrulha autoritativa e broadcast no `mmo-server` | `mmo-server-engineer` | CONCLUIDO | T-01, T-02 | `mmo-client-engine` |
| T-04 | Conectar `mmo-client` via TCP ao servidor, tratar spawns, inputs e interpolacao visual | `mmo-client-engine` | CONCLUIDO | T-01, T-03 | `mmo-qa-security` |
| T-05 | Testes de integracao, anti-speedhack, rejeicao de NaN/crash e auditoria de seguranca | `mmo-qa-security` | CONCLUIDO | T-03, T-04 | `mmo-tech-lead` |

## Log de Passagem de Bastao (Handoffs)
- **[Sprint 1 & 2]** Monorepo Gradle, `mmo-shared` inicial e `mmo-client` OpenGL 3.3 com camera orbital concluidos.
- **[Handoff T-01 -> Aprovacao do Usuario]** `mmo-tech-lead` concluiu Gate 1 (T-01): contratos de rede em `docs/squad/contratos.md`, enums `EntityType` e `EntityState`, pacotes `LOGIN_SUCCESS`, `ENTITY_SPAWN`, `ENTITY_DESPAWN` e `ENTITY_POSITION` com `UUID` em `mmo-shared`, alem da suite JUnit 5 expandida (`EntityModelTest` e `PacketCodecTest`: 34 testes em `mmo-shared`, 39 testes totais no monorepo) validada 100% verde via Gradle. Aguardando aprovacao do usuario para liberar a proxima skill da fila: `mmo-game-designer` (T-02).
- **[Handoff T-02 -> Aprovacao do Usuario]** `mmo-game-designer` concluiu Gate 2 (T-02): especificou a ficha tecnica e maquina de estados do Goblin (`goblin_scout`, nivel 2, HP 120, patrulha 3.2 u/s, chase 4.8 u/s, spawn `(10, 0, -10)`, patrol 6.0 u, aggro 6.0 u, leash 16.0 u, respawn 20 s, `sealable: false`) em `docs/design/goblin.md` e salvou os dados estruturados validos em `data/entities.json` (sem exigir alteracao de contrato em `mmo-shared`). Aguardando aprovacao do usuario no Gate 2 para liberar a proxima skill da fila: `mmo-server-engineer` (T-03).
- **[Handoff T-03 -> Aprovacao do Usuario]** `mmo-server-engineer` concluiu Gate 3 (T-03): habilitou `mmo-server` em `settings.gradle` e implementou `WorldConfig`/`WorldConfigLoader` (`data/entities.json`), `GameWorld` + `GameLoop` (20 ticks/s fixos, fila thread-safe `ConcurrentLinkedQueue`, movimentacao autoritativa anti-speedhack/anti-flood/anti-fly, bloqueio de entidades `SEALED`/`BANNED`, IA completa do Goblin `IDLE/PATROL/CHASE/ATTACK/RETURN/DEAD`), transporte Netty (`MmoNettyServer`, `ClientSessionHandler`, `PacketDecoder`, `PacketEncoder`, `NettySessionSender`), `MmoServerMain` (porta padrao `7777`) e testes JUnit 5 (`WorldConfigLoaderTest`, `GameWorldTest`, `MmoNettyServerTest`) validados 100% verdes via Gradle. Aguardando aprovacao do usuario no Gate 3 para liberar a proxima skill da fila: `mmo-client-engine` (T-04).
- **[Handoff T-04 -> Aprovacao do Usuario]** `mmo-client-engine` concluiu Gate 4 (T-04): implementou cliente TCP nao-bloqueante (`MmoTcpClient`), estado visual desacoplado de OpenGL com interpolacao exponencial e menor angulo de yaw (`VisualEntity`, `ClientWorldState`), integracao em `MmoClientMain` (handshake automatico, envio de `MOVE_REQUEST` a 20 Hz sem autoridade local, renderizacao sem alocacoes por frame para jogador local, remotos e Goblin verde) e testes headless JUnit 5 (`ClientWorldStateTest`, `MmoTcpClientTest`) 100% verdes via Gradle. Aguardando aprovacao do usuario no Gate 4 para liberar a proxima skill da fila: `mmo-qa-security` (T-05).
- **[Handoff T-05 -> Sprint 3 APROVADA]** `mmo-qa-security` concluiu Gate 5 (T-05): adicionou suites adversariais deterministicas `ServerSecurityAdversarialTest` (12 testes com Netty `EmbeddedChannel`) e `ClientSecurityAdversarialTest` (4 testes headless), executou `gradle test --rerun-tasks` com **69/69 testes verdes** (0 falhas, 0 bugs criticos/altos) e registrou o parecer **APROVADA** em `docs/squad/qa-report.md`. Bastao devolvido ao `mmo-tech-lead` para fechamento da Sprint 3 e planejamento da proxima sprint.
