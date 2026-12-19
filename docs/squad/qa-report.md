# Relatorio de QA e Seguranca - mmo-java

Dono exclusivo de alteracao: `mmo-qa-security`.

## Status Atual do Build
- **Ultimo comando executado:** `./gradlew test --rerun-tasks` (Gradle 9.9.3, Java 21) — **BUILD SUCCESSFUL**
- **Cobertura de testes automatizados:** **96/96 testes passando** (0 falhas, 0 erros, 0 ignorados):
  - `mmo-shared`: 37 testes (`EntityModelTest`: 4, `PacketCodecTest`: 33)
  - `mmo-server`: 29 testes (`WorldConfigLoaderTest`: 1, `GameWorldTest`: 11, `MmoNettyServerTest`: 1, `ServerSecurityAdversarialTest`: 16)
  - `mmo-client`: 30 testes (`CameraAndMeshTest`: 5, `GlbModelLoaderTest`: 2, `StylizedVisualsTest`: 5, `AutoCombatAndHudTest`: 6, `ClientWorldStateTest`: 6, `MmoTcpClientTest`: 2, `ClientSecurityAdversarialTest`: 4)
- **Parecer da Sprint 8:** **APROVADA** (zero bugs criticos ou altos abertos; World Boss `Rei Goblin`, spawn/despawn atomico do Bau do World Boss, sorteio autoritativo com chance baixa de Despertar de Skill entre outros saques, cenario da Vila/Arena e numeros de dano 3D->2D validados)

## Matriz Validada na Sprint 8 (World Boss, Bau de Saque & Cenario Vivo)

| Vetor / Invariante | Modulo | Evidencia Automatizada | Resultado |
| :--- | :--- | :--- | :--- |
| Mobs comuns (`Goblin`) NAO despertam skills (`awakenChanceOnKill = 0.0`, `guaranteeFirstAwaken = false`) e NAO geram Bau | `mmo-server` | `WorldConfigLoaderTest`, `GameWorldTest` | PASSOU |
| Abate do World Boss (`Rei Goblin`, `boss=true`, `520 HP`) gera 1 `Bau do Rei Goblin` (`ROLE_BOSS_CHEST`) nas coordenadas de morte com `ENTITY_SPAWN` e anuncio global `[WORLD BOSS]` | `mmo-server` | `GameWorldTest` | PASSOU |
| Anti-reach e anti-duplicacao no Bau do World Boss (abrir fora do alcance e ignorado; abrir dentro do alcance consome e envia `ENTITY_DESPAWN` atomicamente, bloqueando 2a abertura do mesmo UUID) | `mmo-server` | `GameWorldTest` | PASSOU |
| Sorteio autoritativo do Bau do World Boss: 22% chance de Despertar Skill (ponderada `COMMON`..`MYTHIC`) + 78% outros itens (Bolsa +12 Aco Sombrio, Pergaminho de Forja Abencoado +1 gratis, Essencia do Chefe) e expiracao automatica em 60s | `mmo-server` | `GameWorldTest` | PASSOU |
| Carregador glTF 2.0 `.glb` + decodificacao real `STBImage` 1024x1024 do Goblin 3D otimizado (`1.29 MB`) | `mmo-client` | `GlbModelLoaderTest` | PASSOU |
| Malhas estilizadas da Vila/Arena (`createBossChestMesh`, `createTreeMesh`, `createForgeAnvilMesh`) com normais unitarias e numeros flutuantes de dano 3D->2D (`HudState.FloatingText`) | `mmo-client` | `StylizedVisualsTest`, `AutoCombatAndHudTest` | PASSOU |
| Regressao completa Sprints 3 a 7 | Todos | 92 testes anteriores intactos | PASSOU |

## Bugs e Vulnerabilidades Abertas

| ID | Severidade | Modulo | Descricao / Reproducao | Skill Responsavel | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| - | - | - | Nenhum bug critico, alto ou medio aberto nas Sprints 3, 4, 5, 6, 7 e 8. | - | - |

## Observacoes Preventivas para Sprints Futuras (Sem Bloqueio)
- **Persistencia em Banco de Dados (Sprint 9+):** Salvar `UUID` do personagem, `unlockedSkills`, maestrias, `weaponRefineLevel` e saldo de `Aco Sombrio` fora do loop de 20 ticks/s.
- **Modelos `.glb` animados (Mixamo) & Mercado entre jogadores (Sprint 9+):** Adicionar skinning/animacao skeletal no `GlbModelLoader` e validar trocas/vendas de itens com `UUID` unico no servidor.