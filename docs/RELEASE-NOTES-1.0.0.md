# GitRadar 1.0.0

Aplicativo desktop (Windows 64 bits) para analisar perfis públicos do GitHub, com todos os dados guardados localmente.

## Funcionalidades
Dashboard, repositórios, linguagens, conexões (seguidores/seguindo/mútuas/não retribuídas), histórico com detecção de alterações, atividades e crescimento, comparação de perfis, monitoramento periódico com notificações internas, relatórios (CSV, JSON, TXT, Markdown) e configurações (token de sessão, perfil padrão, cache, backup/restauração/importação, exclusão controlada do histórico).

## Tecnologias
Java 25, JavaFX 25, Maven, Jackson, SLF4J/Logback, JUnit 5; empacotamento com jpackage e WiX.

## Requisitos
Windows 10/11 64 bits. O runtime Java já vem incluído. Para compilar: JDK 25 e Maven 3.9+.

## Instalação
- **Portátil:** extraia `GitRadar-1.0.0-portable-win64.zip` e execute `GitRadar\GitRadar.exe`.
- **Instalador:** execute `GitRadar-1.0.0.exe` (instalação por usuário, sem administrador; atalho no menu Iniciar; atalho opcional na área de trabalho; desinstalação pelo Windows). Dados em `%APPDATA%\GitRadar` são preservados em atualizações e desinstalações. Sem início automático e sem serviços.
- **Assinatura:** os executáveis não são assinados digitalmente; o Windows SmartScreen pode exibir um aviso ("Mais informações" → "Executar assim mesmo").

## Utilização
Informe um username no Dashboard, use *Sincronizar* para criar snapshots e explore as demais telas. Monitoramento começa pausado.

## Token (opcional)
Sem token: 60 requisições/hora. Com `setx GITHUB_TOKEN "seu_token"` (somente leitura) e reinício: 5.000/hora. Também é possível usar o token só na sessão em *Configurações*; nunca é gravado.

## Armazenamento e privacidade
Dados em `%APPDATA%\GitRadar` (ou `GITRADAR_HOME`). A API é consultada somente com GET; nada é enviado a terceiros. Backups não incluem token, logs ou cache.

## Limitações conhecidas
Eventos públicos limitados (~30 dias/300 itens); monitoramento só com o app aberto; sem bandeja do sistema; apenas pt-BR; apenas Windows; avisos inofensivos do JavaFX no console (classpath, sem JPMS).
