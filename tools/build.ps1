# Builds the mod jar, then runs the headless self-test server. Exit 0 only on LIGHTBORN SELFTEST PASS.
# -Visual also runs the client game tests in a real game window (screenshots land in build\run\clientGameTest\screenshots).
# -Only <Names> runs just those client tests (comma separated simple names, e.g. -Only 'HomeClientTest,FlightClientTest')
#   and skips the self-test. The one entry point, lightborn.test.Suite, reads the list from LIGHTBORN_CLIENT_TESTS.
# -Shots <scenes> runs just those VisualTest scenes (e.g. -Shots 'cage,flight'; implies -Only VisualTest). An unknown
#   name fails the run and lists every scene. -Lean leaves the companion mods out of the client run: boot drops from
#   about 2.5 minutes to well under one, for shots of Lightborn's own things (a companion-only scene skips itself).
# -Bench builds, skips the self-test, and runs the spell bench (SpellBench): every damaging spell fought for real,
#   weighed by SpellBalance, written to run-spellbench\spell-bench.md and printed. Report only: it never fails on balance.
# -GiantFollow runs only the seeded Book of Souls Giant follow replay on the server.
# Every run is watched (README.md, Testing rules): one heavy run at a time on this PC, game processes at below-normal
# priority, a hard time limit per run, and a client heartbeat; a run that stalls or overruns gets a thread dump in
# build\test-hang.txt, is killed with every child process, and the script fails saying where it stuck.
# -Castle plays whole games of the Crystal Castle by itself (SiegeTest) and must end in LIGHTBORN CASTLE PASS.
# -CastleWorld builds a fresh Crystal Castle world and puts it in Game\saves (an older one there is kept under another name).
param([switch]$Visual, [string]$Only, [string]$Shots, [switch]$Lean, [switch]$Bench, [switch]$GiantFollow, [switch]$Castle, [switch]$CastleWorld)
if ($Shots -and -not $Only) { $Only = 'VisualTest' }
if ($Only) { $Visual = $true }
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot

# Limits, in seconds. Measured 2026-11-17/18: self-test about 90 s after the build; client boot about 150 s with the
# companion mods; a fresh test world about 13 s; the whole client suite about 18 minutes.
$SelfTestLimit = 900  # 15 colossi in SelfTestWorldBoss run sequentially (~40 s each)
$BenchLimit = 2700  # fight chains (2026-12-10): about 18,000 ticks a round, seven rounds
$ClientLimit = if ($Only) { 900 } else { 2400 }
$BootLimit = 420     # launch to the first heartbeat
$StallLimit = 180    # longest silence between heartbeats once the tests run

function Remove-TestDirectory([string]$relative) {
    $target = [IO.Path]::GetFullPath((Join-Path $root $relative))
    $boundary = [IO.Path]::GetFullPath($root) + [IO.Path]::DirectorySeparatorChar
    if (-not $target.StartsWith($boundary, [StringComparison]::OrdinalIgnoreCase)) { throw 'Test directory escaped the project' }
    if (Test-Path -LiteralPath $target) { Remove-Item -LiteralPath $target -Recurse -Force }
}

# Every process below $id, from one process snapshot.
function Get-Descendants([int]$id, $all) {
    $kids = @($all | Where-Object { $_.ParentProcessId -eq $id })
    foreach ($k in $kids) { $k; Get-Descendants $k.ProcessId $all }
}

# Java processes of this project's game or test runs that are not ours: another session's test, a leftover, or the
# owner playing. Any of them means a second heavy run would starve the PC.
function Get-ForeignGameJava([int[]]$ours) {
    $projectGame = [regex]::Escape((Join-Path $root 'Game'))
    Get-CimInstance Win32_Process -Filter "Name='java.exe' OR Name='javaw.exe'" |
        Where-Object { $ours -notcontains $_.ProcessId } |
        Where-Object { $_.CommandLine -match 'clientGameTest|run-selftest|runSelftest|run-spellbench|runSpellbench|runClientGameTest|run-castle|runCastle' -or $_.CommandLine -match $projectGame }
}

# Runs gradlew with the given arguments under the watchdog. Returns the exit code; throws on a stall or overrun.
function Invoke-Watched([string]$name, [string[]]$gradleArgs, [string]$log, [int]$limit, [string]$heartbeat) {
    $started = Get-Date
    $proc = Start-Process -FilePath (Join-Path $root 'gradlew.bat') -ArgumentList $gradleArgs -WorkingDirectory $root `
        -RedirectStandardOutput $log -RedirectStandardError "$log.err" -NoNewWindow -PassThru
    $null = $proc.Handle  # keeps the exit code readable after the process ends
    $why = $null
    $clientLaunched = $null
    while (-not $proc.WaitForExit(5000)) {
        $all = Get-CimInstance Win32_Process
        $descendants = @(Get-Descendants $proc.Id $all)
        if ($heartbeat -and -not $clientLaunched -and ($descendants | Where-Object { $_.Name -like 'java*' -and $_.CommandLine -match 'KnotClient' })) {
            $clientLaunched = Get-Date
        }
        foreach ($d in $descendants) {
            # Below-normal priority: the owner's desktop and games stay responsive while a test runs.
            try { $gp = Get-Process -Id $d.ProcessId -ErrorAction Stop; if ($gp.PriorityClass -ne 'BelowNormal' -and $gp.PriorityClass -ne 'Idle') { $gp.PriorityClass = 'BelowNormal' } } catch {}
        }
        $elapsed = ((Get-Date) - $started).TotalSeconds
        if ($elapsed -gt $limit) { $why = "ran past its $limit s limit"; break }
        if ($heartbeat) {
            if (Test-Path -LiteralPath $heartbeat) {
                $quiet = ((Get-Date) - (Get-Item -LiteralPath $heartbeat).LastWriteTime).TotalSeconds
                if ($quiet -gt $StallLimit) { $why = "stalled: no heartbeat for $([int]$quiet) s"; break }
            } elseif ($clientLaunched -and ((Get-Date) - $clientLaunched).TotalSeconds -gt $BootLimit) {
                $why = "never reached the tests in $BootLimit s (stuck while booting)"; break
            } elseif (-not $clientLaunched -and $elapsed -gt $BootLimit) {
                $why = "Gradle did not start the client in $BootLimit s"; break
            }
        }
    }
    if ($why) {
        $lastStep = if ($heartbeat -and (Test-Path -LiteralPath $heartbeat)) { ([string](Get-Content -LiteralPath $heartbeat -Raw)).Trim() }
        $where = if ($lastStep) { 'last at ' + $lastStep } else { 'before the first step' }
        $dump = Join-Path $root 'build\test-hang.txt'
        $jcmd = Join-Path $env:JAVA_HOME 'bin\jcmd.exe'
        $all = Get-CimInstance Win32_Process
        Set-Content -LiteralPath $dump "$name $why ($where), $(Get-Date -Format s)"
        foreach ($j in @(Get-Descendants $proc.Id $all | Where-Object { $_.Name -like 'java*' })) {
            Add-Content -LiteralPath $dump "`n===== pid $($j.ProcessId): $($j.CommandLine.Substring(0, [Math]::Min(300, $j.CommandLine.Length)))"
            & $jcmd $j.ProcessId Thread.print 2>&1 | Out-String | Add-Content -LiteralPath $dump
        }
        & taskkill.exe /PID $proc.Id /T /F 2>&1 | Out-Null
        throw "$name $why ($where). Killed it with every child process; thread dump in $dump"
    }
    # Host, not output: the function's only output is the exit code.
    Write-Host ("{0} finished in {1} s" -f $name, [int]((Get-Date) - $started).TotalSeconds)
    return [int]$proc.ExitCode
}

$env:JAVA_HOME = (Get-ChildItem (Join-Path $root '..\..\..\Pipelines\vendor\jdk25') -Directory | Select-Object -First 1).FullName
$lock = Join-Path $root 'build\test-run.lock'
Push-Location $root
try {
    # One heavy run at a time on this PC (owner, 2026-11-18: overlapping runs froze the game window).
    New-Item -ItemType Directory -Force build | Out-Null
    if (Test-Path -LiteralPath $lock) {
        $holder = [int](Get-Content -LiteralPath $lock -Raw)
        if ($holder -ne $PID -and (Get-Process -Id $holder -ErrorAction SilentlyContinue)) { throw "another build/test run (PowerShell pid $holder) is still going: wait for it, never run two" }
    }
    Set-Content -LiteralPath $lock $PID
    $foreign = @(Get-ForeignGameJava @())
    if ($foreign) {
        throw ("a Lightborn game or test is already running (pid " + (($foreign | ForEach-Object ProcessId) -join ', ') +
            "). If it is the owner playing, ask before testing; if it is a leftover test, stop it first.")
    }

    # Restore/verify every pin, including a partially populated cache. Building never changes Game/mods.
    & py -3.14 -I tools\companion_mods.py fetch --cache-only
    if ($LASTEXITCODE -ne 0) { throw "companion mod fetch failed" }
    # Format first (Palantir via Spotless, see build.gradle): every build leaves the sources in house style.
    & .\gradlew.bat spotlessApply --no-daemon -q
    if ($LASTEXITCODE -ne 0) { throw "spotlessApply failed" }
    & .\gradlew.bat build --no-daemon -q
    if ($LASTEXITCODE -ne 0) { throw "gradle build failed" }

    if ($Bench) {
        New-Item -ItemType Directory -Force run-spellbench | Out-Null
        Set-Content run-spellbench\eula.txt 'eula=true'
        $properties = Join-Path $root 'run-spellbench\server.properties'
        $settings = if (Test-Path -LiteralPath $properties) { @(Get-Content -LiteralPath $properties | Where-Object { $_ -notmatch '^(pause-when-empty-seconds|max-tick-time)=' }) } else { @() }
        [IO.File]::WriteAllLines($properties, [string[]]@($settings + 'pause-when-empty-seconds=0' + 'max-tick-time=300000'), [Text.UTF8Encoding]::new($false))
        Remove-TestDirectory 'run-spellbench\world'
        Remove-Item -LiteralPath (Join-Path $root 'run-spellbench\spell-bench.md') -ErrorAction SilentlyContinue
        $log = Join-Path $root 'run-spellbench\spellbench.log'
        $code = Invoke-Watched 'spell bench' @('runSpellbench', '--no-daemon', '-q') $log $BenchLimit $null
        $report = Join-Path $root 'run-spellbench\spell-bench.md'
        if (-not (Test-Path -LiteralPath $report)) {
            Get-Content -LiteralPath "$log.err" -ErrorAction SilentlyContinue |
                Select-String -Pattern 'error:|What went wrong|FAILED' | Select-Object -First 12 | ForEach-Object { $_.Line }
            throw "spell bench wrote no report (exit $code); see $log and $log.err"
        }
        Get-Content -LiteralPath $report
        $report
        return
    }

    if ($Castle -or $CastleWorld) {
        New-Item -ItemType Directory -Force run-castle | Out-Null
        Set-Content run-castle\eula.txt 'eula=true'
        $name = if ($CastleWorld) { 'Crystal Castle' } else { 'world' }
        [IO.File]::WriteAllLines((Join-Path $root 'run-castle\server.properties'), [string[]]@('pause-when-empty-seconds=0', 'max-tick-time=300000',
            'level-type=lightborn\:crystal_castle', "level-name=$name", 'gamemode=adventure', 'view-distance=8', 'simulation-distance=8'), [Text.UTF8Encoding]::new($false))
        Remove-TestDirectory "run-castle\$name"
        $log = Join-Path $root 'run-castle\castle.log'
        $env:LIGHTBORN_CASTLE = if ($CastleWorld) { 'make' } else { 'test' }
        $gradleArgs = @('runCastle', '--no-daemon', '-q')
        if ($Lean) { $gradleArgs += '-Plean' }
        try { $null = Invoke-Watched 'castle' $gradleArgs $log 900 $null }
        finally { Remove-Item Env:LIGHTBORN_CASTLE -ErrorAction SilentlyContinue }
        if ($CastleWorld) {
            if (-not (Select-String -Path $log -Pattern 'LIGHTBORN CASTLE MADE' -Quiet)) { throw "the castle world was not built; see $log" }
            $save = Join-Path $root 'Game\saves\Crystal Castle'
            if (Test-Path -LiteralPath $save) { Rename-Item -LiteralPath $save ('Crystal Castle ' + (Get-Date -Format 'yyyy-MM-dd HHmm')) }
            Copy-Item -LiteralPath (Join-Path $root 'run-castle\Crystal Castle') -Destination $save -Recurse
            Remove-Item -LiteralPath (Join-Path $save 'session.lock') -ErrorAction SilentlyContinue
            "Crystal Castle -> $save"
            return
        }
        Select-String -Path $log -Pattern 'CASTLE (wave|\d+ s|LIGHT|no room|foe|RANGE|STORY)' | ForEach-Object { $_.Line -replace '^.*?CASTLE ', '' }
        $line = Select-String -Path $log -Pattern 'LIGHTBORN CASTLE (PASS|FAIL).*' | Select-Object -Last 1
        if (-not $line) { throw "the castle printed no result; see $log and $log.err" }
        $line.Matches[0].Value
        if ($line.Line -notmatch 'LIGHTBORN CASTLE PASS') { exit 1 }
        return
    }

    if ($GiantFollow -or -not $Only) {
        New-Item -ItemType Directory -Force run-selftest | Out-Null
        Set-Content run-selftest\eula.txt 'eula=true'
        # FakePlayer checks are not online players. The dedicated test world must not auto-pause mid-suite.
        $properties = Join-Path $root 'run-selftest\server.properties'
        $settings = if (Test-Path -LiteralPath $properties) { @(Get-Content -LiteralPath $properties | Where-Object { $_ -notmatch '^(pause-when-empty-seconds|max-tick-time)=' }) } else { @() }
        # The synchronous, forced-chunk arena setup can exceed vanilla's one-minute tick limit under load.
        [IO.File]::WriteAllLines($properties, [string[]]@($settings + 'pause-when-empty-seconds=0' + 'max-tick-time=300000'), [Text.UTF8Encoding]::new($false))
        # Fresh world every run: the spawn-hut checks need a brand-new world, and old test state must not leak in.
        Remove-TestDirectory 'run-selftest\world'
        $log = Join-Path $root 'run-selftest\selftest.log'
        if ($GiantFollow) { $env:LIGHTBORN_GIANT_FOLLOW_ONLY = 'true' }
        try { $code = Invoke-Watched 'self-test' @('runSelftest', '--no-daemon', '-q') $log $SelfTestLimit $null }
        finally { if ($GiantFollow) { Remove-Item Env:LIGHTBORN_GIANT_FOLLOW_ONLY -ErrorAction SilentlyContinue } }
        $line = Select-String -Path $log -Pattern 'LIGHTBORN SELFTEST (PASS|FAIL).*' | Select-Object -Last 1
        if (-not $line) {
            Get-Content -LiteralPath "$log.err" -ErrorAction SilentlyContinue |
                Select-String -Pattern 'error:|What went wrong|FAILED' | Select-Object -First 12 | ForEach-Object { $_.Line }
            throw "self-test printed no result (exit $code); see $log and $log.err"
        }
        [regex]::Match($line.Line, 'LIGHTBORN SELFTEST (?:PASS|FAIL): \d+ checks').Value
        # Match the verdict itself: check details on the same line can contain the word PASS.
        if ($line.Line -notmatch 'LIGHTBORN SELFTEST PASS') { exit 1 }
    }

    if ($Visual) {
        # Apply production defaults before client mods initialize, rather than midway through a test.
        Remove-TestDirectory 'build\run\clientGameTest'
        & py -3.14 -I tools\prepare_game.py --game-dir build\run\clientGameTest --music-dir .preview\test-music
        if ($LASTEXITCODE -ne 0) { throw 'client test preparation failed' }
        $shotsDir = 'build\run\clientGameTest\screenshots'
        Remove-TestDirectory $shotsDir
        $vlog = Join-Path $root 'build\clientgametest.log'
        $env:LIGHTBORN_CLIENT_TESTS = $Only
        $env:LIGHTBORN_SHOTS = $Shots
        $gradleArgs = @('runClientGameTest', '-x', 'deleteGameTestRunDir', '--no-daemon', '-q')
        if ($Lean) { $gradleArgs += '-Plean' }
        try { $code = Invoke-Watched 'client tests' $gradleArgs $vlog $ClientLimit (Join-Path $root 'build\run\clientGameTest\heartbeat.txt') }
        finally { Remove-Item Env:LIGHTBORN_CLIENT_TESTS, Env:LIGHTBORN_SHOTS -ErrorAction SilentlyContinue }
        # Every verdict, time and failed check, whatever the outcome.
        Select-String -Path $vlog -Pattern 'LIGHTBORN CLIENT (TEST|CHECK|SHOT)' | ForEach-Object { $_.Line -replace '^.*?(LIGHTBORN CLIENT)', '$1' }
        if ($code -ne 0) {
            # Gradle writes compile errors and build failures to stderr, kept beside the log: show them here.
            Get-Content -LiteralPath "$vlog.err" -ErrorAction SilentlyContinue |
                Select-String -Pattern 'error:|What went wrong|FAILED' | Select-Object -First 12 | ForEach-Object { $_.Line }
            throw "client game test failed; see $vlog and $vlog.err"
        }
        if (Test-Path -LiteralPath $shotsDir) {
            Get-ChildItem -LiteralPath $shotsDir -Filter *.png | ForEach-Object { $_.FullName }
        }
    }
} finally {
    if ((Test-Path -LiteralPath $lock) -and (Get-Content -LiteralPath $lock -Raw).Trim() -eq "$PID") { Remove-Item -LiteralPath $lock -Force }
    Pop-Location
}
