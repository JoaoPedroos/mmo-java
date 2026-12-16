# Projeto: mmo-java

MMORPG 3D em Java 21 inspirado em Lineage 2 e Shaiya, com arquitetura modular (Gradle monorepo) e engine 3D propria enxuta (filosofia MVP-First).

## Estado Atual
- Sprint 1 (Concluida): estrutura Gradle multi-modulo e protocolo binario em `mmo-shared` com testes unitarios.
- Sprint 2 (Concluida): engine cliente em `mmo-client` com LWJGL 3 (OpenGL 3.3 Core), JOML, camera orbital, grid/caixas 3D e movimentacao WASD validada.
- Proxima etapa: Sprint 3 (`mmo-server` autoritativo em Netty com loop fixo de 20 ticks/s) ou Sprint 2.5 (carregamento de modelos `.glb` via `lwjgl-assimp` + `lwjgl-stb` apenas na camada visual, sem logica no cliente).

## Decisoes de Arquitetura
- Servidor 100% autoritativo: IA de mobs, HP, combate, drops e inventario ficam exclusivamente no `mmo-server`. O `mmo-client` apenas envia inputs e renderiza o estado recebido.
- Preparacao para NFT futuro (modelo Seal/Unseal para venda de personagens e itens especiais, sem token inflacionario):
  - Usar `UUID` global em personagens e itens negociaveis.
  - Manter estado explicito (`ACTIVE`, `SEALED`, `BANNED`) nas entidades persistidas.
  - Integracao Web3 futura ficara em modulo separado (`mmo-web3` com Web3j, assincrono, fora do loop de ticks).
- Mapas e assets: preferencia por arquivos `.glb` (Blender/Mixamo) e configuracoes de mundo/spawns em JSON compartilhavel entre cliente e servidor.

## Regras de Engenharia
- Testes JUnit 5 sempre em `src/test/java` (nunca em `src/main/java`).
- Evitar alocacoes desnecessarias dentro do loop de renderizacao e do tick do servidor.
- Sempre rodar `.\gradlew.bat test` apos criar ou alterar codigo para confirmar que compila e passa nos testes.
- Trabalhar por sprints curtas e testaveis.