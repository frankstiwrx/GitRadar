# Arquitetura

Pacote base `com.frankstiwrx.gitradar`:

| Pacote | Responsabilidade |
|---|---|
| `app` | Ponto de entrada, CLI, versão |
| `config` | Caminhos (`AppPaths`), configuração (`ConfigLoader`, `UserConfig`) |
| `api` | Cliente HTTP GitHub (GET, ETag, retry, limites, cancelamento), paginação |
| `model` | Registros imutáveis (perfil, repositório, snapshot, eventos, monitoramento) |
| `service` | Casos de uso: coleta, sincronização, eventos, comparação, monitoramento |
| `analytics` | Cálculos puros (crescimento, atividades, comparação, estatísticas) |
| `storage` | Persistência JSON atômica, backup/restauração |
| `export` | Relatórios CSV/JSON/TXT/Markdown |
| `ui` | JavaFX: views passivas, controllers, componentes, CSS por responsabilidade |

Princípios: UI nunca bloqueia a thread gráfica; lógica fora da UI e testável sem internet; leitura somente; dados externos validados.
