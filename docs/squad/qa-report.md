# Relatorio de QA e Seguranca - mmo-java

Dono exclusivo de alteracao: `mmo-qa-security`.

## Status Atual do Build
- **Ultimo comando executado:** `./gradlew test --rerun-tasks` (Gradle 9.9.3, Java 21) — **BUILD SUCCESSFUL**
- **Cobertura de testes automatizados:** **106/106 testes passando** (0 falhas, 0 erros, 0 ignorados):
  - `mmo-shared`: 37 testes (`EntityModelTest`: 4, `PacketCodecTest`: 33)
  - `mmo-server`: 35 testes (`WorldConfigLoaderTest`: 1, `GameWorldTest`: 11, `ClassForgeAndMarketTest`: 3, `PlayerPersistenceAndRegenTest`: 3, `MmoNettyServerTest`: 1, `ServerSecurityAdversarialTest`: 16)
  - `mmo-client`: 34 testes (`CameraAndMeshTest`: 5, `GlbModelLoaderTest`: 2, `StylizedVisualsTest`: 5, `AutoCombatAndHudTest`: 8, `HudModalManagerTest`: 2, `ClientWorldStateTest`: 6, `MmoTcpClientTest`: 2, `ClientSecurityAdversarialTest`: 4)
- **Parecer da Sprint 11:** **APROVADA** (zero bugs criticos ou altos abertos; Gate de nivel minimo para vender no Mercado, drop negociavel no Bau do World Boss, modais clicaveis `[C]` Classes / `[I]` Forja & Mochila / `[M]` Mercado Global com botoes rapidos na HUD e carregador multi-malha `.glb` pronto para mapa medieval do Blender validados)

## Matriz Validada na Sprint 11 (Modais `[C/I/M]`, Gate de Nivel no Mercado & Loader Multi-Malha `.glb`)

| Vetor / Invariante | Modulo | Evidencia Automatizada | Resultado |
| :--- | :--- | :--- | :--- |
| Gate autoritativo de nivel minimo para vender no Mercado (`minMarketSellLevel = 2` em `data/entities.json`, checando `max(combatLevel, miningLevel)`): jogador Nv.1 bloqueado, jogador Nv.2+ liberado | `mmo-server` | `ClassForgeAndMarketTest` | PASSOU |
| Drop de arma negociavel no Bau do World Boss (`Clava do Rei Goblin`, `RARA`, `+12 ATK`, `UUID` global, `sealable=true`) permitindo que qualquer classe venda itens no Mercado | `mmo-server` | `GameWorldTest`, revisao `GameWorld` | PASSOU |
| Sincronizacao de Mochila (`/status` -> `[MOCHILA]`) e Mercado (`/mercado` -> `[MERCADO_SYNC]` + `[MERCADO] #id`) sem quebrar o protocolo binario `mmo-shared` | `mmo-server` / `mmo-client` | `ClassForgeAndMarketTest`, `HudModalManagerTest` | PASSOU |
| Modais clicaveis `[C]` Classes, `[I]` Forja & Mochila (`-5`/`+5` preco e indicador de nivel minimo), `[M]` Mercado Global (`COMPRAR` por clique), 3 botoes rapidos na HUD e fechamento por `[X]` / `Esc` | `mmo-client` | `HudModalManagerTest`, revisao `EngineWindow`/`HudRenderer` | PASSOU |
| Carregador glTF 2.0 multi-malha / multi-material (`GlbModelLoader.loadSceneFromResource` + `GlbScene`) com hierarquia de nos pronto para `/assets/maps/medieval_map.glb` (fallback seguro para mapa inicial) | `mmo-client` | `GlbModelLoaderTest` | PASSOU |
| Regressao completa Sprints 3 a 10 | Todos | 104 testes anteriores intactos | PASSOU |

## Bugs e Vulnerabilidades Abertas

| ID | Severidade | Modulo | Descricao / Reproducao | Skill Responsavel | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| - | - | - | Nenhum bug critico, alto ou medio aberto nas Sprints 3 a 11. | - | - |

## Observacoes Preventivas para Sprints Futuras (Sem Bloqueio)
- **Mapa Medieval `.glb` do Blender:** Assim que o usuario disponibilizar o arquivo `.glb` do mapa, otimizar via `gltf-transform` + `meshoptimizer` e salvar em `mmo-client/src/main/resources/assets/maps/medieval_map.glb` (ja plugado automaticamente em `MmoClientMain`).
- **Animacoes Skeletal `.glb` (Mixamo) & Novos Modelos 3D:** Estender `GlbModelLoader` com `JOINTS_0`/`WEIGHTS_0` para animar Heroi, Ferreiro e Bosses.
- **Modulo `mmo-web3` (Seal/Unseal):** Integrar contrato inteligente ERC-721 assincrono fora do tick usando `PlayerEntity.entityId()`, `ForgedWeapon.itemId()` e `EntityState.SEALED`.