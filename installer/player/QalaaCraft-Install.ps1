# ============================================================
#  Qalaa Craft installer  |  مثبّت قلعة كرافت
#  Needs: the official Minecraft Launcher (opened at least once)
#  and an original Minecraft Java account.
# ============================================================
$ServerAddress = "PUT-SERVER-ADDRESS-HERE"   # <-- admin: put your server address here (e.g. play.qalaa.sa)
$ServerName    = "Qalaa Craft"
$ForgeVersion  = "1.20.1-47.3.0"
$ModUrl        = "https://github.com/MrMoh1430/rpduel/releases/download/latest/rpduel-1.0.0.jar"
$IconData      = "data:image/png;base64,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"

$ErrorActionPreference = "Stop"
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$ProgressPreference = "SilentlyContinue"
[Console]::OutputEncoding = [Text.Encoding]::UTF8
function Say($en, $ar) { Write-Host "  $en" -ForegroundColor Cyan; Write-Host "  $ar" -ForegroundColor DarkCyan }
function Fail($en, $ar) { Write-Host ""; Write-Host "  X $en" -ForegroundColor Red; Write-Host "    $ar" -ForegroundColor Red; Read-Host "Press Enter"; exit 1 }

Write-Host ""
Write-Host "   QALAA CRAFT  -  War of the Shards" -ForegroundColor Green
Write-Host ""

$mc = Join-Path $env:APPDATA ".minecraft"
if (-not (Test-Path (Join-Path $mc "launcher_profiles.json"))) {
    Fail "Minecraft Launcher not found. Install it from minecraft.net, open it once, then run this again." "ما لقيت لانشر ماين كرافت. ثبته من minecraft.net وافتحه مرة وحدة، وبعدها شغّل هذا الملف مرة ثانية."
}

# ---- 1. find Java (the launcher ships its own) -------------------------
Say "Looking for Java..." "أدور على جافا..."
$candidates = @(
    (Join-Path $mc "runtime\java-runtime-gamma\windows-x64\java-runtime-gamma\bin\java.exe"),
    (Join-Path $env:LOCALAPPDATA "Packages\Microsoft.4297127D64EC6_8wekyb3d8bbwe\LocalCache\Local\runtime\java-runtime-gamma\windows-x64\java-runtime-gamma\bin\java.exe"),
    "${env:ProgramFiles(x86)}\Minecraft Launcher\runtime\java-runtime-gamma\windows-x64\java-runtime-gamma\bin\java.exe"
)
$java = $candidates | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $java) { $cmd = Get-Command java -ErrorAction SilentlyContinue; if ($cmd) { $java = $cmd.Source } }
if (-not $java) {
    Fail "Java not found. Play Minecraft 1.20.1 once from the launcher, then run this again." "ما لقيت جافا. شغّل ماين كرافت 1.20.1 مرة وحدة من اللانشر، وبعدها شغّل هذا الملف مرة ثانية."
}

# ---- 2. install Forge ----------------------------------------------------
$versionId = "1.20.1-forge-47.3.0"
if (-not (Test-Path (Join-Path $mc "versions\$versionId"))) {
    Say "Downloading Forge $ForgeVersion..." "أنزّل فورج..."
    $inst = Join-Path $env:TEMP "forge-$ForgeVersion-installer.jar"
    Invoke-WebRequest "https://maven.minecraftforge.net/net/minecraftforge/forge/$ForgeVersion/forge-$ForgeVersion-installer.jar" -OutFile $inst -UseBasicParsing
    Say "Installing Forge (1-3 minutes)..." "أثبّت فورج (من دقيقة لـ 3 دقايق)..."
    & $java -jar $inst --installClient $mc | Out-Null
    if (-not (Test-Path (Join-Path $mc "versions\$versionId"))) {
        Say "A Forge window will open: choose 'Install client' and press OK." "بتطلع نافذة فورج: اختر Install client واضغط OK."
        Start-Process -FilePath $java -ArgumentList "-jar `"$inst`"" -Wait
    }
    if (-not (Test-Path (Join-Path $mc "versions\$versionId"))) { Fail "Forge was not installed." "ما انثبت فورج." }
}

# ---- 3. game folder + mod + settings ------------------------------------
$game = Join-Path $env:APPDATA ".qalaacraft"
New-Item -ItemType Directory -Force -Path (Join-Path $game "mods"), (Join-Path $game "config") | Out-Null
Say "Downloading the Qalaa Craft mod..." "أنزّل مود القلعة..."
Get-ChildItem (Join-Path $game "mods") -Filter "rpduel-*.jar" -ErrorAction SilentlyContinue | Remove-Item -Force
Invoke-WebRequest $ModUrl -OutFile (Join-Path $game "mods\rpduel-1.0.0.jar") -UseBasicParsing

$utf8 = New-Object Text.UTF8Encoding $false
$cfg = "[server]`n`t#Address of the Qalaa Craft server`n`taddress = `"$ServerAddress`"`n`tname = `"$ServerName`"`n"
[IO.File]::WriteAllText((Join-Path $game "config\rpduel-client.toml"), $cfg, $utf8)
$opt = Join-Path $game "options.txt"
if (-not (Test-Path $opt)) { [IO.File]::WriteAllText($opt, "lang:ar_sa`n", $utf8) }

# ---- 4. launcher profile -----------------------------------------------
Say "Adding the 'Qalaa Craft' profile to the launcher..." "أضيف بروفايل 'Qalaa Craft' في اللانشر..."
$pfile = Join-Path $mc "launcher_profiles.json"
Copy-Item $pfile "$pfile.qalaa-backup" -Force
$json = Get-Content $pfile -Raw -Encoding UTF8 | ConvertFrom-Json
$now = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ss.fffZ")
$prof = [pscustomobject]@{
    name = "Qalaa Craft"; type = "custom"; lastVersionId = $versionId; gameDir = $game
    icon = $IconData; javaArgs = "-Xmx4G -XX:+UseG1GC"; created = $now; lastUsed = $now
}
$json.profiles | Add-Member -NotePropertyName "qalaacraft" -NotePropertyValue $prof -Force
[IO.File]::WriteAllText($pfile, ($json | ConvertTo-Json -Depth 32), $utf8)

Write-Host ""
Write-Host "  DONE! Open the Minecraft Launcher, pick 'Qalaa Craft' and press PLAY." -ForegroundColor Green
Write-Host "  خلصنا! افتح لانشر ماين كرافت، اختر 'Qalaa Craft' واضغط PLAY." -ForegroundColor Green
Write-Host "  In the main menu press:  Join the Qalaa Server" -ForegroundColor Yellow
Write-Host ""
Read-Host "Press Enter to close"
