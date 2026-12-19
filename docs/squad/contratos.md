# Contratos Tecnicos de Rede e Dados - mmo-java

Dono exclusivo de alteracao: `mmo-tech-lead`.
Consumidores obrigatorios: `mmo-server-engineer`, `mmo-client-engine`, `mmo-qa-security`, `mmo-web3-architect`.

## Regras Globais de Contrato
- Todo pacote binario em `mmo-shared` deve rejeitar `Float.NaN`, `Float.POSITIVE_INFINITY`, `Float.NEGATIVE_INFINITY`, campos nulos e tamanhos fora do limite.
- Toda entidade persistivel ou negociavel usa `UUID` global (128 bits / 16 bytes) e campo de estado explicito (`ACTIVE`, `SEALED`, `BANNED`).
- Formato de frame na rede (Big-Endian): `[4 bytes: bodyLength] [1 byte: opcode] [N bytes: payload]`.
- Nenhum campo pode ser adicionado no servidor ou cliente sem registro previo neste documento.

## Enums Globais (`com.mmo.shared.model`)

### EntityType (1 byte)
- `0x01` = `PLAYER` (Personagem controlado por jogador)
- `0x02` = `MONSTER` (Criatura/Mob hostil ou neutro gerenciado por IA autoritativa, ex: Goblin)
- `0x03` = `NPC` (Personagem nao-jogavel estatico ou dialogavel, ex: Ferreiro)
- `0x04` = `RESOURCE_NODE` (Recurso coletavel no mapa aberto, ex: Veio de Aco Sombrio)

### EntityState (1 byte)
- `0x01` = `ACTIVE` (Entidade ativa e interagivel no mundo)
- `0x02` = `SEALED` (Entidade selada para negociacao NFT no modulo Web3; imutavel no jogo)
- `0x03` = `BANNED` (Entidade suspensa/bloqueada administrativamente)

---

## Catalogo de Pacotes Binarios (`com.mmo.shared.protocol`)

| Opcode | Nome do Pacote | Direcao | Formato do Payload (Big-Endian) | Validacoes Obrigatorias | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `0x01` | `HANDSHAKE` | C -> S | `int protocolVersion`, `short nameLen`, `byte[] nameBytes (UTF-8)` | `protocolVersion > 0`, `clientName` nao nulo e nao vazio, max 32 bytes UTF-8. | CONCLUIDO |
| `0x02` | `MOVE_REQUEST` | C -> S | `float targetX`, `float targetY`, `float targetZ` | Rejeitar `NaN` e `Infinity`. Coordenadas de destino solicitadas pelo cliente. | CONCLUIDO |
| `0x03` | `ENTITY_POSITION` | S -> C | `long uuidMostSig`, `long uuidLeastSig`, `float x`, `float y`, `float z`, `float yaw` | `UUID` nao nulo, floats finitos. Broadcast autoritativo de posicao e orientacao. | CONCLUIDO |
| `0x04` | `CHAT_MESSAGE` | C <-> S | `short senderLen`, `byte[] senderBytes`, `short msgLen`, `byte[] msgBytes` | Textos nao nulos e nao vazios; `sender` max 32 bytes, `message` max 256 bytes. | CONCLUIDO |
| `0x05` | `LOGIN_SUCCESS` | S -> C | `long uuidMostSig`, `long uuidLeastSig`, `float spawnX`, `float spawnY`, `float spawnZ`, `float spawnYaw`, `long serverTick` | `playerEntityId` nao nulo, floats finitos, `serverTick >= 0`. Confirma entrada do player. | CONCLUIDO |
| `0x10` | `ENTITY_SPAWN` | S -> C | `long uuidMostSig`, `long uuidLeastSig`, `byte entityType`, `short nameLen`, `byte[] nameBytes`, `float x`, `float y`, `float z`, `float yaw`, `byte state` | `UUID` nao nulo, `entityType` valido, `state` valido, `name` max 32 bytes, floats finitos. | CONCLUIDO |
| `0x11` | `ENTITY_DESPAWN` | S -> C | `long uuidMostSig`, `long uuidLeastSig` | `UUID` nao nulo. Notifica saida ou morte da entidade no mapa. | CONCLUIDO |
| `0x20` | `ATTACK_REQUEST` | C -> S | `long targetUuidMostSig`, `long targetUuidLeastSig`, `short skillId` | `targetEntityId` nao nulo, `skillId >= 0` (`0` = ataque basico). Cliente envia apenas intencao; alcance, cooldown e dano sao 100% autoritativos no servidor. | CONCLUIDO |
| `0x21` | `ENTITY_VITALS` | S -> C | `long uuidMostSig`, `long uuidLeastSig`, `int currentHp`, `int maxHp` | `entityId` nao nulo, `maxHp > 0`, `0 <= currentHp <= maxHp`. Sincroniza HP autoritativo no spawn, dano, reset/leash ou respawn. | CONCLUIDO |
| `0x22` | `COMBAT_HIT` | S -> C | `long attackerUuidMostSig`, `long attackerUuidLeastSig`, `long targetUuidMostSig`, `long targetUuidLeastSig`, `short skillId`, `int damage`, `int targetRemainingHp` | `attackerEntityId` e `targetEntityId` nao nulos, `skillId >= 0`, `damage >= 0`, `targetRemainingHp >= 0`. Notifica evento visual de golpe/dano. | CONCLUIDO |
| `0x23` | `INTERACT_REQUEST` | C -> S | `long targetUuidMostSig`, `long targetUuidLeastSig` | `targetEntityId` nao nulo. Intencao de minerar `RESOURCE_NODE` ou refinar arma no `NPC` Ferreiro; alcance, cooldown e RNG sao 100% autoritativos no servidor. | CONCLUIDO |
| `0x24` | `PLAYER_PROGRESSION` | S -> C | `int combatLevel`, `int combatKills`, `int miningLevel`, `int miningCount`, `int oreBalance`, `int weaponRefineLevel`, `int totalAttackDamage`, `byte skillCount`, `short[skillCount] unlockedSkillIds` | `combatLevel > 0`, `miningLevel > 0`, `totalAttackDamage > 0`, contadores `>= 0`, `skillCount` entre `0..32`, cada `skillId >= 0`. Sincroniza maestrias, minerio, refino e skills despertadas. | CONCLUIDO |
