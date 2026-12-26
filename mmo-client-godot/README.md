# mmo-client-godot — Cliente 3D MMORPG (Estilo Lineage 2 / Shaiya / Avatara)

Cliente 3D em **Godot 4** conectado diretamente ao servidor autoritativo **`mmo-server` (Java 21 + Netty)** usando o mesmo protocolo binário (`mmo-shared`).

## Como rodar em 3 passos (Windows)

1. **Baixe o Godot 4 (grátis, ~100 MB, sem instalador):**
   - Acesse https://godotengine.org/download e baixe **Godot Engine 4.3+ (Standard)**.
2. **Inicie o servidor autoritativo Java no terminal:**
   ```powershell
   .\gradlew.bat :mmo-server:run
   ```
3. **Abra o cliente no Godot 4:**
   - Clique em **Importar** -> selecione `mmo-client-godot/project.godot` -> clique em **Importar e Editar** -> aperte **F5 (Play)**!
   - Na tela inicial, clique em **ENTRAR NO SERVIDOR** (ou **EXPLORAR MAPA OFFLINE** para testar o visual sem servidor).

## Como colocar personagens realistas animados do Mixamo (10 segundos!)

O `EntityVisual.gd` já detecta e anima automaticamente qualquer personagem `.glb` (com animações `Idle`, `Run`, `Attack`) que você salvar em `mmo-client-godot/assets/models/`:

- `hero_warrior.glb` — Guerreiro / Paladino
- `hero_arcanist.glb` — Arcanista / Mago
- `hero_blacksmith.glb` — Ferreiro
- `hero_legendary.glb` — Ferreiro Lendário (Overgeared)
- `npc_blacksmith.glb` — NPC Mestre Ferreiro
- `goblin_scout.glb` — Goblin / Rei Goblin *(já incluído!)*

Basta salvar o `.glb` nessa pasta que o Godot 4 carrega o esqueleto e toca as animações reais automaticamente.
