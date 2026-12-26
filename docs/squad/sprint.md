# Quadro da Sprint - mmo-java

## Sprint Ativa
- **Sprint:** Sprint 15 - HUD Clean Estilo Avatara + MIR4 (Medalhoes Circulares de Skills no Centro, Minimapa Quadrado ao Vivo, Chat Transparente e CRITs Pop-Up) — **CONCLUIDA / PRONTA PARA TESTE**
- **Objetivo:** Alinhar 100% da interface com as referencias visuais de **Avatara** e **MIR4**:
  - Topo esquerdo ultra-limpo (`Nv.`, `⚔ CP`, `Zona Segura/Combate`, barras finas de HP/MP e card de Missao translucido sem molduras pesadas).
  - Topo direito minimalista + **Minimapa quadrado ao vivo** estilo Avatara (Zona Segura, Mina, Arena do Boss, entidades e seta direcional do jogador).
  - **Medalhoes circulares de skills `[1..6]` + Pocao `[Q]` + orbe `AUTO [B]`** flutuando limpos no centro inferior com aneis metalicos finos e cooldown circular.
  - Chat transparente flutuante no canto inferior esquerdo, barra ultra-fina de EXP/status na base, anel luminoso clean sob o heroi e numeros **`CRIT`** com pop-up estilo MIR4.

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
- **[Sprint 12 - APROVADA]** Edicao AVATARA no cliente LWJGL + classe `Arcanista` no servidor autoritativo (111/111 testes, commit `676b082`).
- **[Sprint 13 - APROVADA]** Nova base do cliente 3D em **Godot 4** (`mmo-client-godot/`) estilo Lineage 2 / Shaiya / Avatara conectado diretamente ao `mmo-server` Java (commits `ec1cb7e`..`294fea7`).
- **[Sprint 14 - APROVADA]** Heroi 3D esculpido Avatara + Rei Goblin com coroa/aura, 6 skills livres (Free-Cast) com animacoes/VFX 3D + camera shake e HUD ornamentada (commit `0e9de35`).
- **[Sprint 15 - CONCLUIDA]** HUD Clean estilo Avatara + MIR4 com medalhoes circulares de skills no centro, Minimapa quadrado ao vivo, chat transparente e pop-ups `CRIT` (111/111 testes Gradle verdes).
