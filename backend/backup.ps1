# 亲情视频电话数据备份（Windows，家里电脑跑服务端期间用）
# 内容：SQLite 库（在线安全备份，不怕服务正在写）+ 通话日志 + 照片目录
# 产出：backend/data/backups/backup_YYYYMMDD_HHmmss.zip，自动保留最近 14 份
# 用法：powershell -File backup.ps1   （可配 Windows 任务计划每日自动跑）
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$data = Join-Path $root "data"
$bakDir = Join-Path $data "backups"
New-Item -ItemType Directory -Force -Path $bakDir | Out-Null

# 1) SQLite 在线备份（sqlite3 backup API，避免拷到写到一半的库文件）
$stamp = Get-Date -Format "yyyyMMdd_HHmmss"
$tmpDb = Join-Path $bakDir "vtel_$stamp.db"
$py = "D:\Anaconda\anaconda\python.exe"
& $py -c "import sqlite3; src=sqlite3.connect(r'$data\vtel.db'); dst=sqlite3.connect(r'$tmpDb'); src.backup(dst); dst.close(); src.close()"

# 2) 打包：备份库 + 通话日志 + media 目录
$zip = Join-Path $bakDir "backup_$stamp.zip"
$paths = @($tmpDb)
if (Test-Path (Join-Path $data "call_events.jsonl")) { $paths += Join-Path $data "call_events.jsonl" }
if (Test-Path (Join-Path $data "media")) { $paths += Join-Path $data "media" }
Compress-Archive -Path $paths -DestinationPath $zip -Force
Remove-Item $tmpDb -Force

# 3) 只保留最近 14 份
Get-ChildItem $bakDir -Filter "backup_*.zip" |
  Sort-Object LastWriteTime -Descending |
  Select-Object -Skip 14 |
  Remove-Item -Force

Write-Output "backup ok: $zip"
