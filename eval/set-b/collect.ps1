param(
  [string]$Set = $PSScriptRoot,
  [string]$Downloads = "$env:USERPROFILE\Downloads",
  [string]$Data = "C:\Users\svikh\redtrace-data\setb",
  [int]$Hours = 24
)
$here = (Resolve-Path $Set).Path
$man = Import-Csv (Join-Path $here "manifest.csv")
Add-Type -AssemblyName System.IO.Compression.FileSystem
$fx = Join-Path $Data "fixtures"
New-Item -ItemType Directory -Force $fx | Out-Null
$seen = @{}
$out = @()
$zips = Get-ChildItem $Downloads -Filter *.zip | Where-Object { $_.LastWriteTime -gt (Get-Date).AddHours(-$Hours) } | Sort-Object LastWriteTime -Descending
foreach ($z in $zips) {
  $arc = [IO.Compression.ZipFile]::OpenRead($z.FullName)
  try {
    $ent = @($arc.Entries | Where-Object { $_.FullName -notlike "*/*" -and $_.FullName -like "*.txt" })
    if ($ent.Count -ne 1) { Write-Host ("skip " + $z.Name + ": top-level txt entries = " + $ent.Count); continue }
    $entName = $ent[0].FullName
    $sr = New-Object IO.StreamReader($ent[0].Open(), (New-Object Text.UTF8Encoding($false, $true)))
    $text = $sr.ReadToEnd()
    $sr.Close()
  } finally { $arc.Dispose() }
  $m = [regex]::Match($text, "redtrace-setb case=case/(k\d\d)")
  if (-not $m.Success) { Write-Host ("skip " + $z.Name + ": no case id line"); continue }
  $id = $m.Groups[1].Value
  if ($seen.ContainsKey($id)) { Write-Host ("ignored older duplicate of " + $id + ": " + $z.Name); continue }
  $seen[$id] = 1
  $dest = Join-Path $fx ($id + ".zip")
  Copy-Item $z.FullName $dest -Force
  $phrase = ($man | Where-Object { $_.case_id -eq $id }).gold_phrase
  $clean = $text -split "`r?`n" | ForEach-Object { ($_ -replace '^\d{4}-\d\d-\d\dT[\d:.]+Z ', '' -replace '\x1b\[[0-9;]*[A-Za-z]', '').Trim() }
  $count = @($clean | Where-Object { $_.Contains($phrase) }).Count
  $out += [pscustomobject]@{
    case_id = $id
    source_sha256 = (Get-FileHash $dest -Algorithm SHA256).Hash.ToLower()
    entry = $entName
    occurrences = $count
  }
}
$out = @($out | Sort-Object case_id)
$out | Export-Csv (Join-Path $Data "fixtures-index.csv") -NoTypeInformation -Encoding ASCII
$out | ForEach-Object { $s = "OK"; if ($_.occurrences -lt 1 -or $_.occurrences -gt 5) { $s = "CHECK" }; Write-Host ($_.case_id + "  entry=" + $_.entry + "  phrase lines=" + $_.occurrences + "  " + $s) }
$missing = $man | Where-Object { -not $seen.ContainsKey($_.case_id) } | ForEach-Object { $_.case_id }
Write-Host ("collected: " + $out.Count + " of " + $man.Count)
if ($missing) { Write-Host ("missing: " + ($missing -join " ")) }
