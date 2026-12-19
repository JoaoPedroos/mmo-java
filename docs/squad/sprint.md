# Quadro da Sprint - mmo-java

## Sprint Ativa
- **Sprint:** Sprint 11 - Modais Clicaveis (`[C]` Classes, `[I]` Forja & Mochila, `[M]` Mercado Global), Gate de Nivel Minimo para Venda & Loader Multi-Malha `.glb` — **CONCLUIDA / APROVADA**
- **Objetivo:** Adicionar janelas MMORPG interativas por clique e atalho (`[C]`/`[I]`/`[M]` + 3 botoes rapidos na HUD), aplicar regra autoritativa de nivel minimo para vender no Mercado (`minMarketSellLevel = 2` configuravel em `data/entities.json`), adicionar arma negociavel no Bau do World Boss para que qualquer classe participe do Mercado, e evoluir o carregador `.glb` para cenas multi-malha/multi-material ja plugado para `/assets/maps/medieval_map.glb`.

## Historico de Sprints Concluidas
- **[Sprint 1 & 2]** Monorepo Gradle, `mmo-shared` inicial e `mmo-client` OpenGL 3.3 com camera orbital concluidos.
- **[Sprint 3 - APROVADA]** Servidor autoritativo Netty 20 ticks/s (`mmo-server`), contratos binarios (`mmo-shared`), Goblin, sincronizacao TCP (`mmo-client`) e QA (69/69 testes, commit `47da96d`).
- **[Sprint 4 - APROVADA]** Visual 3D estilizado (Avatara/Arcade) + camera dupla `V` + `gradle-wrapper.jar` no Gradle 9.9.3 (74/74 testes, commits `4f6f80d`..`b3acde0`).
- **[Sprint 5 - APROVADA]** Combate 100% autoritativo MVP, barras de HP 3D, morte/respawn do Goblin (20s) e QA anti-cheat (82/82 testes, commit `b5ba6ae`).
- **[Sprint 6 - APROVADA]** Visao oficial (`docs/design/game-vision.md`), mineracao de Aco Sombrio (`E`), maestrias por acao, despertar de skills por sorte (`2..6`), refino com quebra no Ferreiro e QA (87/87 testes, commit `9ff625f`).
- **[Sprint 7 - APROVADA]** HUD 2D in-game em OpenGL 3.3 (`lwjgl-stb`), hotbar `1..6` com raridade/cooldowns, log/banner de Despertar e Combate Automatico (`B`) subordinado ao servidor (92/92 testes, commit `5bb6b50`).
- **[Sprint 7.5 - APROVADA]** Carregador glTF 2.0 `.glb` puro em Java + textura `STBImage` e modelo 3D real do Goblin otimizado (94/94 testes, commit `1edd84b`).
- **[Sprint 8 - APROVADA]** World Boss `Rei Goblin`, Bau do World Boss (`[E]`) com 22% chance de Despertar Skill entre outros saques + anti-duplicacao, Vila Inicial/Arena do Boss, 4 Goblins, 3 veios e numeros de dano flutuantes 3D->2D (96/96 testes, commit `8a821d6`).
- **[Sprint 9 - APROVADA]** Persistencia JSON assincrona/atomica (`UUID` + `EntityState`), Pocao de Cura `[Q]` (+ Auto-Cura no `[B]`), regeneracao na Vila Segura, HP escalando por Maestria de Combate e Minimapa MMORPG ao vivo (100/100 testes, commit `d3c0125`).
- **[Sprint 10 - APROVADA]** Chat in-game `[Enter]`, Classes evoluiveis (`Guerreiro`, `Minerador`, `Ferreiro`, `Ferreiro Lendario`), Forja de Armas (`UUID` + raridades) e Mercado atomico de Aco Sombrio entre jogadores (104/104 testes, commit `67ed8fd`).
- **[Sprint 11 - APROVADA]** Modais clicaveis `[C]` Classes, `[I]` Forja & Mochila (`-5`/`+5` preco) e `[M]` Mercado Global (`COMPRAR`), gate de nivel minimo para venda no Mercado (`minMarketSellLevel = 2`), drop negociavel no Bau do World Boss e carregador `.glb` multi-malha pronto para `/assets/maps/medieval_map.glb` (106/106 testes, commit `e6250af`).
- **[Sprint 11.5 - APROVADA]** Mapa Medieval 3D estilizado completo em `/assets/maps/medieval_map.glb` (17 materiais com texturas pintadas a mao, terreno 2048x2048 com AO assado, Vila Murada, 4 Torres, Taverna, Forja do Ferreiro, Barracas do Mercado, Mina de Aco Sombrio, Acampamento Goblin, Floresta e Arena em Ruinas do Rei Goblin; 107/107 testes).
