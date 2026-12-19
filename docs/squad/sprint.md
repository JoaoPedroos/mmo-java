# Quadro da Sprint - mmo-java

## Sprint Ativa
- **Sprint:** Sprint 8 - Vila Inicial, Campo de Caca Vivo, World Boss (`Rei Goblin`) & Bau de Saque com Despertar de Skills — **CONCLUIDA / APROVADA**
- **Objetivo:** Expandir o mundo com Vila Inicial (praca de pedra, Forja do Ferreiro, arvores), 4 Goblins de farm, 3 veios de Aco Sombrio e o **World Boss `Rei Goblin`** em sua Arena de ardosia/ruinas; transferir o **Despertar de Skills** exclusivamente para a abertura do **Bau do World Boss (`[E]`)** com chance baixa (22%) competindo com outros itens (Bolsa de Aco Sombrio, Pergaminho de Forja Abencoado, Essencia do Chefe), alem de numeros de dano flutuantes 3D->2D e suporte a `.glb` texturizado.

## Historico de Sprints Concluidas
- **[Sprint 1 & 2]** Monorepo Gradle, `mmo-shared` inicial e `mmo-client` OpenGL 3.3 com camera orbital concluidos.
- **[Sprint 3 - APROVADA]** Servidor autoritativo Netty 20 ticks/s (`mmo-server`), contratos binarios (`mmo-shared`), Goblin, sincronizacao TCP (`mmo-client`) e QA (69/69 testes, commit `47da96d`).
- **[Sprint 4 - APROVADA]** Visual 3D estilizado (Avatara/Arcade) + camera dupla `V` + `gradle-wrapper.jar` no Gradle 9.9.3 (74/74 testes, commits `4f6f80d`..`b3acde0`).
- **[Sprint 5 - APROVADA]** Combate 100% autoritativo MVP, barras de HP 3D, morte/respawn do Goblin (20s) e QA anti-cheat (82/82 testes, commit `b5ba6ae`).
- **[Sprint 6 - APROVADA]** Visao oficial (`docs/design/game-vision.md`), mineracao de Aco Sombrio (`E`), maestrias por acao, despertar de skills por sorte (`2..6`), refino com quebra no Ferreiro e QA (87/87 testes, commit `9ff625f`).
- **[Sprint 7 - APROVADA]** HUD 2D in-game em OpenGL 3.3 (`lwjgl-stb`), hotbar `1..6` com raridade/cooldowns, log/banner de Despertar e Combate Automatico (`B`) subordinado ao servidor (92/92 testes, commit `5bb6b50`).
- **[Sprint 7.5 - APROVADA]** Carregador glTF 2.0 `.glb` puro em Java + textura `STBImage` e modelo 3D real do Goblin otimizado (94/94 testes, commit `1edd84b`).
- **[Sprint 8 - APROVADA]** World Boss `Rei Goblin`, Bau do World Boss (`[E]`) com 22% chance de Despertar Skill entre outros saques + anti-duplicacao, Vila Inicial/Arena do Boss, 4 Goblins, 3 veios e numeros de dano flutuantes 3D->2D (96/96 testes).
