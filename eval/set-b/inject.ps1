param(
  [string]$Set = $PSScriptRoot,
  [string]$Repo = "C:\Users\svikh\dev\redtrace-setb",
  [string[]]$Only = @()
)
$ErrorActionPreference = "Stop"
$here = (Resolve-Path $Set).Path
$rows = Import-Csv (Join-Path $here "manifest.csv")
Set-Location $Repo
if ((git rev-parse --abbrev-ref HEAD) -ne "main") { throw "Repo must be on main" }
if (git status --porcelain) { throw "Repo has uncommitted changes" }
foreach ($r in $rows) {
  if ($Only.Count -gt 0 -and ($Only -notcontains $r.case_id)) { continue }
  $b = "case/" + $r.case_id
  git checkout -q -B $b main
  $src = Join-Path $here ("faults\" + $r.cause_id)
  $rel = @()
  foreach ($f in Get-ChildItem $src -Recurse -File -Force) {
    $p = $f.FullName.Substring($src.Length + 1)
    $dest = Join-Path $Repo $p
    New-Item -ItemType Directory -Force (Split-Path $dest) | Out-Null
    Copy-Item $f.FullName $dest -Force
    (Get-Item $dest).LastWriteTime = Get-Date
    $rel += $p.Replace("\", "/")
  }
  New-Item -ItemType Directory -Force (Join-Path $Repo "notes") | Out-Null
  $n = "notes/" + $r.case_id + ".txt"
  Set-Content -Path (Join-Path $Repo $n) -Value ("case " + $r.case_id)
  git add -- $rel $n
  git commit -q -m ("case " + $r.case_id)
  if ($LASTEXITCODE -ne 0) { throw "commit failed for $b" }
  git push -q origin $b
  if ($LASTEXITCODE -ne 0) { throw "push failed for $b" }
  git checkout -q main
  Write-Host ("pushed " + $b)
}
