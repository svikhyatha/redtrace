$ErrorActionPreference = "Stop"
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$p = (Resolve-Path (Join-Path $here "..\..\docs\RESULTS.md")).Path
$raw = [IO.File]::ReadAllText($p)
if ($raw.Contains("## Run 5")) { throw "Run 5 already present" }
$nl = "`n"
if ($raw.Contains("`r`n")) { $nl = "`r`n" }
$new = [IO.File]::ReadAllText((Join-Path $here "run5.txt")).Replace("`r`n", "`n").Trim("`n")
$new = $new.Replace("`n", $nl)
$res = $raw.TrimEnd() + $nl + $nl + $new.TrimStart() + $nl
[IO.File]::WriteAllText($p, $res, (New-Object Text.UTF8Encoding($false)))
Write-Host "Run 5 appended"
