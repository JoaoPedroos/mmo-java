# Relatorio de QA e Seguranca - mmo-java

Dono exclusivo de alteracao: `mmo-qa-security`.

## Status Atual do Build
- **Ultimo comando executado:** `./gradlew test --rerun-tasks` (Gradle 9.9.3, Java 21) — **BUILD SUCCESSFUL**
- **Cobertura de testes automatizados:** **104/104 testes passando** (0 falhas, 0 erros, 0 ignorados):
  - `mmo-shared`: 37 testes (`EntityModelTest`: 4, `PacketCodecTest`: 33)
  - `mmo-server`: 35 testes (`WorldConfigLoaderTest`: 1, `GameWorldTest`: 11, `ClassForgeAndMarketTest`: 3, `PlayerPersistenceAndRegenTest`: 3, `MmoNettyServerTest`: 1, `ServerSecurityAdversarialTest`: 16)
  - `mmo-client`: 32 testes (`CameraAndMeshTest`: 5, `GlbModelLoaderTest`: 2, `StylizedVisualsTest`: 5, `AutoCombatAndHudTest`: 8, `ClientWorldStateTest`: 6, `MmoTcpClientTest`: 2, `ClientSecurityAdversarialTest`: 4)
- **Parecer da Sprint 10:** **APROVADA** (zero bugs criticos ou altos abertos; Chat in-game `[Enter]`, Sistema de Classes evoluiveis estilo Overgeared com classe secreta `Ferreiro Lendario`, Forja de Armas com UUID global `sealable` e Mercado atomico entre jogadores anti-duplicacao validados)

## Matriz Validada na Sprint 10 (Chat `[Enter]`, Classes Overgeared, Forja & Mercado)

| Vetor / Invariante | Modulo | Evidencia Automatizada | Resultado |
| :--- | :--- | :--- | :--- |
| Evolucao de Classes (`APRENDIZ`, `GUERREIRO`, `MINERADOR`, `FERREIRO`, classe secreta `FERREIRO_LENDARIO`) aplicando bonus reais de Dano, HP Max, Mineracao e Refino + bloqueio de requisitos nao atendidos | `mmo-server` | `ClassForgeAndMarketTest` | PASSOU |
| Forja exclusiva de Ferreiro (`/forjar`, custo 8 Aco Sombrio): nao-ferreiro bloqueado, gera `ForgedWeapon` com `UUID` unico e `sealable=true`, raridades `COMUM`..`LENDARIA` | `mmo-server` | `ClassForgeAndMarketTest` | PASSOU |
| Mercado Atomico (`/vender`, `/mercado`, `/comprar`): anti-duplicacao (remove da mochila antes de listar), anti-self-buy, anti-saldo-insuficiente, transferencia atomica do mesmo `UUID` e credito ao vendedor (online ou offline) | `mmo-server` | `ClassForgeAndMarketTest` | PASSOU |
| Persistencia de Classe e Arma Forjada equipada (`itemId` UUID) apos reinicio completo do servidor | `mmo-server` | `ClassForgeAndMarketTest` | PASSOU |
| Chat digitavel `[Enter]` com pausa automatica de teclas de gameplay (`EngineWindow`), badge de classe no card de status e sanitizacao ASCII na caixa de chat (`HudState`) | `mmo-client` | `AutoCombatAndHudTest`, revisao `EngineWindow`/`HudRenderer` | PASSOU |
| Regressao completa Sprints 3 a 9 | Todos | 100 testes anteriores intactos | PASSOU |

## Bugs e Vulnerabilidades Abertas

| ID | Severidade | Modulo | Descricao / Reproducao | Skill Responsavel | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| - | - | - | Nenhum bug critico, alto ou medio aberto nas Sprints 3 a 10. | - | - |

## Observacoes Preventivas para Sprints Futuras (Sem Bloqueio)
- **Animacoes Skeletal `.glb` (Mixamo) & Novos Modelos 3D:** Estender `GlbModelLoader` com `JOINTS_0`/`WEIGHTS_0` para animar Herói, Ferreiro e Bosses.
- **Modulo `mmo-web3` (Seal/Unseal):** Integrar contrato inteligente ERC-721 assincrono fora do tick usando `PlayerEntity.entityId()`, `ForgedWeapon.itemId()` e `EntityState.SEALED`.