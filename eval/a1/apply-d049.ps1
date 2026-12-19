$ErrorActionPreference = "Stop"
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$p = (Resolve-Path (Join-Path $here "..\..\docs\DECISIONS.md")).Path
$raw = [IO.File]::ReadAllText($p)
if ($raw.Contains("D-049")) { throw "D-049 already present" }
$nl = "`n"
if ($raw.Contains("`r`n")) { $nl = "`r`n" }
$idx = $raw.IndexOf("## Open")
if ($idx -lt 1) { throw "no '## Open' heading found" }
$new = [IO.File]::ReadAllText((Join-Path $here "D-049.txt")).Trim()
$pre = $raw.Substring(0, $idx)
$k = $pre.TrimEnd().Length
$res = $pre.Substring(0, $k) + $nl + $new + $pre.Substring($k) + $raw.Substring($idx)
[IO.File]::WriteAllText($p, $res, (New-Object Text.UTF8Encoding($false)))
Write-Host "D-049 inserted"
