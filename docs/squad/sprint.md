# Quadro da Sprint - mmo-java

## Sprint Ativa
- **Sprint:** Sprint 12 - Edicao AVATARA (Mapa Medieval & 5 Avatares 3D Esculpidos, Camera 2.5D Quarter-View, Click-to-Move / Target Lock, VFX 3D & HUD Dark-Gold com CP e Guia de Missao) — **CONCLUIDA / APROVADA**
- **Objetivo:** Elevar o design 3D e a experiencia completa para o padrao **AVATARA**: substituir primitivas por modelos 3D esculpidos profissionais (CC0 KayKit Medieval + Adventurers + Dungeon Remastered) no mapa medieval e nos 5 Avatares de classe (+ classe `Arcanista`), adicionar camera `AVATARA_QUARTER` (2.5D isometrica 360), **Click-to-Move / Target Lock / Click-to-Interact**, aneis magicos e ondas de skill 3D (`CombatVfxManager`) e HUD **Dark-Obsidian & Ouro** com **Poder de Combate (`CP`)**, **Nametags 3D->2D** e **Tracker de Missao Ativa**.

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
- **[Sprint 11 & 11.5 - APROVADA]** Modais clicaveis `[C/I/M]`, gate de nivel minimo no Mercado (`minMarketSellLevel = 2`), drop negociavel no Bau do Boss e loader `.glb` multi-malha (107/107 testes, commits `e6250af`..`8712784`).
- **[Sprint 12 - APROVADA]** Edicao AVATARA: Mapa Medieval 3D esculpido (122k tris em 3 draw calls), 5 Avatares 3D esculpidos por classe (+ `Arcanista` e `Bau Dourado`), Camera 2.5D Quarter-View, Click-to-Move/Target Lock, VFX 3D de Skills e HUD Dark-Gold com `CP`, Nametags e Guia de Missao (111/111 testes).
