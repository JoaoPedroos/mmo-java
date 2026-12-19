# Relatorio de QA e Seguranca - mmo-java

Dono exclusivo de alteracao: `mmo-qa-security`.

## Status Atual do Build
- **Ultimo comando executado:** `./gradlew test --rerun-tasks` (Gradle 9.9.3, Java 21) — **BUILD SUCCESSFUL**
- **Cobertura de testes automatizados:** **100/100 testes passando** (0 falhas, 0 erros, 0 ignorados):
  - `mmo-shared`: 37 testes (`EntityModelTest`: 4, `PacketCodecTest`: 33)
  - `mmo-server`: 32 testes (`WorldConfigLoaderTest`: 1, `GameWorldTest`: 11, `PlayerPersistenceAndRegenTest`: 3, `MmoNettyServerTest`: 1, `ServerSecurityAdversarialTest`: 16)
  - `mmo-client`: 31 testes (`CameraAndMeshTest`: 5, `GlbModelLoaderTest`: 2, `StylizedVisualsTest`: 5, `AutoCombatAndHudTest`: 7, `ClientWorldStateTest`: 6, `MmoTcpClientTest`: 2, `ClientSecurityAdversarialTest`: 4)
- **Parecer da Sprint 9:** **APROVADA** (zero bugs criticos ou altos abertos; persistencia JSON assincrona/atomica fora do tick de 20Hz com UUIDs globais + bloqueio de `SEALED`, Pocao de Cura `[Q]` com cooldown autoritativo + Auto-Cura no Auto-Combate, regeneracao na Vila Segura e Minimapa MMORPG ao vivo validados)

## Matriz Validada na Sprint 9 (Persistencia Assincrona, Cura `[Q]` & Minimapa Ao Vivo)

| Vetor / Invariante | Modulo | Evidencia Automatizada | Resultado |
| :--- | :--- | :--- | :--- |
| Persistencia assincrona atomica (`.tmp` -> `move`) preservando `entityId` (UUID global do personagem), `weaponId` (UUID global da arma), skills despertadas, arma `+N`, Aco Sombrio, Maestrias e `maxHp` escalado apos reinicio do servidor | `mmo-server` | `PlayerPersistenceAndRegenTest` | PASSOU |
| Seguranca NFT Seal/Unseal: personagem persistido com `EntityState.SEALED` e bloqueado no login; sanitizacao contra path traversal (`../../etc/passwd`) | `mmo-server` | `PlayerPersistenceAndRegenTest` | PASSOU |
| Pocao de Cura `[Q]` (`+80 HP`, cooldown 8s autoritativo anti-spam), regeneracao rapida na Vila Segura (`+15 HP/s`) e regeneracao no campo apenas 3s fora de combate (`+5 HP/s`) | `mmo-server` | `PlayerPersistenceAndRegenTest` | PASSOU |
| Auto-Cura integrada ao Auto-Combate `[B]` (aciona `[Q]` apenas com `HP <= 55%` e respeita cooldown visual de 8s) + Minimapa 2D em tempo real + popups verdes `+HP` | `mmo-client` | `AutoCombatAndHudTest`, revisao `HudRenderer`/`MmoClientMain` | PASSOU |
| Regressao completa Sprints 3 a 8 | Todos | 96 testes anteriores intactos | PASSOU |

## Bugs e Vulnerabilidades Abertas

| ID | Severidade | Modulo | Descricao / Reproducao | Skill Responsavel | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| - | - | - | Nenhum bug critico, alto ou medio aberto nas Sprints 3 a 9. | - | - |

## Observacoes Preventivas para Sprints Futuras (Sem Bloqueio)
- **Mercado entre Jogadores & Ferreiro Jogavel (Sprint 10+):** Troca atomica de equipamentos por `UUID` e Aco Sombrio no servidor + chat interativo in-game (`Enter` para digitar).
- **Animacoes Skeletal `.glb` (Mixamo):** Estender `GlbModelLoader` com `JOINTS_0`/`WEIGHTS_0` e shader de skinning GPU para animacoes de caminhada e ataque nos modelos 3D.