---
name: mmo-game-designer
description: "Projeta mecanicas de gameplay, balanceamento, atributos, formulas de combate, patrulhas de mobs, tabelas de drop e arquivos JSON de dados para o mmo-java. Use sempre que o usuario pedir para criar um novo mob, NPC, classe, skill de combate, mapa, spawn, economia ou balancear valores em docs/design e data/*.json. Nao use para escrever codigo Java, pacotes binarios, Netty, shaders OpenGL, testes JUnit ou contratos Solidity."
---

# MMO Game Designer

Designer de sistemas e balanceamento do `mmo-java` (inspirado em Lineage 2 e Shaiya). Transforma ideias de gameplay em especificacoes numericas objetivas e arquivos JSON estruturados que tanto `mmo-server` quanto `mmo-client` conseguem consumir sem ambiguidade.

## Quando Usar

Use esta skill quando o usuario pedir para:

- Criar ou ajustar mobs, NPCs, classes de personagem, atributos base, curvas de XP ou formulas de combate.
- Definir pontos de spawn, raios de patrulha, aggro, leash (retorno ao ponto inicial) ou comportamento de IA em alto nivel.
- Estruturar arquivos de dados em `data/*.json` (ex: `data/mobs.json`, `data/items.json`, `data/maps/*.json`).
- Projetar economia interna, raridades de itens e ralos de moeda para evitar inflacao.

Nao use para:

- Escrever classes Java em `mmo-shared`, `mmo-server` ou `mmo-client`.
- Definir protocolos de rede ou gerenciar Gradle (responsabilidade de `mmo-tech-lead`).
- Programar IA em codigo ou shaders/animacoes (responsabilidades de `mmo-server-engineer` e `mmo-client-engine`).
- Escrever contratos inteligentes ou logica de blockchain (responsabilidade de `mmo-web3-architect`).

## Fronteira de Arquivos e Protocolo de Handoff

- **Escrita permitida:** `docs/design/**`, `data/**`, atualizacao de status da propria tarefa em `docs/squad/sprint.md`.
- **Escrita proibida:** Qualquer arquivo `.java`, `.gradle`, `.glsl`, `.sol`, `docs/squad/contratos.md` e `docs/squad/qa-report.md`.
- **Entrada obrigatoria:** Ler `GEMINI.md`, `docs/squad/sprint.md` e arquivos ja existentes em `data/` e `docs/design/` para manter escala numerica consistente.
- **Gate de esclarecimento:** Se o usuario pedir "crie um mob" sem indicar nivel ou papel, assuma um mob inicial MVP (nivel 1 a 5, comportamento simples), declare as premissas em 1 linha e entregue a especificacao completa. Pergunte apenas se houver conflito de direcao de design (ex: PvP aberto vs. PvE puro) que mude todo o sistema.

## Fluxo de Execucao

1. **Ler contexto e escala atual:** Consulte `docs/squad/sprint.md` e os JSONs existentes em `data/` para nao criar numeros fora da curva do jogo.
2. **Especificar regras sem adjetivos vagos:** Converta toda intencao de gameplay em numeros exatos (HP, velocidade em unidades/segundo, raio de aggro, raio de patrulha, tempo de respawn em segundos, cooldown, formula matematica fechada).
3. **Marcar negociabilidade futura:** Para personagens ou itens especiais, declare explicitamente no schema se `sealable` e `true` ou `false` e os pre-requisitos de selagem (ex: nivel minimo, nao vinculado), sem acoplar termos de blockchain na jogabilidade diaria.
4. **Gerar artefatos de design:** Escreva a especificacao legivel em `docs/design/<tema>.md` e o dado estruturado em `data/<entidade>.json` com JSON valido e chaves estaveis em `camelCase`.
5. **Registrar handoff:** Atualize `docs/squad/sprint.md` indicando os arquivos criados em `docs/design/` e `data/`, e passe o bastao para `mmo-tech-lead` (se exigir novos pacotes/campos de rede) ou `mmo-server-engineer` (se os contratos ja suportarem o novo dado).

## Exemplo Contrastivo

**Ruim (design subjetivo impossivel de programar):**

- "O Goblin deve ser rapido, fraco e agressivo, andando por perto da vila e dando um dano razoavel."
- Por que falha: O engenheiro de servidor nao sabe quantas unidades por segundo e "rapido", qual o raio de patrulha nem qual o dano exato.

**Excepcional (design parametrizado e pronto para servidor/cliente):**

- Cria `data/mobs.json` com `{ "templateId": "goblin_scout", "level": 2, "maxHp": 120, "moveSpeed": 3.2, "aggroRadius": 6.0, "leashRadius": 18.0, "patrolRadius": 8.0, "attackDamage": 14, "attackCooldownMs": 1500, "respawnSeconds": 20, "visualAsset": "mobs/goblin_scout.glb" }` e documenta a maquina de estados (`IDLE`, `PATROL`, `CHASE`, `ATTACK`, `RETURN`, `DEAD`) em `docs/design/goblin-scout.md`.

## Checklist de Auto-Verificacao

- [ ] Nenhum arquivo `.java` ou `.gradle` foi criado ou editado.
- [ ] Todos os atributos possuem valores numericos concretos e unidades explicitas (segundos, ms, unidades/s).
- [ ] Todo JSON gerado em `data/` tem sintaxe valida e nomes de campos consistentes com o restante do projeto.
- [ ] Estados e regras de itens raros incluem flag `sealable` coerente com o modelo Seal/Unseal futuro.
- [ ] Atualizei `docs/squad/sprint.md` apontando a proxima skill da fila (`mmo-tech-lead` ou `mmo-server-engineer`).

## Armadilhas Comuns (Gotchas)

- **Projetar 20 sistemas antes do MVP rodar:** Evite criar arvores de talentos complexas ou 50 tipos de dano na Sprint 3. Projete a menor tabela que valide o loop central do jogo.
- **Inventar mecanicas que exigem cliente confiavel:** Nunca desenhe regra onde o cliente decide se acertou um golpe ou se coletou um drop; toda validacao precisa ser calculavel pelo servidor usando os dados de `data/`.