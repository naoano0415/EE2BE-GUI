param(
    [int]$AppPid = 0,
    [string]$AppDir = "",
    [string]$ZipPath = "",
    [string]$Repo = "naoano0415/EE2BE-GUI",
    [switch]$Relaunch = $true
)

$ErrorActionPreference = 'Stop'

# Resolve AppDir when invoked standalone from EE2BE\updater\updater.ps1
if (-not $AppDir) {
    $scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
    $AppDir = Split-Path -Parent $scriptDir
}

$workRoot = Join-Path $env:LOCALAPPDATA "EE2BE-GUI\updates"
New-Item -ItemType Directory -Force -Path $workRoot | Out-Null
$logFile = Join-Path $workRoot "updater.log"

function Write-Log([string]$msg) {
    $line = "[{0}] {1}" -f (Get-Date -Format "HH:mm:ss"), $msg
    Add-Content -Path $logFile -Value $line -Encoding UTF8
    Write-Host $line
}

try {
    Write-Log "=== EE2BE Updater started ==="
    Write-Log "AppDir: $AppDir | AppPid: $AppPid | ZipPath: $ZipPath"

    # 1. Wait for EE2BE.exe process to exit so file locks are released
    if ($AppPid -gt 0) {
        Write-Log "Waiting for EE2BE (PID $AppPid) to exit..."
        for ($i = 0; $i -lt 60; $i++) {
            $proc = Get-Process -Id $AppPid -ErrorAction SilentlyContinue
            if (-not $proc) { break }
            Start-Sleep -Milliseconds 250
        }
        Start-Sleep -Milliseconds 500
    } else {
        # Standalone mode: check if any EE2BE.exe inside AppDir is running
        Get-Process -Name "EE2BE" -ErrorAction SilentlyContinue | ForEach-Object {
            try {
                if ($_.Path -and ($_.Path -like "$AppDir*")) {
                    Write-Log "Stopping running EE2BE.exe (PID $($_.Id))..."
                    Stop-Process -Id $_.Id -Force -ErrorAction SilentlyContinue
                    Start-Sleep -Milliseconds 600
                }
            } catch {}
        }
    }

    # 2. If no ZipPath was provided (standalone run), fetch latest release from GitHub
    if (-not $ZipPath -or -not (Test-Path $ZipPath)) {
        Write-Log "Fetching latest release from GitHub ($Repo)..."
        $headers = @{ 'User-Agent' = 'EE2BE-Updater/1.0'; 'Accept' = 'application/vnd.github+json' }
        $release = Invoke-RestMethod -Uri "https://api.github.com/repos/$Repo/releases/latest" -Headers $headers
        $asset = $release.assets | Where-Object { $_.name -like '*.zip' } | Select-Object -First 1
        if (-not $asset) {
            throw "No .zip asset found in latest release ($($release.tag_name))."
        }
        $ZipPath = Join-Path $workRoot "update-$($release.tag_name).zip"
        Write-Log "Downloading $($asset.name) ($($release.tag_name))..."
        Invoke-WebRequest -Uri $asset.browser_download_url -OutFile $ZipPath -Headers @{ 'User-Agent' = 'EE2BE-Updater/1.0' }
    }

    # 3. Extract ZIP to staging folder
    $stagingDir = Join-Path $workRoot "staging"
    if (Test-Path $stagingDir) { Remove-Item -Recurse -Force $stagingDir }
    New-Item -ItemType Directory -Force -Path $stagingDir | Out-Null

    Write-Log "Extracting $ZipPath..."
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    [System.IO.Compression.ZipFile]::ExtractToDirectory($ZipPath, $stagingDir)

    # Handle ZIP containing top-level "EE2BE\" folder
    $sourceRoot = $stagingDir
    $innerEe2be = Join-Path $stagingDir "EE2BE"
    if (Test-Path (Join-Path $innerEe2be "EE2BE.exe")) {
        $sourceRoot = $innerEe2be
    }
    if (-not (Test-Path (Join-Path $sourceRoot "EE2BE.exe"))) {
        throw "Invalid update archive: EE2BE.exe not found."
    }

    # 4. Replace app/, runtime/, updater/, and EE2BE.exe cleanly (with retry for AV locks)
    Write-Log "Applying update to $AppDir..."
    $itemsToReplace = @("app", "runtime", "updater", "EE2BE.exe", "EE2BE.ico")
    foreach ($name in $itemsToReplace) {
        $src = Join-Path $sourceRoot $name
        $dst = Join-Path $AppDir $name
        if (-not (Test-Path $src)) { continue }

        for ($attempt = 1; $attempt -le 10; $attempt++) {
            try {
                if (Test-Path $dst) {
                    Remove-Item -LiteralPath $dst -Recurse -Force
                }
                Copy-Item -LiteralPath $src -Destination $dst -Recurse -Force
                Write-Log "Updated: $name"
                break
            } catch {
                if ($attempt -eq 10) { throw }
                Write-Log "Retry $attempt for $name ($($_.Exception.Message))"
                Start-Sleep -Milliseconds 500
            }
        }
    }

    # 5. Cleanup temporary files
    Remove-Item -Recurse -Force $stagingDir -ErrorAction SilentlyContinue
    Remove-Item -Force $ZipPath -ErrorAction SilentlyContinue
    Write-Log "Update completed successfully!"

    # 6. Relaunch EE2BE.exe
    if ($Relaunch) {
        $exePath = Join-Path $AppDir "EE2BE.exe"
        if (Test-Path $exePath) {
            Write-Log "Relaunching $exePath..."
            Start-Process -FilePath $exePath -WorkingDirectory $AppDir
        }
    }
} catch {
    Write-Log "UPDATE FAILED: $($_.Exception.Message)"
    Add-Type -AssemblyName System.Windows.Forms
    [System.Windows.Forms.MessageBox]::Show(
        "EE2BE のアップデートに失敗しました:`n$($_.Exception.Message)`n`nログ: $logFile",
        "EE2BE Updater",
        [System.Windows.Forms.MessageBoxButtons]::OK,
        [System.Windows.Forms.MessageBoxIcon]::Error
    ) | Out-Null
    exit 1
}
