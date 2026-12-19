# Visao de Jogo (GDD Enxuto) - mmo-java

> **Identidade:** MMORPG 3D indie estilizado (low-poly + cel-shading toon, camera livre 3D + Top-Down Arcade) com economia viva movida por recursos (estilo MIR4), classes dinamicas e forja de elite por jogadores (estilo *Overgeared*) e sistema unico de despertar de habilidades por sorte e merito.

---

## 1. Pilares Fundamentais

### 1.1 Despertar Unico de Habilidades (Builds 1-de-1)
- Nenhum jogador recebe uma lista identica e fixa de skills apenas por escolher uma classe.
- Todo personagem inicia com o **Ataque Basico (`skillId = 0`)** e vai **despertando skills unicas** ao derrotar monstros, bosses, World Bosses ou atingir marcos de maestria.
- **Meta de longo prazo por classe:** catalogo de **20+ skills** em `data/skills.json`:
  - Jogador medio alcanca naturalmente **~8 skills** diferentes para montar sua build na barra ativa.
  - Ultrapassar **15+ skills** exige muita sorte, tempo de jogo ou drops de **Tomos Raros de World Boss** (`UUID` proprio, negociaveis).
- Um jogador sortudo de nivel baixo **pode** despertar uma skill Epica/Mitica (ex: *Ira do Ferreiro Lendario*), gerando identidade real e personagens verdadeiramente unicos (`1-de-1`).
- **Seguranca:** Todo sorteio (RNG) e validacao de `unlockedSkills` ocorrem **100% no `mmo-server`**.

### 1.2 Progressao por Acao (Maestria Baseada em Uso)
- **Maestria de Combate:** derrotar mobs evolui o nivel da classe de combate e desbloqueia novas chances de despertar skills.
- **Maestria de Mineracao:** minerar veios no mapa aberto evolui o nivel de mineracao, aumentando rendimento de recurso extraido por coleta.
- **Maestria de Forja / Ferreiro:** forjar e refinar equipamentos evolui a maestria de forja, liberando receitas raras e maiores chances de qualidade superior (`COMUM`, `RARO`, `EPICO`, `LENDARIO`).

### 1.3 Economia Viva & Triangulo de Interdependencia
- **Mineradores / Coletores:** extraem **Aco Sombrio** (recurso essencial do jogo) no mapa aberto. Precisam de picaretas/machados melhores produzidos por Ferreiros.
- **Cacadores de Mobs / World Bosses:** farmam materiais raros, equipamentos base e Tomos de Skill. Precisam de armas/armaduras forjadas e refinadas.
- **Ferreiros (Cidade + Jogadores Ferreiros de Combate):** transformam Aco Sombrio + materiais raros nos **melhores equipamentos e ferramentas** do servidor e realizam refino/evolucao.
- **Queima Natural de Recursos (Resource Sink):** refinos altos consomem quantidades crescentes de Aco Sombrio e possuem **risco real de falha/quebra**, impedindo inflacao descontrolada e mantendo demanda continua no mercado.

### 1.4 Preparacao Web3 / NFT (Sem Token Inflacionario)
- Personagens (com seu historico unico de skills despertadas) e equipamentos especiais forjados possuem `UUID` global, `EntityState` (`ACTIVE`, `SEALED`, `BANNED`) e flag `sealable`.
- Toda integracao blockchain futura ficara isolada em `mmo-web3` (assincrona, fora do loop de 20 ticks/s) no modelo **Seal/Unseal**.

---

## 2. Corte MVP da Sprint 6 (Loop Jogavel Completo)

| Sistema | Regra MVP Sprint 6 (em `data/*.json`) | Evolucao Futura (Sprint 7+) |
| :--- | :--- | :--- |
| **Mineracao** | 2 Veios de **Aco Sombrio** no mapa (`RESOURCE_NODE`). Tecla `E` em `<= 3.0 u`, cooldown `1200 ms`, rende `2 + (miningLevel - 1)` minerios. A cada `6` minerios coletados sobe +1 nivel de Mineracao. | Picaretas equipaveis com bonus de velocidade/rendimento, veios com respawn e disputa em zonas PvP. |
| **Despertar de Skills** | Pool de 6 skills em `data/skills.json` (`0` Basico + `1..5` de `COMMON` ate `MYTHIC`). 1o abate garante 1 despertar; abates seguintes tem `45%` de chance ponderada por raridade. A cada `2` abates sobe +1 nivel de Combate. | 20+ skills por classe, Tomos dropados de World Bosses negociaveis no mercado e troca de hotbar. |
| **Refino na Cidade** | NPC **Ferreiro** na praca `(-4, 0, -4)`. Tecla `E` em `<= 3.2 u` gasta `3 + (refineLevel * 2)` Aco Sombrio para refinar a arma (`+0` -> `+1` -> `+2` -> `+3` -> `+4` -> `+5+`). | Jogadores da classe Ferreiro abrindo bancada na cidade, assinando itens `sealable: true` e cobrando taxa no mercado. |

### Tabela de Refino da Arma (Sprint 6 MVP)

| Nivel Alvo | Custo (Aco Sombrio) | Chance de Sucesso | Bonus de Dano Acumulado | Penalidade em Falha |
| :--- | :--- | :--- | :--- | :--- |
| `+1` | `3` | `100%` | `+6` | Sem falha |
| `+2` | `5` | `100%` | `+12` | Sem falha |
| `+3` | `7` | `85%` | `+20` | Mantem `+2` (perde minerio) |
| `+4` | `9` | `65%` | `+30` | Regressao para `+2` |
| `+5` | `11` | `45%` | `+45` | **Quebra** (volta para `+0`, arma base) |
| `+6+` | `3 + (nivel * 2)` | `30%` | `+15` por nivel extra | **Quebra** (volta para `+0`) |
