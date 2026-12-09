# Executa o GitRadar a partir do código-fonte. Argumentos extras são repassados à aplicação.
param([Parameter(ValueFromRemainingArguments = $true)] [string[]] $AppArgs)
Set-Location (Split-Path $PSScriptRoot -Parent)
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$env:MAVEN_OPTS = "-Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -Dfile.encoding=UTF-8"
mvn -q -B compile exec:java "-Dexec.args=$($AppArgs -join ' ')"
exit $LASTEXITCODE
