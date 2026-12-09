# Executa apenas os testes automatizados.
Set-Location (Split-Path $PSScriptRoot -Parent)
mvn -B test
