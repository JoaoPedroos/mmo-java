# Relatorio de QA e Seguranca - mmo-java

Dono exclusivo de alteracao: `mmo-qa-security`.

## Status Atual do Build
- **Ultimo comando executado:** `./gradlew test --rerun-tasks` (Gradle 9.9.3, Java 21) — **BUILD SUCCESSFUL**
- **Cobertura de testes automatizados:** **82/82 testes passando** (0 falhas, 0 erros, 0 ignorados):
  - `mmo-shared`: 36 testes (`EntityModelTest`: 4, `PacketCodecTest`: 32)
  - `mmo-server`: 25 testes (`WorldConfigLoaderTest`: 1, `GameWorldTest`: 8, `MmoNettyServerTest`: 1, `ServerSecurityAdversarialTest`: 15)
  - `mmo-client`: 21 testes (`CameraAndMeshTest`: 5, `StylizedVisualsTest`: 5, `ClientWorldStateTest`: 5, `MmoTcpClientTest`: 2, `ClientSecurityAdversarialTest`: 4)
- **Parecer da Sprint 5:** **APROVADA** (zero bugs criticos ou altos abertos; combate 100% autoritativo validado contra exploits)

## Matriz Adversarial Validada na Sprint 5 (Combate MVP)

| Vetor de Ataque / Invariante | Modulo | Evidencia Automatizada | Resultado |
| :--- | :--- | :--- | :--- |
| Contrato binario `0x20 ATTACK_REQUEST`, `0x21 ENTITY_VITALS`, `0x22 COMBAT_HIT` (Big-Endian, limites, negativos, truncamento, trailing bytes) | `mmo-shared` | `PacketCodecTest` | PASSOU |
| `ATTACK_REQUEST` antes de `HANDSHAKE` e spoofing de `ENTITY_VITALS`/`COMBAT_HIT` pelo cliente | `mmo-server` | `ServerSecurityAdversarialTest` (`EmbeddedChannel`) | PASSOU |
| Anti-reach hack (atacar Goblin fora de `attackRange = 2.6 u`) e `skillId` nao suportado (`skillId != 0`) | `mmo-server` | `ServerSecurityAdversarialTest` | PASSOU |
| Anti-attack-speed hack / flood (50 `ATTACK_REQUEST` no mesmo tick aplica apenas 1 golpe; cooldown 14 ticks bloqueia golpes seguintes) | `mmo-server` | `ServerSecurityAdversarialTest`, `GameWorldTest` | PASSOU |
| Bloqueio de PvP na zona inicial e bloqueio total de combate para entidades `SEALED` ou `BANNED` | `mmo-server` | `ServerSecurityAdversarialTest` | PASSOU |
| Ciclo completo: 5 golpes matam Goblin -> `ENTITY_DESPAWN` -> respawn em 20 s; Goblin mata Heroi -> respawn imediato em `(0,0,0)` com HP `200/200` | `mmo-server` | `GameWorldTest` | PASSOU |
| Recebimento de `ENTITY_VITALS` e `COMBAT_HIT`, ratio da barra de HP 3D, animacao de ataque/impacto e selecao de monstro proximo | `mmo-client` | `ClientWorldStateTest` | PASSOU |
| Regressao completa Sprints 3 e 4 (anti-speedhack, anti-fly, `NaN`, camera dupla `V`, malhas estilizadas) | Todos | 74 testes anteriores intactos | PASSOU |

## Bugs e Vulnerabilidades Abertas

| ID | Severidade | Modulo | Descricao / Reproducao | Skill Responsavel | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| - | - | - | Nenhum bug critico, alto ou medio aberto nas Sprints 3, 4 e 5. | - | - |

## Observacoes Preventivas para Sprints Futuras (Sem Bloqueio)
- **Rate limiting por IP / conexao (Sprint 6+):** Adicionar contador de taxa por segundo no `ClientSessionHandler` para desconectar floods abusivos de pacotes.
- **Equipamentos, Habilidades (`skillId > 0`) e Inventario com `UUID` (Sprint 6+):** Toda skill nova e modificador de equipamento (ataque/defesa) devera ser calculado exclusivamente no `mmo-server` a partir de `data/*.json`.