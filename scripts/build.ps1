# Compila, executa os testes e empacota o GitRadar (target/GitRadar-<versão>.jar + target/lib).
Set-Location (Split-Path $PSScriptRoot -Parent)
mvn -B clean verify
