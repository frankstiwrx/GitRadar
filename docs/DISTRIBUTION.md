# Distribuição

- `./scripts/package.ps1` gera `dist/GitRadar/` (app-image do `jpackage` com runtime Java incluído, ícone próprio, `GitRadar.exe` e `gitradar-cli.exe`) e o ZIP portátil.
- Runtime: lista fixa de módulos (`java.base`, `java.desktop`, `java.net.http`, ...) a partir de `jdeps`. O projeto continua no classpath (JavaFX sem módulos), por isso emite avisos inofensivos de "Unsupported JavaFX configuration"; migrar para módulos JPMS foi avaliado e adiado para não forçar mudança arquitetural.
- `./scripts/installer.ps1` gera o instalador EXE (menu Iniciar, atalho opcional, desinstalação pelo Windows, UUID de atualização fixo, dados pessoais preservados, sem início automático). Requer o WiX Toolset, que o script **não instala**.
- Sem assinatura digital: o SmartScreen pode avisar. `dist/` não é versionado.
- Ícone: `packaging/IconGenerator.java` gera `gitradar.ico` (7 resoluções) e os PNGs da janela.
