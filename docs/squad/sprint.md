# Quadro da Sprint - mmo-java

## Sprint Ativa
- **Sprint:** Sprint 16 - Sistema de Status Base RPG Autoritativo (ATK, DEF, ACC vs EVA e CRIT) para Personagens e Monstros — **CONCLUIDA / PRONTA PARA TESTE**
- **Objetivo:** Estabelecer os atributos base de combate RPG 100% autoritativos no `mmo-server` para jogadores e monstros (`data/entities.json`, `CombatStats`, `CombatResolver`):
  - **Precisao (`ACC`) vs Evasao (`EVA`):** regra rigida onde `ACC <= 50% EVA` (ex.: `ACC 1000` vs `EVA 2000`) resulta em **0% de acerto (`ESQUIVA!` garantida)**; escala linearmente ate 85% em `ACC == EVA` e ate 100% em `ACC >= 1.5x EVA`.
  - **Defesa (`DEF`) e Critico (`CRIT`):** mitigacao proporcional `100 / (100 + DEF)` e multiplicador critico autoritativo (`1.75x`), escalando com nivel de Maestria, classe (`PlayerClass`), refino (`+N`) e armas forjadas.
  - **Feedback no Cliente Godot 4:** pop-up flutuante **`ESQUIVA!`** quando `damage == 0`, comando `/status` com todos os atributos e painel de `STATUS BASE` dentro do modal `[C]`.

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
- **[Sprint 15 - APROVADA]** HUD Clean estilo Avatara + MIR4 com medalhoes circulares de skills no centro, Minimapa quadrado ao vivo, chat transparente e pop-ups `CRIT` (commits `5b4d3ab`..`1992a57`).
- **[Sprint 16 - CONCLUIDA]** Status base RPG autoritativos (`ATK`, `DEF`, `ACC` vs `EVA`, `CRIT`) em personagens e monstros (`CombatStats`, `CombatResolver`), `ESQUIVA!` garantida para `ACC <= 50% EVA`, `/status` e painel de atributos no Godot 4 (115/115 testes Gradle verdes).
