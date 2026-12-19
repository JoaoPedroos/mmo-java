# Relatorio de QA e Seguranca - mmo-java

Dono exclusivo de alteracao: `mmo-qa-security`.

## Status Atual do Build
- **Ultimo comando executado:** `./gradlew test --rerun-tasks` (Gradle 9.9.3, Java 21) — **BUILD SUCCESSFUL**
- **Cobertura de testes automatizados:** **92/92 testes passando** (0 falhas, 0 erros, 0 ignorados):
  - `mmo-shared`: 37 testes (`EntityModelTest`: 4, `PacketCodecTest`: 33)
  - `mmo-server`: 28 testes (`WorldConfigLoaderTest`: 1, `GameWorldTest`: 10, `MmoNettyServerTest`: 1, `ServerSecurityAdversarialTest`: 16)
  - `mmo-client`: 27 testes (`CameraAndMeshTest`: 5, `StylizedVisualsTest`: 5, `AutoCombatAndHudTest`: 5, `ClientWorldStateTest`: 6, `MmoTcpClientTest`: 2, `ClientSecurityAdversarialTest`: 4)
- **Parecer da Sprint 7:** **APROVADA** (zero bugs criticos ou altos abertos; HUD 2D OpenGL 3.3 via `lwjgl-stb` sem alocacoes por frame e Combate Automatico `B` 100% subordinado as validacoes autoritativas do `mmo-server`)

## Matriz Validada na Sprint 7 (HUD In-Game & Combate Automatico `[B]`)

| Vetor / Invariante | Modulo | Evidencia Automatizada | Resultado |
| :--- | :--- | :--- | :--- |
| Zero autoridade de gameplay no Auto-Combate (`B` apenas envia `MOVE_REQUEST` / `ATTACK_REQUEST` padrao; servidor segue validando velocidade, alcance, skill despertada e cooldown) | `mmo-client` / `mmo-server` | `AutoCombatAndHudTest`, `ServerSecurityAdversarialTest` | PASSOU |
| Perseguicao segura (`computeMoveRequest` gera coordenadas finitas e segura `ATTACK_REQUEST` enquanto fora de alcance melee) | `mmo-client` | `AutoCombatAndHudTest` | PASSOU |
| Rotacao inteligente de skills despertadas (prioriza maior `skillId` pronto, cai para proxima skill pronta ou basico `0` em cooldown) e decaimento imune a `NaN`/negativos | `mmo-client` | `AutoCombatAndHudTest` | PASSOU |
| Cancelamento imediato do Auto-Combate ao mover manualmente (`WASD` -> `auto.disable()`) | `mmo-client` | `AutoCombatAndHudTest`, revisao `MmoClientMain` | PASSOU |
| Sanitizacao ASCII (`32..126`) para `STBEasyFont`, limite fixo de 6 linhas no log da HUD, classificacao por tipo (`AWAKEN`, `MINING`, `BLACKSMITH`, `SYSTEM`, `CHAT`) e decaimento do banner de Despertar (4s) | `mmo-client` | `AutoCombatAndHudTest` | PASSOU |
| Ciclo de vida de memoria nativa LWJGL (`HudRenderer.close()` libera VAO/VBO/Shader + `MemoryUtil.memFree` dos buffers off-heap em `try-with-resources`) | `mmo-client` | Revisao `HudRenderer` / `MmoClientMain` | PASSOU |
| Regressao completa Sprints 3, 4, 5 e 6 | Todos | 87 testes anteriores intactos | PASSOU |

## Bugs e Vulnerabilidades Abertas

| ID | Severidade | Modulo | Descricao / Reproducao | Skill Responsavel | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| - | - | - | Nenhum bug critico, alto ou medio aberto nas Sprints 3, 4, 5, 6 e 7. | - | - |

## Observacoes Preventivas para Sprints Futuras (Sem Bloqueio)
- **Persistencia em Banco de Dados (Sprint 8+):** Salvar `UUID` do personagem, `unlockedSkills`, maestrias, `weaponId`/`weaponRefineLevel` e saldo de `Aco Sombrio` fora do loop de 20 ticks/s.
- **Mercado entre jogadores & Ferreiro Jogavel (Sprint 8+):** Validar atomicidade de trocas/vendas no servidor com `UUID` unico por item para impedir duplicacao.
- **Modelos `.glb` animados & Terreno/Cidade (Sprint 8+):** Carregar malhas com animacao skeletal (`lwjgl-assimp`) e construir a vila inicial + bioma de farm mantendo a HUD atual intacta.