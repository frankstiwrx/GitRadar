# GitRadar

Plataforma desktop pessoal de **GitHub Analytics**: análise de perfis, repositórios, linguagens,
conexões e métricas históricas, com armazenamento local e sem dependência de serviços pagos.

> Versão atual: **v0.3.0** — consulta de perfis públicos com dashboard em JavaFX. Demais módulos
> (repositórios, linguagens, conexões, histórico...) chegam nas próximas entregas (veja `docs/ROADMAP.md`).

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

Nessa pasta: `logs/` (logs rotativos) e `config.properties` (opcional, sobrescreve
`src/main/resources/config/defaults.properties`).

Autenticação opcional na API do GitHub: defina a variável de ambiente `GITHUB_TOKEN`
(token somente leitura). O token nunca é gravado em arquivos nem registrado em logs.

## Estrutura

Pacote base `com.frankstiwrx.gitradar`: `app` (inicialização), `config`, `exception`;
os demais pacotes (`api`, `model`, `service`, `storage`, `ui`...) surgem conforme as entregas.
