# Quadro da Sprint - mmo-java

## Sprint Ativa
- **Sprint:** Sprint 9 - Persistencia Assincrona de Personagens, Cura `[Q]`, Regeneracao na Vila & Minimapa MMORPG Ao Vivo — **CONCLUIDA / APROVADA**
- **Objetivo:** Garantir que o progresso do jogador (`UUID` global, arma `+N`, Aco Sombrio, Maestrias e Skills despertadas) sobreviva a reinicios do servidor via persistencia JSON assincrona/atomica fora do loop de 20Hz (bloqueando entidades `SEALED`/`BANNED`), adicionar **Pocao de Cura `[Q]`** (+80 HP, 8s cooldown, integrada ao Auto-Combate `[B]`), **regeneracao rapida na Vila Segura**, **HP maximo escalando com Maestria de Combate** e um **Minimapa 2D ao vivo** no canto superior direito da HUD.

## Historico de Sprints Concluidas
- **[Sprint 1 & 2]** Monorepo Gradle, `mmo-shared` inicial e `mmo-client` OpenGL 3.3 com camera orbital concluidos.
- **[Sprint 3 - APROVADA]** Servidor autoritativo Netty 20 ticks/s (`mmo-server`), contratos binarios (`mmo-shared`), Goblin, sincronizacao TCP (`mmo-client`) e QA (69/69 testes, commit `47da96d`).
- **[Sprint 4 - APROVADA]** Visual 3D estilizado (Avatara/Arcade) + camera dupla `V` + `gradle-wrapper.jar` no Gradle 9.9.3 (74/74 testes, commits `4f6f80d`..`b3acde0`).
- **[Sprint 5 - APROVADA]** Combate 100% autoritativo MVP, barras de HP 3D, morte/respawn do Goblin (20s) e QA anti-cheat (82/82 testes, commit `b5ba6ae`).
- **[Sprint 6 - APROVADA]** Visao oficial (`docs/design/game-vision.md`), mineracao de Aco Sombrio (`E`), maestrias por acao, despertar de skills por sorte (`2..6`), refino com quebra no Ferreiro e QA (87/87 testes, commit `9ff625f`).
- **[Sprint 7 - APROVADA]** HUD 2D in-game em OpenGL 3.3 (`lwjgl-stb`), hotbar `1..6` com raridade/cooldowns, log/banner de Despertar e Combate Automatico (`B`) subordinado ao servidor (92/92 testes, commit `5bb6b50`).
- **[Sprint 7.5 - APROVADA]** Carregador glTF 2.0 `.glb` puro em Java + textura `STBImage` e modelo 3D real do Goblin otimizado (94/94 testes, commit `1edd84b`).
- **[Sprint 8 - APROVADA]** World Boss `Rei Goblin`, Bau do World Boss (`[E]`) com 22% chance de Despertar Skill entre outros saques + anti-duplicacao, Vila Inicial/Arena do Boss, 4 Goblins, 3 veios e numeros de dano flutuantes 3D->2D (96/96 testes, commit `8a821d6`).
- **[Sprint 9 - APROVADA]** Persistencia JSON assincrona/atomica (`UUID` + `EntityState`), Pocao de Cura `[Q]` (+ Auto-Cura no `[B]`), regeneracao na Vila Segura, HP escalando por Maestria de Combate e Minimapa MMORPG ao vivo (100/100 testes).
