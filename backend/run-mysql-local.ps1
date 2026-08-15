$configPath = Join-Path $PSScriptRoot '.env.local.ps1'
if (-not (Test-Path -LiteralPath $configPath)) {
    throw "Missing local configuration: $configPath"
}

. $configPath

if ([string]::IsNullOrWhiteSpace($env:ONTOLOGY_DB_NAME)) {
    throw 'ONTOLOGY_DB_NAME is not configured. Select the intended database before enabling Flyway.'
}

$jdkPath = 'C:\Program Files\Java\jdk-21.0.12'
if (-not (Test-Path -LiteralPath $jdkPath)) {
    throw "Java 21 not found: $jdkPath"
}

$env:JAVA_HOME = $jdkPath
$env:Path = "$jdkPath\bin;$env:Path"
$env:PORT = if ($env:PORT) { $env:PORT } else { '18080' }

Push-Location $PSScriptRoot
try {
    mvn -s ..\.mvn\settings.xml "-Dspring-boot.run.profiles=mysql" spring-boot:run
} finally {
    Pop-Location
}
