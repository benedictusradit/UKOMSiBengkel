$ErrorActionPreference = 'Stop'

$mutex = New-Object System.Threading.Mutex($false, 'Local\SiBengkelUsbWatch')
$ownsMutex = $false

try {
    try {
        $ownsMutex = $mutex.WaitOne(0)
    }
    catch [System.Threading.AbandonedMutexException] {
        $ownsMutex = $true
    }

    if (-not $ownsMutex) {
        Write-Host 'Pemantau USB sudah berjalan.'
        exit 0
    }

    $scriptRoot = Split-Path -Parent $PSScriptRoot
    $sdkRoots = New-Object 'System.Collections.Generic.List[string]'
    foreach ($name in @('ANDROID_HOME', 'ANDROID_SDK_ROOT')) {
        $value = [Environment]::GetEnvironmentVariable($name)
        if (-not [string]::IsNullOrWhiteSpace($value)) {
            $sdkRoots.Add($value)
        }
    }

    $properties = Join-Path $scriptRoot 'local.properties'
    if (Test-Path -LiteralPath $properties) {
        foreach ($line in [IO.File]::ReadAllLines($properties)) {
            if ($line -match '^\s*sdk\.dir\s*=(.*)$') {
                $sdkRoots.Add(($Matches[1].Trim() -replace '\\(.)', '$1'))
                break
            }
        }
    }

    if (-not [string]::IsNullOrWhiteSpace($env:LOCALAPPDATA)) {
        $sdkRoots.Add((Join-Path $env:LOCALAPPDATA 'Android\Sdk'))
    }

    $adb = $null
    foreach ($sdkPath in $sdkRoots) {
        $candidate = Join-Path $sdkPath 'platform-tools\adb.exe'
        if (Test-Path -LiteralPath $candidate) {
            $adb = $candidate
            break
        }
    }

    if (-not $adb) {
        Write-Host 'adb.exe tidak ditemukan. Pasang Android SDK Platform-Tools atau atur ANDROID_HOME/ANDROID_SDK_ROOT.'
        exit 1
    }

    $output = @(& $adb start-server 2>&1)
    if ($LASTEXITCODE -ne 0) {
        throw (($output -join ' ').Trim())
    }

    $lastSummary = $null
    while ($true) {
        try {
            $rows = @(& $adb devices 2>&1)
            if ($LASTEXITCODE -ne 0) {
                throw (($rows -join ' ').Trim())
            }

            $devices = @(
                $rows |
                    Where-Object { $_ -match '^\S+\s+device$' } |
                    ForEach-Object { ($_ -split '\s+')[0] }
            )

            foreach ($serial in $devices) {
                $reverse = @(& $adb -s $serial reverse --list 2>&1)
                if ($LASTEXITCODE -ne 0) {
                    throw (($reverse -join ' ').Trim())
                }

                if (($reverse -join ' ') -notmatch 'tcp:8000') {
                    $output = @(& $adb -s $serial reverse tcp:8000 tcp:8000 2>&1)
                    if ($LASTEXITCODE -ne 0) {
                        throw (($output -join ' ').Trim())
                    }

                    Write-Host ('[{0}] Jalur USB terpasang untuk {1}' -f (Get-Date -Format 'HH:mm:ss'), $serial)
                }
            }

            if ($devices.Count -gt 0) {
                $summary = 'HP terhubung, jalur aktif'
            }
            else {
                $summary = 'Menunggu HP...'
            }

            if ($summary -ne $lastSummary) {
                Write-Host $summary
                $lastSummary = $summary
            }
        }
        catch {
            $message = ($_.Exception.Message -replace '\s+', ' ').Trim()
            Write-Host ('[{0}] Error adb: {1}' -f (Get-Date -Format 'HH:mm:ss'), $message)
        }

        Start-Sleep -Seconds 3
    }
}
finally {
    if ($ownsMutex) {
        $mutex.ReleaseMutex()
    }
    $mutex.Dispose()
}
