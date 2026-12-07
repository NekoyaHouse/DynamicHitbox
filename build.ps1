param([Parameter(ValueFromRemainingArguments)] [string[]] $GradleArgs)

$tools = Join-Path $HOME 'Desktop/MineCarftBuild/Tools'
if (Test-Path "$tools/gradle-home") {
    if (-not $env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME = "$tools/gradle-home" }
    if (Test-Path "$tools/truststore.p12") {
        $env:JAVA_TOOL_OPTIONS += " `"-Djavax.net.ssl.trustStore=$tools/truststore.p12`" -Djavax.net.ssl.trustStorePassword=changeit -Djavax.net.ssl.trustStoreType=PKCS12"
    }
}

$mods = Join-Path $HOME 'Desktop/Minecarft/.minecraft/versions/BlockOffensive-2.0/mods'
$localMods = @()
foreach ($entry in @{ taczJar = 'tacz-1.20.1-1.1.8-hotfix2.jar'; kffJar = 'kotlinforforge-4.12.0-all.jar' }.GetEnumerator()) {
    $path = Join-Path $mods $entry.Value
    if (Test-Path $path) { $localMods += "-P$($entry.Key)=$path" }
}
if (-not $GradleArgs) { $GradleArgs = @('build') }
& "$PSScriptRoot/gradlew.bat" --project-dir $PSScriptRoot @localMods @GradleArgs
exit $LASTEXITCODE
