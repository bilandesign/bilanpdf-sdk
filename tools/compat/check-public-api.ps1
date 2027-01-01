param(
    [string]$Aar = (Join-Path $PSScriptRoot "../../sdk/bilanpdf-compat-androidpdfviewer/build/outputs/aar/bilanpdf-compat-androidpdfviewer-debug.aar"),
    [string]$Snapshot = (Join-Path $PSScriptRoot "public-api-compat.txt"),
    [switch]$UpdateSnapshot,
    [string]$ReferenceAar,
    [switch]$StrictClasses
)

$ErrorActionPreference = "Stop"
try { Add-Type -AssemblyName System.IO.Compression.FileSystem -ErrorAction Stop } catch { }

function Resolve-Javap {
    $isWindowsHost = ($IsWindows -or $PSVersionTable.PSEdition -eq "Desktop")
    $exe = if ($isWindowsHost) { "javap.exe" } else { "javap" }
    $candidates = @()
    if ($env:JAVA_HOME) { $candidates += (Join-Path $env:JAVA_HOME "bin/$exe") }
    $cmd = Get-Command $exe -ErrorAction SilentlyContinue
    if ($cmd) { $candidates += $cmd.Source }
    if ($isWindowsHost) {
        $candidates += @(
            (Join-Path $env:ProgramFiles "Android/Android Studio/jbr/bin/javap.exe"),
            (Join-Path $env:LOCALAPPDATA "Programs/Android Studio/jbr/bin/javap.exe")
        )
    } else {
        $candidates += "/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/javap"
    }
    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-Path $candidate)) { return $candidate }
    }
    throw "javap was not found. Set JAVA_HOME or install a JDK."
}

function Expand-ClassesJar {
    param([string]$AarPath)
    if (-not (Test-Path $AarPath)) {
        throw "AAR not found: $AarPath. Run .\gradlew.bat :sdk:bilanpdf-compat-androidpdfviewer:assembleDebug first."
    }
    $temp = Join-Path ([System.IO.Path]::GetTempPath()) ("bilanpdf-api-" + [guid]::NewGuid().ToString("N"))
    New-Item -ItemType Directory -Force -Path $temp | Out-Null
    $jarPath = Join-Path $temp "classes.jar"
    $zip = [System.IO.Compression.ZipFile]::OpenRead($AarPath)
    try {
        $entry = $zip.Entries | Where-Object { $_.FullName -eq "classes.jar" } | Select-Object -First 1
        if (-not $entry) { throw "classes.jar not found inside $AarPath" }
        [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $jarPath, $true)
    } finally {
        $zip.Dispose()
    }
    return [pscustomobject]@{ Jar = $jarPath; Temp = $temp }
}

function Get-JarClasses {
    param([string]$JarPath)
    $zip = [System.IO.Compression.ZipFile]::OpenRead($JarPath)
    try {
        $classes = @()
        foreach ($entry in $zip.Entries) {
            if ($entry.FullName -like "com/github/barteksc/pdfviewer/*.class") {
                $classes += ($entry.FullName -replace '/', '.' -replace '\.class$', '')
            }
        }
    } finally {
        $zip.Dispose()
    }
    return @($classes | Sort-Object)
}

function Get-ClassMembers {
    param([string]$Javap, [string]$JarPath, [string]$ClassName)
    $output = & $Javap -protected -s -classpath $JarPath $ClassName 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "javap failed for ${ClassName}: $($output -join "`n")"
    }
    $members = @()
    $pending = $null
    foreach ($raw in $output) {
        $line = [string]$raw
        if ($pending -ne $null -and $line -match '^\s+descriptor:\s+(.+?)\s*$') {
            $descriptor = $Matches[1]
            $members += ("{0} {1}" -f $pending, $descriptor)
            $pending = $null
            continue
        }
        $trimmed = $line.Trim()
        if (-not $trimmed.EndsWith(";")) { continue }
        if ($trimmed -match '^(static|public|protected|private|\s)*\{\}$') { continue }
        if ($trimmed.StartsWith("Compiled from")) { continue }
        $signature = $trimmed -replace ';$', ''
        $name = $null
        if ($signature.Contains("(")) {
            $beforeParen = $signature.Substring(0, $signature.IndexOf("(")).Trim()
            if ($beforeParen -eq $ClassName -or $beforeParen -eq ($ClassName -replace '\$', '.')) {
                $name = "<init>"
            } elseif ($beforeParen -match '([^\s.]+)$') {
                $name = $Matches[1]
            }
        } else {
            $last = ($signature -split '\s+')[-1]
            $name = $last
        }
        if ($name) { $pending = $name } else { $pending = $null }
    }
    return @($members | Sort-Object)
}

function Get-ApiLines {
    param([string]$Javap, [string]$JarPath)
    $classes = Get-JarClasses $JarPath
    $lines = New-Object System.Collections.Generic.List[string]
    foreach ($class in $classes) {
        $lines.Add("C`t$class")
        foreach ($member in (Get-ClassMembers $Javap $JarPath $class)) {
            $lines.Add("M`t$class`t$member")
        }
    }
    $array = $lines.ToArray()
    [Array]::Sort($array, [System.StringComparer]::Ordinal)
    return $array
}

function Get-TextSha256 {
    param([string[]]$Lines)
    $joined = ($Lines -join "`n") + "`n"
    $bytes = [System.Text.Encoding]::UTF8.GetBytes($joined)
    $sha = [System.Security.Cryptography.SHA256]::Create()
    try {
        return ([System.BitConverter]::ToString($sha.ComputeHash($bytes)) -replace '-', '').ToLowerInvariant()
    } finally {
        $sha.Dispose()
    }
}

$javap = Resolve-Javap
$expanded = Expand-ClassesJar $Aar
try {
    $api = Get-ApiLines $javap $expanded.Jar
    $apiHash = Get-TextSha256 $api
    Write-Output ("Classes: {0}  Members: {1}" -f (($api | Where-Object { $_ -like "C`t*" }).Count), (($api | Where-Object { $_ -like "M`t*" }).Count))
    Write-Output "API SHA-256: $apiHash"

    if ($UpdateSnapshot) {
        $content = @(
            "# BilanPDF compatibility public/protected API snapshot",
            "# api-sha256: $apiHash",
            "# Regenerate: pwsh ./tools/compat/check-public-api.ps1 -UpdateSnapshot",
            "# Compare against an original AndroidPdfViewer AAR: pwsh ./tools/compat/check-public-api.ps1 -ReferenceAar <path to original.aar>"
        ) + $api
        $directory = Split-Path -Parent $Snapshot
        if ($directory -and -not (Test-Path $directory)) {
            New-Item -ItemType Directory -Force -Path $directory | Out-Null
        }
        [System.IO.File]::WriteAllText($Snapshot, (($content -join "`n") + "`n"), (New-Object System.Text.UTF8Encoding($false)))
        Write-Output "Snapshot written: $Snapshot"
    } elseif (Test-Path $Snapshot) {
        $expected = @(Get-Content $Snapshot | Where-Object { $_ -notlike "#*" -and $_.Length -gt 0 })
        $expectedHashLine = (Get-Content $Snapshot | Where-Object { $_ -like "# api-sha256:*" } | Select-Object -First 1)
        $expectedHash = if ($expectedHashLine) { ($expectedHashLine -replace '^# api-sha256:\s*', '').Trim() } else { "" }
        $expectedComputed = Get-TextSha256 $expected
        $diff = Compare-Object -ReferenceObject $expected -DifferenceObject $api -SyncWindow 0
        if ($diff -or $expectedComputed -ne $apiHash -or $expectedHash -ne $apiHash) {
            Write-Output "Public/protected API differs from snapshot $Snapshot"
            if ($diff) {
                $diff | Select-Object -First 60 | ForEach-Object {
                    $marker = if ($_.SideIndicator -eq "=>") { "+" } else { "-" }
                    Write-Output ("  {0} {1}" -f $marker, $_.InputObject)
                }
            }
            throw "API snapshot mismatch; regenerate intentionally with -UpdateSnapshot after reviewing the diff."
        }
        Write-Output "Snapshot OK: $Snapshot"
    } else {
        throw "Snapshot not found: $Snapshot (run with -UpdateSnapshot to create it)"
    }

    if ($ReferenceAar) {
        $reference = Expand-ClassesJar $ReferenceAar
        try {
            $referenceClasses = Get-JarClasses $reference.Jar
            $compatClasses = @(Get-JarClasses $expanded.Jar)
            $missingClasses = @($referenceClasses | Where-Object { $compatClasses -notcontains $_ })
            $missingMembers = @()
            foreach ($class in $referenceClasses) {
                if ($compatClasses -notcontains $class) { continue }
                $refMembers = @(Get-ClassMembers $javap $reference.Jar $class)
                $compatMembers = @(Get-ClassMembers $javap $expanded.Jar $class)
                foreach ($member in $refMembers) {
                    if ($compatMembers -notcontains $member) {
                        $missingMembers += "$class :: $member"
                    }
                }
            }
            Write-Output ("Reference classes: {0}  Absent classes: {1}  Missing members on shared classes: {2}" -f $referenceClasses.Count, $missingClasses.Count, $missingMembers.Count)
            if ($missingClasses.Count -gt 0) {
                Write-Output "Absent classes (informational unless -StrictClasses):"
                $missingClasses | ForEach-Object { Write-Output "  $_" }
            }
            if ($missingMembers.Count -gt 0) {
                Write-Output "Missing public/protected members:"
                $missingMembers | ForEach-Object { Write-Output "  $_" }
                throw "Reference public/protected API mismatch against $ReferenceAar"
            }
            if ($StrictClasses -and $missingClasses.Count -gt 0) {
                throw "Reference classes are missing from the compatibility module"
            }
            Write-Output "Reference comparison OK"
        } finally {
            if (Test-Path $reference.Temp) { Remove-Item -Recurse -Force $reference.Temp }
        }
    }
} finally {
    if (Test-Path $expanded.Temp) { Remove-Item -Recurse -Force $expanded.Temp }
}
