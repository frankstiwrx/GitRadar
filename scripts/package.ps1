# Gera a distribuição portátil do GitRadar (app-image do jpackage com runtime Java incluído) e o ZIP em dist/.
# Uso: ./scripts/package.ps1            (compila, testa e empacota)
#      ./scripts/package.ps1 -SkipBuild (reaproveita target/ já compilado)
param([switch]$SkipBuild)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Set-Location (Split-Path $PSScriptRoot -Parent)

if (-not $SkipBuild) {
    mvn -B clean verify
    if ($LASTEXITCODE -ne 0) { throw "Build/testes falharam (código $LASTEXITCODE). Empacotamento cancelado." }
}
$jar = Get-ChildItem target -Filter 'GitRadar-*.jar' | Select-Object -First 1
if (-not $jar) { throw 'Jar não encontrado em target/. Execute o build.' }
$version = $jar.BaseName -replace '^GitRadar-', ''
if (-not (Get-Command jpackage -ErrorAction SilentlyContinue)) { throw 'jpackage não encontrado (requer JDK 25).' }

$stage = 'target/package-input'
if (Test-Path $stage) { Remove-Item $stage -Recurse -Force }
New-Item -ItemType Directory -Path "$stage/lib" | Out-Null
Copy-Item $jar.FullName $stage
Copy-Item 'target/lib/*.jar' "$stage/lib"

if (Test-Path 'dist/GitRadar') { Remove-Item 'dist/GitRadar' -Recurse -Force }
New-Item -ItemType Directory -Force -Path 'dist' | Out-Null

# Módulos do runtime: obtidos com jdeps + os exigidos em tempo de execução pelo JavaFX, logging e localização pt-BR.
$modules = 'java.base,java.desktop,java.naming,java.net.http,java.sql,java.logging,java.xml,jdk.jfr,jdk.unsupported,jdk.xml.dom,jdk.localedata'

jpackage --type app-image --name GitRadar --app-version $version `
    --vendor 'GitRadar' --description 'GitHub Analytics desktop' `
    --input $stage --main-jar $jar.Name --main-class com.frankstiwrx.gitradar.Main `
    --icon packaging/gitradar.ico --dest dist --add-modules $modules `
    --add-launcher gitradar-cli=packaging/cli-launcher.properties `
    --java-options '-Dfile.encoding=UTF-8' --java-options '-Dstdout.encoding=UTF-8' --java-options '--enable-native-access=ALL-UNNAMED'
if ($LASTEXITCODE -ne 0) { throw "jpackage falhou (código $LASTEXITCODE)." }

$zip = "dist/GitRadar-$version-portable-win64.zip"
if (Test-Path $zip) { Remove-Item $zip -Force }
Compress-Archive -Path 'dist/GitRadar' -DestinationPath $zip
Write-Host "Distribuição portátil: dist/GitRadar/GitRadar.exe"
Write-Host "ZIP: $zip ($([math]::Round((Get-Item $zip).Length / 1MB, 1)) MB)"
