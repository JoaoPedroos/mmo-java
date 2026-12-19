# Relatorio de QA e Seguranca - mmo-java

Dono exclusivo de alteracao: `mmo-qa-security`.

## Status Atual do Build
- **Ultimo comando executado:** `./gradlew test --rerun-tasks` (Gradle 9.9.3, Java 21) — **BUILD SUCCESSFUL**
- **Cobertura de testes automatizados:** **87/87 testes passando** (0 falhas, 0 erros, 0 ignorados):
  - `mmo-shared`: 37 testes (`EntityModelTest`: 4, `PacketCodecTest`: 33)
  - `mmo-server`: 28 testes (`WorldConfigLoaderTest`: 1, `GameWorldTest`: 10, `MmoNettyServerTest`: 1, `ServerSecurityAdversarialTest`: 16)
  - `mmo-client`: 22 testes (`CameraAndMeshTest`: 5, `StylizedVisualsTest`: 5, `ClientWorldStateTest`: 6, `MmoTcpClientTest`: 2, `ClientSecurityAdversarialTest`: 4)
- **Parecer da Sprint 6:** **APROVADA** (zero bugs criticos ou altos abertos; mineracao, despertar de skills e refino no Ferreiro 100% autoritativos)

## Matriz Adversarial Validada na Sprint 6 (Mineracao, Despertar de Skills & Refino)

| Vetor de Ataque / Invariante | Modulo | Evidencia Automatizada | Resultado |
| :--- | :--- | :--- | :--- |
| Contrato binario `EntityType.RESOURCE_NODE (0x04)`, `0x23 INTERACT_REQUEST` e `0x24 PLAYER_PROGRESSION` (limites `MAX_UNLOCKED_SKILLS`, valores negativos) | `mmo-shared` | `EntityModelTest`, `PacketCodecTest` | PASSOU |
| `INTERACT_REQUEST` antes de `HANDSHAKE` e spoofing de `PLAYER_PROGRESSION` pelo cliente | `mmo-server` | `ServerSecurityAdversarialTest` (`EmbeddedChannel`) | PASSOU |
| Anti-skill-hack: disparar skill Mitica (`skillId = 5`) sem ter despertado e rejeitado | `mmo-server` | `ServerSecurityAdversarialTest` | PASSOU |
| Anti-reach e anti-flood em mineracao (30 `INTERACT_REQUEST` no mesmo tick gera apenas 1 coleta) | `mmo-server` | `ServerSecurityAdversarialTest` | PASSOU |
| Refino sem Aco Sombrio suficiente e bloqueio de refino/mineracao para entidade `SEALED` | `mmo-server` | `ServerSecurityAdversarialTest` | PASSOU |
| Ciclo completo: minerar Aco Sombrio -> subir Maestria de Mineracao (+rendimento) -> refinar arma no Ferreiro (+dano real) + despertar skill no abate do Goblin | `mmo-server` | `GameWorldTest`, `WorldConfigLoaderTest` | PASSOU |
| Malha estilizada `createOreVeinMesh()` (normais unitarias), mapeamento de hotkeys `unlockedSkillAtSlot` e `findNearestInteractable` | `mmo-client` | `StylizedVisualsTest`, `ClientWorldStateTest` | PASSOU |
| Regressao completa Sprints 3, 4 e 5 | Todos | 82 testes anteriores intactos | PASSOU |

## Bugs e Vulnerabilidades Abertas

| ID | Severidade | Modulo | Descricao / Reproducao | Skill Responsavel | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| - | - | - | Nenhum bug critico, alto ou medio aberto nas Sprints 3, 4, 5 e 6. | - | - |

## Observacoes Preventivas para Sprints Futuras (Sem Bloqueio)
- **Persistencia em Banco de Dados (Sprint 7+):** Salvar `UUID` do personagem, `unlockedSkills`, maestrias, `weaponId`/`weaponRefineLevel` e saldo de `Aco Sombrio` fora do loop de 20 ticks/s.
- **Mercado entre jogadores & Ferreiro Jogavel (Sprint 7+):** Validar atomicidade de trocas/vendas no servidor com `UUID` unico por item para impedir duplicacao.