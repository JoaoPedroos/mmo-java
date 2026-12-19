# Design de Combate MVP - Sprint 5 (`combat-mvp`)

> **Premissa MVP:** Combate corpo-a-corpo PvE 100% autoritativo no servidor (20 ticks/s), usando `skillId = 0` (ataque basico) sobre os pacotes `ATTACK_REQUEST (0x20)`, `ENTITY_VITALS (0x21)` e `COMBAT_HIT (0x22)`. PvP entre jogadores fica desabilitado na area iniciante (`starter_plains`).

## 1. Parametros do Heroi (`playerDefaults` em `data/entities.json`)

| Parametro | Valor | Unidade | Equivalencia a 20 ticks/s | Observacao |
| :--- | :--- | :--- | :--- | :--- |
| `maxHp` | `200` | HP | - | Vida maxima no spawn e respawn |
| `attackRange` | `2.6` | unidades (XZ) | - | Alcance corpo-a-corpo da espada (margem confortavel contra movimento em rede) |
| `attackDamage` | `25` | HP/golpe | - | Mata o Goblin (`120` HP) em **5 golpes** (~3,5 s em DPS maximo) |
| `attackCooldownMs` | `700` | ms | `14` ticks | Cooldown autoritativo no servidor (anti-attack-speed hack) |
| `respawnAtSpawnOnDeath` | `true` | booleano | imediato | Ao zerar HP, Heroi retorna ao ponto de spawn `(0, 0, 0)` com HP `200` cheio |

## 2. Parametros do Goblin (`goblin_scout`, ja registrados em `data/entities.json`)

| Parametro | Valor | Unidade | Equivalencia a 20 ticks/s | Observacao |
| :--- | :--- | :--- | :--- | :--- |
| `maxHp` | `120` | HP | - | Restaurado ao voltar ao spawn (`RETURN`) ou no respawn |
| `attackRange` | `1.8` | unidades (XZ) | - | Alcance corpo-a-corpo da clava |
| `attackDamage` | `12` | HP/golpe | - | Pressiona o jogador sem matar instantaneamente (~17 golpes para derrotar Heroi parado) |
| `attackCooldownMs` | `1500` | ms | `30` ticks | Cadencia autoritativa no estado `ATTACK` |
| `respawnSeconds` | `20` | segundos | `400` ticks | Envia `ENTITY_DESPAWN` ao morrer e novo `ENTITY_SPAWN` + `ENTITY_VITALS` apos `20` s |

## 3. Regras Autoritativas de Resolucao

1. **Validacao de `ATTACK_REQUEST(targetEntityId, skillId)`:**
   - Somente jogadores autenticados com `EntityState.ACTIVE` e `hp > 0` podem atacar.
   - Somente `skillId == 0` (ataque basico) e aceito na Sprint 5.
   - Somente alvos do tipo `EntityType.MONSTER` com `EntityState.ACTIVE` e `hp > 0` podem receber dano (PvP bloqueado na zona inicial).
   - O servidor verifica `cooldown == 0` e `distanciaXZ(atacante, alvo) <= attackRange` (`2.6` u). Qualquer tentativa fora de alcance ou em cooldown e descartada silenciosamente.
2. **Aplicacao de Dano & Aggro:**
   - Dano fixo MVP: `novoHp = max(0, hpAtual - attackDamage)`.
   - Se o Goblin estava em `IDLE` ou `PATROL` ao sofrer dano, entra imediatamente em `CHASE` mirando o atacante.
   - O servidor transmite `COMBAT_HIT` e `ENTITY_VITALS` a todos os clientes.
3. **Morte e Respawn:**
   - **Goblin (`hp == 0`):** transita para `DEAD`, transmite `ENTITY_DESPAWN` e aguarda `20` s (`400` ticks) para renascer em `(10, 0, -10)` com `120` HP (`ENTITY_SPAWN` + `ENTITY_VITALS`).
   - **Heroi (`hp == 0`):** retorna imediatamente para `(0, 0, 0)` com HP restaurado (`200/200`), transmitindo `ENTITY_POSITION` + `ENTITY_VITALS`; o Goblin perde o alvo e entra em `RETURN`.
4. **Regra Seal/Unseal:**
   - Entidades em estado `SEALED` ou `BANNED` nunca podem iniciar ataques nem receber dano ou aggro.
