$candidatos = @(
    $env:JAVA_HOME

    Get-Command javac.exe -All -CommandType Application -ErrorAction SilentlyContinue | ForEach-Object {
        Split-Path -Parent (Split-Path -Parent $_.Path)
    }

    foreach ($raizRegistro in @('HKLM:\SOFTWARE\JavaSoft\JDK', 'HKCU:\SOFTWARE\JavaSoft\JDK')) {
        Get-ChildItem -LiteralPath $raizRegistro -ErrorAction SilentlyContinue |
            Where-Object { $_.PSChildName -match '^21(?:[.+-]|$)' } |
            ForEach-Object { $_.GetValue('JavaHome') }
    }

    foreach ($raizInstalacion in @(
        "$env:ProgramFiles\Java",
        "$env:ProgramFiles\Eclipse Adoptium",
        "$env:ProgramFiles\Microsoft",
        "$env:ProgramFiles\Amazon Corretto",
        "$env:ProgramFiles\Zulu",
        "$env:USERPROFILE\.jdks"
    )) {
        Get-ChildItem -LiteralPath $raizInstalacion -Directory -ErrorAction SilentlyContinue |
            Sort-Object LastWriteTime -Descending |
            ForEach-Object { $_.FullName }
    }
)

foreach ($candidato in $candidatos) {
    if ([string]::IsNullOrWhiteSpace($candidato)) {
        continue
    }
    $carpeta = Get-Item -LiteralPath $candidato.Trim().Trim('"') -ErrorAction SilentlyContinue
    if (-not $carpeta.PSIsContainer) {
        continue
    }
    $ruta = $carpeta.FullName
    if ((Test-Path -LiteralPath (Join-Path $ruta 'bin\java.exe') -PathType Leaf) -and
        (Test-Path -LiteralPath (Join-Path $ruta 'bin\javac.exe') -PathType Leaf) -and
        (Get-Content -LiteralPath (Join-Path $ruta 'release') -ErrorAction SilentlyContinue) -match '^JAVA_VERSION="21(?:[.+-][^"]*)?"$') {
        return $ruta
    }
}

throw 'No se encontro JDK 21. Instala JDK 21 o configura JAVA_HOME con la carpeta del JDK (sin bin).'
