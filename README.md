# GitRadar

Aplicativo desktop (Windows) de análise de perfis públicos do GitHub: repositórios, linguagens, seguidores, histórico local com detecção de alterações, atividades, comparação de perfis, monitoramento periódico e relatórios. Todos os dados ficam no seu computador; a API do GitHub é usada somente para leitura.

## Funcionalidades

- **Dashboard** com resumo do perfil, repositórios e alterações recentes.
- **Repositórios** e **Linguagens**: filtros, ordenação, estatísticas e gráficos.
- **Conexões**: seguidores, seguindo, mútuas e quem não retribui (somente análise; o app nunca segue/deixa de seguir).
- **Histórico**: snapshots locais, eventos detectados entre coletas e gráficos de evolução.
- **Atividades e crescimento**: eventos públicos recentes e métricas por período.
- **Comparar** perfis lado a lado.
- **Monitoramento**: sincronização manual ou periódica, pausa/retomada, notificações internas, respeito ao limite da API.
- **Relatórios**: exportação em CSV, JSON, TXT e Markdown, ou cópia do resumo.
- **Configurações**: token opcional de sessão, perfil padrão, cache, backup/restauração/importação e exclusão controlada do histórico.

## Requisitos

- Para usar o pacote portátil: Windows 10/11 64 bits (o runtime Java já vem incluído).
- Para compilar: JDK 25 e Maven 3.9+.

## Instalação e execução

Pacote portátil: extraia `GitRadar-<versão>-portable-win64.zip` e execute `GitRadar/GitRadar.exe`. `gitradar-cli.exe` oferece a linha de comando (`--version`, `--help`).

A partir do código-fonte:

```powershell
./scripts/run.ps1
```

O executável não é assinado digitalmente: o Windows SmartScreen pode exibir um aviso na primeira execução ("Mais informações" → "Executar assim mesmo").

## Autenticação (opcional)

O GitRadar funciona sem token (60 requisições/hora). Para 5.000/hora defina um token somente leitura:

```powershell
setx GITHUB_TOKEN "seu_token"
```

Reinicie o aplicativo. Também é possível informar o token apenas para a sessão em *Configurações*; ele nunca é gravado em disco, logs, backups ou relatórios.

## Armazenamento local

Pasta de dados: `%APPDATA%\GitRadar` (ou o caminho em `GITRADAR_HOME`). Contém `history/` (snapshots, eventos, falhas), `monitor.json`, `config.properties` (opcional), `logs/` e `backups/`. Desinstalar ou atualizar o app não apaga esses dados.

## Limites da API e privacidade

Somente requisições GET a `api.github.com`, com cache por ETag, tentativas limitadas e respeito ao horário de renovação do limite. Nenhum dado é enviado a serviços externos. Dados da API são tratados como não confiáveis.

## Desenvolvimento

```powershell
./scripts/build.ps1     # mvn clean verify (compila + testes + jar)
./scripts/test.ps1      # somente testes
./scripts/package.ps1   # pacote portátil em dist/ (jpackage, runtime incluído)
./scripts/installer.ps1 # instalador EXE (requer WiX Toolset)
```

Mais detalhes em [docs/](docs/): `ARCHITECTURE.md`, `API.md`, `PERSISTENCE.md`, `MONITORING.md`, `DISTRIBUTION.md`, `LIMITATIONS.md`, `CHANGELOG.md`, `RELEASE-NOTES-1.0.0.md` e `ROADMAP.md`.
