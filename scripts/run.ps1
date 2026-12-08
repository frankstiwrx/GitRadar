# Executa o GitRadar a partir do código-fonte. Argumentos extras são repassados à aplicação.
param([Parameter(ValueFromRemainingArguments = $true)] [string[]] $AppArgs)
Set-Location (Split-Path $PSScriptRoot -Parent)
$env:JAVA_TOOL_OPTIONS = "-Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8"
mvn -q -B compile exec:java "-Dexec.args=$($AppArgs -join ' ')"
