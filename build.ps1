# Script de compilation et génération du JAR autonome (ReservationApp.jar)
$ErrorActionPreference = "Stop"

$jdkBin = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot\bin"
if (-not (Test-Path $jdkBin)) {
    $javac = Get-Command javac.exe -ErrorAction SilentlyContinue
    if ($javac) {
        $jdkBin = Split-Path $javac.Source
    } else {
        throw "JDK introuvable. Installez JDK 21 ou mettez à jour `$jdkBin."
    }
}

if (Test-Path "out") { Remove-Item "out" -Recurse -Force }
if (Test-Path "build_jar") { Remove-Item "build_jar" -Recurse -Force }
New-Item -ItemType Directory -Force -Path "out","build_jar" | Out-Null

$sources = Get-ChildItem -Path "src" -Filter "*.java" -Recurse | ForEach-Object { $_.FullName }
& "$jdkBin\javac.exe" -encoding UTF-8 -cp "lib\*" -d "out" $sources

Push-Location "build_jar"
Get-ChildItem "..\lib\*.jar" | ForEach-Object {
    & "$jdkBin\jar.exe" xf $_.FullName
}
Remove-Item "META-INF\*.SF","META-INF\*.DSA","META-INF\*.RSA" -ErrorAction SilentlyContinue
Pop-Location

Copy-Item -Path "out\*" -Destination "build_jar" -Recurse -Force
"Manifest-Version: 1.0`nMain-Class: AppLauncher`n" | Out-File -FilePath "MANIFEST.MF" -Encoding ASCII
& "$jdkBin\jar.exe" cfm "ReservationApp.jar" "MANIFEST.MF" -C "build_jar" .

Remove-Item "build_jar" -Recurse -Force
Remove-Item "MANIFEST.MF" -Force

& "$jdkBin\java.exe" -cp "ReservationApp.jar" db.DatabaseExporter "database\ReservationDB.sql"
Write-Host "Build terminé : ReservationApp.jar et database\ReservationDB.sql générés."
