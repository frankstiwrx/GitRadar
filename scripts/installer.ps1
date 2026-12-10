# Gera o instalador Windows (EXE) a partir da distribuição portátil. Requer o WiX Toolset no PATH (3.x: candle/light; 4+: dotnet tool 'wix').
# O script NÃO instala o WiX; apenas informa quando ele não existe. Uso: ./scripts/installer.ps1
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Set-Location (Split-Path $PSScriptRoot -Parent)

$dotnetTools = Join-Path $env:USERPROFILE '.dotnet\tools'
if ((Test-Path $dotnetTools) -and ($env:Path -notlike "*$dotnetTools*")) { $env:Path += ";$dotnetTools" }
if (-not (Test-Path 'dist/GitRadar/GitRadar.exe')) { throw 'Execute antes ./scripts/package.ps1 para gerar dist/GitRadar.' }
$wix3 = (Get-Command candle.exe -ErrorAction SilentlyContinue) -and (Get-Command light.exe -ErrorAction SilentlyContinue)
$wix4 = Get-Command wix.exe -ErrorAction SilentlyContinue
if (-not ($wix3 -or $wix4)) {
    Write-Host 'WiX Toolset não encontrado no PATH.' -ForegroundColor Yellow
    Write-Host 'O instalador depende do WiX (https://wixtoolset.org). Instale-o manualmente e execute este script novamente.'
    Write-Host 'A distribuição portátil em dist/GitRadar continua válida.'
    exit 2
}
$jar = Get-ChildItem target -Filter 'GitRadar-*.jar' | Select-Object -First 1
$version = $jar.BaseName -replace '^GitRadar-', ''
# UUID fixo: permite que novas versões atualizem a instalação anterior (dados em %APPDATA%\GitRadar são preservados).
jpackage --type exe --app-image dist/GitRadar --name GitRadar --app-version $version --vendor 'GitRadar' `
    --icon packaging/gitradar.ico --dest dist --win-menu --win-shortcut-prompt --win-dir-chooser --win-per-user-install `
    --win-upgrade-uuid '8d3f5c52-4c1a-4d8e-9a57-2f1b6e0c7a11'
if ($LASTEXITCODE -ne 0) { throw "jpackage falhou (código $LASTEXITCODE)." }
Write-Host "Instalador gerado em dist/ (GitRadar-$version.exe)"
