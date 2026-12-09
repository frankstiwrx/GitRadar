# Executa o jar já empacotado (requer scripts/build.ps1 antes). Argumentos são repassados.
$root = Split-Path $PSScriptRoot -Parent
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$jar = Get-ChildItem (Join-Path $root "target") -Filter "GitRadar-*.jar" | Select-Object -First 1
if (-not $jar) { Write-Error "Jar não encontrado. Execute scripts/build.ps1."; exit 1 }
java "-Dstdout.encoding=UTF-8" "-Dstderr.encoding=UTF-8" -jar $jar.FullName @args
exit $LASTEXITCODE
