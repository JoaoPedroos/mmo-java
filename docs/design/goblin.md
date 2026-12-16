# Ficha Tecnica de Mob: Goblin (`goblin_scout`)

> **Premissa MVP:** Mob PvE inicial de area iniciante (nivel 2, inspirado em Lineage 2 / Shaiya), calibrado para o loop autoritativo de **20 ticks/s (50 ms/tick)** da Sprint 3, compativel com o terreno plano atual (`y = 0.0`) e a velocidade do jogador (`7.0` unidades/s).

## 1. Identidade e Contrato de Rede

| Campo | Valor | Referencia |
| :--- | :--- | :--- |
| `templateId` | `goblin_scout` | Chave estavel em `data/entities.json` |
| `displayName` | `Goblin` | 6 bytes UTF-8 (limite `ENTITY_SPAWN`: 32 bytes) |
| `entityType` | `MONSTER` (`0x02`) | `com.mmo.shared.model.EntityType` |
| `initialState` | `ACTIVE` (`0x01`) | `com.mmo.shared.model.EntityState` |
| `level` | `2` | Mob iniciante (faixa nivel 1-5) |
| `sealable` | `false` | Mobs de mundo nunca sao selaveis/negociaveis (ver secao 5) |

---

## 2. Atributos Numericos e Escala Espacial

Todos os valores numericos sao autoritativos no `mmo-server` e carregados diretamente de `data/entities.json`:

| Parametro | Valor | Unidade | Equivalencia a 20 ticks/s | Observacao |
| :--- | :--- | :--- | :--- | :--- |
| `maxHp` | `120` | HP | - | Vida maxima no spawn/reset |
| `moveSpeed` | `3.2` | unidades/s | `0.16` unidades/tick | Velocidade em `PATROL` (~46% da velocidade do player `7.0` u/s) |
| `chaseSpeed` | `4.8` | unidades/s | `0.24` unidades/tick | Velocidade em `CHASE` (~69% da velocidade do player, permite fuga/leash) |
| `returnSpeed` | `6.0` | unidades/s | `0.30` unidades/tick | Velocidade de retorno em `RETURN` ate o `spawnPoint` |
| `spawnPoint` | `(10.0, 0.0, -10.0)` | coordenadas mundo (`yaw = 0.0` rad) | - | Distancia `~14.14` u do spawn do player `(0, 0, 0)` e livre dos pilares `(6, 0, -6)`, `(-8, 0, -5)` e `(0, 0, -14)` |
| `patrolRadius` | `6.0` | unidades (raio XZ) | - | Mantem o Goblin a no minimo `~8.14` u do spawn do player (sem aggro no login) |
| `patrolPauseMinMs` | `1500` | ms | `30` ticks | Pausa minima em `IDLE` antes do proximo waypoint |
| `patrolPauseMaxMs` | `3500` | ms | `70` ticks | Pausa maxima em `IDLE` antes do proximo waypoint |
| `waypointTolerance` | `0.25` | unidades (XZ) | - | Distancia para considerar waypoint/spawn alcancado |
| `aggroRadius` | `6.0` | unidades (raio XZ) | - | Distancia horizontal para detectar jogador `ACTIVE` |
| `leashRadius` | `16.0` | unidades (raio XZ do spawn) | - | Distancia maxima do `spawnPoint` antes de resetar para `RETURN` |
| `attackRange` | `1.8` | unidades (raio XZ) | - | Alcance corpo-a-corpo (caixa player `0.9` + caixa Goblin `0.8`) |
| `attackDamage` | `12` | HP/golpe | - | Dano fisico base (aplicacao de combate prevista para Sprint 4) |
| `attackCooldownMs` | `1500` | ms | `30` ticks | Intervalo minimo entre ataques basicos |
| `respawnSeconds` | `20` | segundos | `400` ticks | Tempo em `DEAD` antes de reaparecer no `spawnPoint` |

---

## 3. Maquina de Estados de IA (100% Autoritativa no Servidor)

O servidor executa todas as transicoes de estado dentro do loop fixo de 20 ticks/s; o cliente nunca calcula IA, aggro ou colisao de combate.

```mermaid
stateDiagram-v2
    [*] --> IDLE : Spawn no spawnPoint (ACTIVE)
    IDLE --> PATROL : Timer de pausa expira (1500-3500 ms)
    PATROL --> IDLE : Chegou ao waypoint (dist <= 0.25 u)

    IDLE --> CHASE : Player ACTIVE em dist <= 6.0 u
    PATROL --> CHASE : Player ACTIVE em dist <= 6.0 u

    CHASE --> ATTACK : Alvo em dist <= 1.8 u
    ATTACK --> CHASE : Alvo saiu do alcance (dist > 1.8 u)

    CHASE --> RETURN : Dist do spawn > 16.0 u ou alvo invalido
    ATTACK --> RETURN : Dist do spawn > 16.0 u ou alvo invalido
    RETURN --> IDLE : Chegou ao spawnPoint (HP restaurado para 120)

    IDLE --> DEAD : HP <= 0
    PATROL --> DEAD : HP <= 0
    CHASE --> DEAD : HP <= 0
    ATTACK --> DEAD : HP <= 0
    DEAD --> IDLE : Timer de respawn (20 s) expira -> ENTITY_SPAWN
```

### Regras de Cada Estado

1. **`IDLE`:**
   - Permanece parado na posicao atual por uma duracao entre `1500` ms e `3500` ms (`30` a `70` ticks).
   - Ao expirar o timer, o servidor sorteia um ponto alvo `(tx, 0.0, tz)` dentro do circulo de raio `patrolRadius` (`6.0` u) centrado no `spawnPoint` (`(10.0, 0.0, -10.0)`) e transita para `PATROL`.
2. **`PATROL`:**
   - Desloca-se em linha reta no plano XZ em direcao ao waypoint com velocidade `moveSpeed` (`3.2` u/s = `0.16` u/tick).
   - Atualiza `yaw = atan2(dx, dz)` apontando para a direcao do movimento e envia `ENTITY_POSITION` aos clientes conectados.
   - Ao atingir distancia `<= 0.25` u do waypoint, fixa a posicao no waypoint e retorna para `IDLE`.
3. **`CHASE`:**
   - Acionado quando um jogador com `EntityState.ACTIVE` entra em distancia XZ `<= aggroRadius` (`6.0` u).
   - Move-se em direcao a posicao autoritativa do alvo a `chaseSpeed` (`4.8` u/s = `0.24` u/tick).
   - Se a distancia XZ do Goblin ate o `spawnPoint` ultrapassar `leashRadius` (`16.0` u), ou se o alvo desconectar/deixar de ser `ACTIVE`, limpa o alvo e entra em `RETURN`.
4. **`ATTACK`:**
   - Quando a distancia XZ ate o alvo e `<= attackRange` (`1.8` u), para de avancar, mantem `yaw` voltado ao alvo e executa golpe a cada `attackCooldownMs` (`1500` ms) causando `attackDamage` (`12`).
   - Se o alvo se afastar alem de `1.8` u, retorna para `CHASE`. Se o Goblin estiver alem de `leashRadius`, entra em `RETURN`.
5. **`RETURN`:**
   - Ignora novo aggro durante o retorno (evita kiting infinito).
   - Move-se em direcao ao `spawnPoint` a `returnSpeed` (`6.0` u/s = `0.30` u/tick).
   - Ao chegar em distancia `<= 0.25` u do `spawnPoint`, restaura `hp = maxHp` (`120`) e entra em `IDLE`.
6. **`DEAD`:**
   - Acionado quando `hp <= 0`. O servidor envia `ENTITY_DESPAWN(entityId)` para os clientes e inicia o contador de `respawnSeconds` (`20` s).
   - Ao concluir os `20` s, restaura `hp = maxHp`, posiciona em `spawnPoint` com `EntityState.ACTIVE`, envia `ENTITY_SPAWN` e entra em `IDLE`.

### Corte de Escopo MVP da Sprint 3 vs. Sprint 4
- **Obrigatorio na Sprint 3 (T-03):** Ciclo completo de spawn (`ENTITY_SPAWN`), patrulha autoritativa (`IDLE` <-> `PATROL`) com broadcast de `ENTITY_POSITION` a 20 ticks/s e limpeza (`ENTITY_DESPAWN`). O servidor ja pode modelar todos os 6 estados (`IDLE`, `PATROL`, `CHASE`, `ATTACK`, `RETURN`, `DEAD`) e opcionalmente ativar `CHASE` -> `RETURN` por `leashRadius`.
- **Sprint 4 (Combate):** Aplicacao de `attackDamage` (`12`), reducao de HP, morte (`DEAD`) e respawn automatico apos `20` s quando os pacotes de combate/HP forem adicionados em `mmo-shared`.

---

## 4. Referencia Visual (Apenas Camada Cliente)

- **Asset `.glb` alvo (Sprint 2.5+):** `mobs/goblin_scout.glb`
- **Placeholder Sprint 3 (cubo colorido):** dimensoes `0.8 x 1.3 x 0.8` (largura x altura x profundidade), cor RGB `[0.25, 0.75, 0.25]` (verde Goblin) para contraste imediato com o jogador azul `[0.20, 0.65, 0.95]` e pilares vermelho-terracota `[0.85, 0.35, 0.25]`.

---

## 5. Regra Seal/Unseal (Preparacao Web3)

- **`goblin_scout` (`MONSTER`):** `sealable: false`. Criaturas de mundo geradas pelo servidor nunca podem ser seladas em NFT nem negociadas.
- **Personagens (`PLAYER`, referencia em `data/entities.json`):** `sealable: true`, condicionado no futuro modulo `mmo-web3` a `minLevel: 20`, estado atual `ACTIVE` e fora de combate, migrando o estado persistido para `SEALED` fora do loop de ticks.
- **Drops futuros:** Itens comuns de Goblin serao `sealable: false`; apenas itens raros/unicos definidos em sprints futuras poderao ter `sealable: true` com `UUID` global proprio.
