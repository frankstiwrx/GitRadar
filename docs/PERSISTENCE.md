# Persistência

Tudo em JSON UTF-8 sob `%APPDATA%\GitRadar` (ou `GITRADAR_HOME`), gravado de forma atômica (arquivo temporário + renomeação).

- `history/<perfil>/snapshots/*.json` — um arquivo por coleta (esquema 1, compatível com a v0.8.0; campos desconhecidos são ignorados).
- `history/<perfil>/events.json` — eventos derivados dos snapshots.
- `history/failures/` — falhas de sincronização.
- `monitor.json` — configurações de monitoramento.
- `backups/` — backups ZIP (automático diário, máx. 5; cópias `pre-restore-*` e `pre-delete-*`).

Arquivos corrompidos são ignorados e preservados; nunca sobrescrevem dados válidos.

## Backup

ZIP com `manifest.json`, `monitor.json` e `history/`. Nunca contém configuração, logs, token ou cache. A restauração valida tudo em área temporária (lista de nomes permitidos, proteção contra zip-slip, limites de 64 MB por entrada / 512 MB total, esquema e ids) antes de tocar nos dados e guarda uma cópia dos dados atuais. *Restaurar* substitui; *Importar* só acrescenta o que não existe.
