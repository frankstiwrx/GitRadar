# Roadmap / checkpoint

| Entrega | Versão | Estado |
|---|---|---|
| 01 Fundação | v0.1.0 | concluída |
| 02 API do GitHub | v0.2.0 | concluída (48 testes; consulta real a frankstiwrx validada) |
| 03 Interface e dashboard | v0.3.0 | implementada; **aguarda homologação visual do proprietário** |
| 04 Repositórios | v0.4.0 | concluída (tela, filtros, ordenação, agregação; testes) |
| 05 Linguagens | v0.5.0 | concluída (repos por linguagem principal, bytes sob demanda com cache/limite/cancelamento) |
| 06 Conexões | v0.6.0 | concluída (categorias por conjuntos de ids, busca, ordenação, exportação CSV/JSON) |
| 07 Persistência e histórico | v0.7.0 | concluída (snapshots JSON atômicos, completude por conjunto, comparação, tela Histórico) |
| 08 Detecção de alterações | v0.8.0 | concluída (eventos neutros por id, padrão só com sequência registrada, exportação, dashboard e histórico) |
| 09 Atividades e crescimento | v0.9.0 | concluída (eventos públicos, variações absolutas/percentuais, períodos, comparação entre períodos) |
| 10 Comparação de perfis | v0.10.0 | concluída (2+ perfis, critérios equivalentes, conexões em comum opcionais, exportação) |
| 11 Monitoramento periódico | v0.11.0 | concluída (agendador com orçamento de API, pausa/retomada, notificações internas; sem bandeja do sistema) |
| 12 Exportação e relatórios | v0.12.0 | concluída (CSV/JSON/TXT/Markdown unificados, central de relatórios, copiar resumo) |
| 13 Configurações e segurança | v0.13.0 | concluída (backup/restauração validados, importação, exclusão confirmada, token só de sessão) |
| 14 Estabilização e distribuição | v1.0.0 | concluída (pacote portátil; instalador pendente de WiX) |

## Notas de ambiente
- JDK instalado: 25 (o pom original já usava `release 25`; mantido em vez de 21).
- O pom original apontava `exec.mainClass` para uma classe inexistente (`GitRadar`); corrigido para `Main`.
- JavaFX será adicionado na entrega 03.

## Checkpoint v0.3.0
- Entrega 02: cliente HTTP somente leitura (paginação, limites, ETag, cancelamento, origem confiável), serviço `GitHubService`. Veja `docs/API.md`.
- Entrega 03: JavaFX 25.0.5; janela com menu lateral, dashboard de perfil, painel de limite da API, estados vazio/carregando/erro.
  CSS em `src/main/resources/css` (theme, scrollbars, layout, sidebar, cards, buttons, inputs, dashboard).
  `ProfileSearch` (pacote `service`) garante que só a pesquisa mais recente entrega resultado.
- Menu: Repositórios, Linguagens, Conexões e Histórico aparecem desabilitados ("Em breve"); não há páginas falsas.
- Próximo: Entrega 04 (análise de repositórios, v0.4.0). A homologação visual deve ser feita antes.
- `github.defaultUsername` agora é vazio por padrão (definir em `%APPDATA%\GitRadar\config.properties`).

## Avisos do JavaFX
- Executando pelo classpath, o JavaFX emite "Unsupported JavaFX configuration" e avisos de acesso nativo restrito. São inofensivos.
- Para empacotamento futuro: usar `jlink`/`jpackage` com módulos JavaFX no module path (sem migração agora), ou `--enable-native-access=javafx.graphics`.
