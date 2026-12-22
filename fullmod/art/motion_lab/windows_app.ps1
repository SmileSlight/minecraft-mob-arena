# Create a local Edge app shortcut. Shares the existing browser profile.
# No registry, display, browser policy, or game settings are changed.
param([Parameter(Mandatory)][string]$ReviewFolder)
$ErrorActionPreference = "Stop"
$directory = (Resolve-Path -LiteralPath $ReviewFolder).Path
$review = (Resolve-Path -LiteralPath (Join-Path $directory 'MobArena-Motion.html')).Path
$edge = @(
    "${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe",
    "$env:ProgramFiles\Microsoft\Edge\Application\msedge.exe",
    "$env:LOCALAPPDATA\Microsoft\Edge\Application\msedge.exe"
) | Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } | Select-Object -First 1
if (-not $edge) { throw 'Microsoft Edge not found' }
$shell = New-Object -ComObject WScript.Shell
$path = Join-Path $directory 'MobArena-Studio.lnk'
$link = $shell.CreateShortcut($path)
$link.TargetPath = $edge
$link.WorkingDirectory = $directory
$link.Arguments = '--force_high_performance_gpu --use-angle=d3d11 --app="' + ([Uri]::new($review)).AbsoluteUri + '"'
$link.Description = 'MobArena Motion Studio'
$link.WindowStyle = 3
$link.Save()
$check = $shell.CreateShortcut($path)
if ($check.TargetPath -ne $edge -or $check.Arguments -ne $link.Arguments) { throw 'Invalid app shortcut' }
Write-Output $check.Arguments
