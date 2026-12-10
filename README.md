# GitRadar

Plataforma desktop pessoal de **GitHub Analytics**: análise de perfis, repositórios, linguagens,
conexões e métricas históricas, com armazenamento local e sem dependência de serviços pagos.

> Versão atual: **v0.8.0** — dashboard, repositórios, linguagens, conexões, histórico local de snapshots e
> detecção de alterações de conexões (sincronização manual). Próximas entregas: veja `docs/ROADMAP.md`.

## Requisitos

- JDK 25 (o projeto compila com `release 25`)
- Maven 3.9+
- Windows (plataforma principal)

## Compilar e testar

```powershell
./scripts/build.ps1     # mvn clean verify
./scripts/test.ps1      # apenas testes
```

## Executar

```powershell
./scripts/run.ps1                     # abre a interface gráfica (via Maven)
./scripts/gitradar.ps1                # abre o jar empacotado (após o build)
./scripts/gitradar.ps1 --version      # comandos de terminal: --version --help --user <login> --diagnose
```

## Configuração

Os dados pessoais ficam **fora do repositório**:

1. `GITRADAR_HOME`, se definida;
2. `%APPDATA%\GitRadar`;
3. `~/.gitradar`.

Nessa pasta: `logs/` (logs rotativos), `history/` (snapshots, falhas de sincronização e eventos, por perfil) e `config.properties` (opcional, sobrescreve
`src/main/resources/config/defaults.properties`).

Autenticação opcional na API do GitHub: defina a variável de ambiente `GITHUB_TOKEN`
(token somente leitura). O token nunca é gravado em arquivos nem registrado em logs.

## Estrutura

Pacote base `com.frankstiwrx.gitradar`: `app` (inicialização), `config`, `exception`;
os demais pacotes (`api`, `model`, `service`, `storage`, `ui`...) surgem conforme as entregas.

## Histórico e alterações de conexões

- **Sincronizar agora** (Dashboard ou Histórico) coleta perfil, seguidores, seguindo e repositórios e grava um snapshot
  em `history/<id do perfil>/snapshots/`. Cada conjunto tem seu estado: completo, suspeito, parcial, com falha ou não coletado.
- Listas parciais ou suspeitas **não** são guardadas nem usadas para detectar alterações.
- A primeira coleta completa é só a referência inicial. Alterações são detectadas ao comparar coletas completas
  consecutivas, por id numérico. Os horários mostrados são os das coletas, não os dos fatos.
- Gravações são atômicas; arquivos inválidos são ignorados e preservados sem alteração.
- Os dados de `history/` são pessoais e nunca devem ser versionados.
