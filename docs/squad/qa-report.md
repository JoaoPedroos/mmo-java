# Relatorio de QA e Seguranca - mmo-java

Dono exclusivo de alteracao: `mmo-qa-security`.

## Status Atual do Build
- **Ultimo comando executado:** `./gradlew test --rerun-tasks` (Gradle 9.9.3, Java 21) — **BUILD SUCCESSFUL**
- **Cobertura de testes automatizados:** **107/107 testes passando** (0 falhas, 0 erros, 0 ignorados):
  - `mmo-shared`: 37 testes (`EntityModelTest`: 4, `PacketCodecTest`: 33)
  - `mmo-server`: 35 testes (`WorldConfigLoaderTest`: 1, `GameWorldTest`: 11, `ClassForgeAndMarketTest`: 3, `PlayerPersistenceAndRegenTest`: 3, `MmoNettyServerTest`: 1, `ServerSecurityAdversarialTest`: 16)
  - `mmo-client`: 35 testes (`CameraAndMeshTest`: 5, `GlbModelLoaderTest`: 3, `StylizedVisualsTest`: 5, `AutoCombatAndHudTest`: 8, `HudModalManagerTest`: 2, `ClientWorldStateTest`: 6, `MmoTcpClientTest`: 2, `ClientSecurityAdversarialTest`: 4)
- **Parecer da Sprint 11.5 (Mapa Medieval 3D `.glb`):** **APROVADA** (Mapa medieval 3D completo em `/assets/maps/medieval_map.glb` com 17 materiais, 14.761 triangulos, 3.26 MB, terreno 2048x2048 pintado com sombras AO assadas, Vila com Muralhas/Torres/Taverna/Forja/Barracas do Mercado, Mina de Aco Sombrio, Acampamento Goblin e Arena em Ruinas do Rei Goblin validados via `GlbModelLoader` + `STBImage`)

## Matriz Validada na Sprint 11 & 11.5 (Modais `[C/I/M]`, Gate de Mercado & Mapa Medieval 3D `.glb`)

| Vetor / Invariante | Modulo | Evidencia Automatizada | Resultado |
| :--- | :--- | :--- | :--- |
| Gate autoritativo de nivel minimo para vender no Mercado (`minMarketSellLevel = 2` em `data/entities.json`, checando `max(combatLevel, miningLevel)`): jogador Nv.1 bloqueado, jogador Nv.2+ liberado | `mmo-server` | `ClassForgeAndMarketTest` | PASSOU |
| Drop de arma negociavel no Bau do World Boss (`Clava do Rei Goblin`, `RARA`, `+12 ATK`, `UUID` global, `sealable=true`) permitindo que qualquer classe venda itens no Mercado | `mmo-server` | `GameWorldTest`, revisao `GameWorld` | PASSOU |
| Sincronizacao de Mochila (`/status` -> `[MOCHILA]`) e Mercado (`/mercado` -> `[MERCADO_SYNC]` + `[MERCADO] #id`) sem quebrar o protocolo binario `mmo-shared` | `mmo-server` / `mmo-client` | `ClassForgeAndMarketTest`, `HudModalManagerTest` | PASSOU |
| Modais clicaveis `[C]` Classes, `[I]` Forja & Mochila (`-5`/`+5` preco e indicador de nivel minimo), `[M]` Mercado Global (`COMPRAR` por clique), 3 botoes rapidos na HUD e fechamento por `[X]` / `Esc` | `mmo-client` | `HudModalManagerTest`, revisao `EngineWindow`/`HudRenderer` | PASSOU |
| Mapa Medieval 3D multi-material `/assets/maps/medieval_map.glb` (17 materiais, 14.761 triangulos, 3.26 MB): todas as malhas, normais unitarias, extensao `[-40..+40]` e decodificacao real das 17 texturas JPEG via `STBImage` | `mmo-client` | `GlbModelLoaderTest` | PASSOU |
| Regressao completa Sprints 3 a 11 | Todos | 106 testes anteriores intactos | PASSOU |

## Bugs e Vulnerabilidades Abertas

| ID | Severidade | Modulo | Descricao / Reproducao | Skill Responsavel | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| - | - | - | Nenhum bug critico, alto ou medio aberto nas Sprints 3 a 11. | - | - |

## Observacoes Preventivas para Sprints Futuras (Sem Bloqueio)
- **Mapa Medieval `.glb` do Blender:** Assim que o usuario disponibilizar o arquivo `.glb` do mapa, otimizar via `gltf-transform` + `meshoptimizer` e salvar em `mmo-client/src/main/resources/assets/maps/medieval_map.glb` (ja plugado automaticamente em `MmoClientMain`).
- **Animacoes Skeletal `.glb` (Mixamo) & Novos Modelos 3D:** Estender `GlbModelLoader` com `JOINTS_0`/`WEIGHTS_0` para animar Heroi, Ferreiro e Bosses.
- **Modulo `mmo-web3` (Seal/Unseal):** Integrar contrato inteligente ERC-721 assincrono fora do tick usando `PlayerEntity.entityId()`, `ForgedWeapon.itemId()` e `EntityState.SEALED`.