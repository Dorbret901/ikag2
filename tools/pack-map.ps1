# Puts YOUR OWN copy of the map inside YOUR OWN mod JAR, on this computer only.
# The map's author (basverhagen) does not allow uploading it: never share the PRIVATE jar.
param([string]$Jar, [string]$Map, [string]$Out)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$here = Split-Path -Parent $MyInvocation.MyCommand.Path

if (-not $Jar) {
    $Jar = Get-ChildItem -Path $here -Filter 'underworld-*.jar' |
        Where-Object { $_.Name -notmatch '(sources|PRIVATE)' } |
        Sort-Object LastWriteTime | Select-Object -Last 1 -ExpandProperty FullName
}
if (-not $Map) { $Map = Get-ChildItem -Path $here -Filter '*.zip' | Select-Object -First 1 -ExpandProperty FullName }
if (-not $Jar) { throw "Taruh underworld-*.jar (bukan -sources) di folder $here" }
if (-not $Map) { throw "Taruh ZIP map Midtown di folder $here" }
$Jar = (Resolve-Path $Jar).Path
$Map = (Resolve-Path $Map).Path
if (-not $Out) { $Out = $Jar -replace '\.jar$', '-PRIVATE.jar' }

$source = [System.IO.Compression.ZipFile]::OpenRead($Map)
try {
    $first = $source.Entries | Where-Object { $_.FullName -match '(^|/)region/r\.-?\d+\.-?\d+\.mca$' } | Select-Object -First 1
    if (-not $first) { throw "ZIP ini tidak berisi folder region (bukan map Minecraft): $Map" }
    $root = $first.FullName -replace 'region/[^/]+$', ''

    Copy-Item -LiteralPath $Jar -Destination $Out -Force
    $target = [System.IO.Compression.ZipFile]::Open($Out, 'Update')
    try {
        $count = 0
        foreach ($entry in $source.Entries) {
            if (-not $entry.FullName.StartsWith($root)) { continue }
            $name = $entry.FullName.Substring($root.Length)
            if ($name -notmatch '^((region|entities|poi)/[^/]+\.mca|data/(map_[^/]+|idcounts)\.dat)$') { continue }
            $new = $target.CreateEntry("underworld_city/$name", [System.IO.Compression.CompressionLevel]::Fastest)
            $in = $entry.Open()
            $stream = $new.Open()
            try { $in.CopyTo($stream) } finally { $stream.Dispose(); $in.Dispose() }
            $count++
        }
    } finally { $target.Dispose() }
} finally { $source.Dispose() }
Write-Host "Selesai: $count file map dimasukkan ke $Out"
