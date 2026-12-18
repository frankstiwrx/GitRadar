# GitRadar

**GitHub Analytics & Connection Monitoring**

A Windows desktop application for exploring GitHub profiles, repositories, programming languages, followers, and activity history.

Um aplicativo desktop para Windows dedicado à análise de perfis, repositórios, linguagens, seguidores e histórico de atividades do GitHub.

**Version:** 1.1.0 | **Platform:** Windows x64 | **Java:** 25 | **Interface:** Português (Brasil), English, Español

**[English](#english) | [Português](#português-brasil)**

---

## English

### About

GitRadar is a desktop application built with Java and JavaFX to help developers understand their GitHub activity and connections.

Analyze public profiles, compare repositories, identify non-mutual connections, and monitor changes over time.

GitRadar uses the official GitHub API for read-only operations. It never automatically follows or unfollows accounts.

### Features

- **Dashboard:** Profile overview, repository statistics, and recent changes.
- **Repositories:** Search, filtering, sorting, and statistics.
- **Languages:** Programming language analysis and visualizations.
- **Connections:** Followers, following, mutual and non-mutual connections.
- **History:** Local snapshots, detected changes, and historical charts.
- **Activity:** Recent public events and growth metrics.
- **Comparison:** Side-by-side GitHub profile analysis.
- **Monitoring:** Manual and periodic synchronization with API rate-limit awareness.
- **Reports:** Export data to CSV, JSON, TXT, and Markdown.
- **Data management:** Local backups, restoration, imports, and history management.
- **Languages:** Português (Brasil), English, and Español, including reports and exports. Change it under **Settings → Idioma / Language**; the change applies immediately and is remembered. Brazilian Portuguese is the default.

### Download and installation

**[GitRadar v1.1.0 - GitHub Releases](../../releases/tag/v1.1.0)**

Two Windows x64 packages are available:

**Windows installer**

Download `GitRadar-1.1.0.exe` and follow the installation instructions.

**Portable version**

Download `GitRadar-1.1.0-portable-win64.zip`, extract the archive, and launch `GitRadar/GitRadar.exe`.

The portable package includes the Java runtime. No separate Java installation is required.

The application also includes `gitradar-cli.exe`, with command-line options such as `--version` and `--help`.

**Requirements:** Windows 10/11 (64-bit) and an internet connection.

**Note:** The executables are not digitally signed. Windows SmartScreen may display a warning.

### Screenshots

Screenshots of the dashboard, connections, history, and other features will be added here.

### Authentication and privacy

GitRadar works without a GitHub token, subject to GitHub API rate limits.

An optional read-only token can increase the available request quota. A token can be supplied through the `GITHUB_TOKEN` environment variable or entered for the current session in Settings.

Session tokens are not saved in application data, logs, backups, or reports.

Application data is stored locally in `%APPDATA%\GitRadar`, or in the directory specified by `GITRADAR_HOME`.

GitRadar uses read-only GitHub API requests and does not send collected data to an additional analytics service.

### Limitations

- Windows x64 only.
- Application interface currently available in Brazilian Portuguese.
- Periodic monitoring requires GitRadar to remain running.
- Historical changes are detected between snapshots, not necessarily at the exact moment they occur.
- GitHub API limits and public event availability apply.

---

## Português (Brasil)

### Sobre o projeto

O GitRadar é uma aplicação desktop desenvolvida em Java e JavaFX para facilitar a análise de perfis e atividades no GitHub.

Com ele, é possível explorar repositórios, analisar linguagens de programação, identificar conexões não mútuas, comparar perfis e acompanhar alterações ao longo do tempo.

O GitRadar utiliza a API oficial do GitHub exclusivamente para leitura. O aplicativo não segue nem deixa de seguir contas automaticamente.

### Funcionalidades

- **Dashboard:** Resumo do perfil, estatísticas e alterações recentes.
- **Repositórios:** Busca, filtros, ordenação e estatísticas.
- **Linguagens:** Análise de linguagens de programação e gráficos.
- **Conexões:** Seguidores, seguindo, conexões mútuas e não mútuas.
- **Histórico:** Snapshots locais, alterações detectadas e gráficos de evolução.
- **Atividades:** Eventos públicos recentes e métricas de crescimento.
- **Comparação:** Análise de perfis lado a lado.
- **Monitoramento:** Sincronização manual e periódica, respeitando os limites da API.
- **Relatórios:** Exportação em CSV, JSON, TXT e Markdown.
- **Gerenciamento de dados:** Backups, restauração, importação e gerenciamento do histórico.
- **Idiomas:** Português (Brasil), English e Español, inclusive nos relatórios e exportações. Altere em **Configurações → Idioma / Language**; a mudança vale na hora e fica salva. O padrão é o português do Brasil.

### Download e instalação

**[Baixar GitRadar v1.1.0](../../releases/tag/v1.1.0)**

Estão disponíveis duas formas de distribuição:

**Instalador Windows**

Baixe `GitRadar-1.1.0.exe` e siga as instruções de instalação.

**Versão portátil**

Baixe `GitRadar-1.1.0-portable-win64.zip`, extraia o arquivo e execute `GitRadar/GitRadar.exe`.

O pacote já inclui o runtime Java. Não é necessário instalar o Java separadamente.

O aplicativo também inclui `gitradar-cli.exe`, com opções de linha de comando como `--version` e `--help`.

**Requisitos:** Windows 10/11 de 64 bits e conexão com a internet.

**Observação:** Os executáveis não possuem assinatura digital. O Windows SmartScreen pode apresentar um aviso de segurança.

### Capturas de tela

Em breve, serão adicionadas capturas do dashboard, conexões, histórico e demais funcionalidades.

### Autenticação e privacidade

O GitRadar funciona sem autenticação, respeitando os limites da API do GitHub.

Opcionalmente, é possível utilizar um token somente leitura por meio da variável de ambiente `GITHUB_TOKEN` ou informá-lo temporariamente nas configurações.

Tokens fornecidos para a sessão não são armazenados nos dados da aplicação, logs, backups ou relatórios.

Os dados ficam armazenados localmente em `%APPDATA%\GitRadar`, ou no diretório definido por `GITRADAR_HOME`.

O aplicativo utiliza requisições de leitura à API oficial do GitHub e não envia os dados coletados a serviços adicionais de análise.

### Limitações

- Disponível somente para Windows x64.
- Interface em português brasileiro.
- O monitoramento periódico funciona enquanto o aplicativo estiver aberto.
- Alterações históricas são detectadas entre coletas, não necessariamente no instante exato em que aconteceram.
- Sujeito aos limites e à disponibilidade dos dados públicos da API do GitHub.

---

## Development / Desenvolvimento

### Technologies / Tecnologias

- Java 25
- JavaFX
- Maven
- GitHub REST API
- PowerShell
- jpackage
- WiX Toolset (Windows installer)

### Build from source / Compilar pelo código-fonte

Requirements: JDK 25 and Maven 3.9+.

Requisitos: JDK 25 e Maven 3.9+.

```powershell
# Run the application / Executar
./scripts/run.ps1

# Build and tests / Compilação e testes
./scripts/build.ps1

# Tests only / Somente testes
./scripts/test.ps1

# Portable package / Pacote portátil
./scripts/package.ps1

# Windows installer / Instalador Windows
./scripts/installer.ps1
```

The installer script requires a compatible WiX Toolset installation.

O script do instalador requer uma instalação compatível do WiX Toolset.

### Local data / Dados locais

The application uses `%APPDATA%\GitRadar` or `GITRADAR_HOME`.

O aplicativo utiliza `%APPDATA%\GitRadar` ou `GITRADAR_HOME`.

### Version

**GitRadar v1.1.0**

Developed by **frankstiwrx**.
