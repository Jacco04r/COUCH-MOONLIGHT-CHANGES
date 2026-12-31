# Aiutante per il PC. Fa tre cose:
#  1. tiene spenta la ricerca automatica delle reti Wi-Fi sulla TV (causa piccoli scatti)
#  2. porta il gioco scelto davanti a Steam Big Picture
#  3. cambia gli Hz del monitor mentre quel gioco e' aperto
# Ogni 15 secondi fa un solo ping alla TV; quando la TV torna in rete riapplica l'impostazione.

# ---------- DA MODIFICARE ----------
$tvAddress = '192.168.1.100'   # indirizzo IP della TV
$gameName = 'CrimsonDesert'    # nome del programma del gioco, senza .exe
$gameHz = 75                   # Hz del monitor mentre il gioco e' aperto
$normalHz = 165                # Hz del monitor quando si chiude
# -----------------------------------

$folder = $PSScriptRoot
$adb = Join-Path $folder 'platform-tools\adb.exe'
$jar = Join-Path $folder 'wifiscan.jar'
$log = Join-Path $folder 'tv-wifi-stabile.log'
$tv = "${tvAddress}:5555"

# Una sola copia alla volta
$isNew = $false
$mutex = New-Object System.Threading.Mutex($true, 'MoonlightF12TvWifi', [ref]$isNew)
if (-not $isNew) { exit }

function Write-Log($text) {
    if ((Test-Path $log) -and (Get-Item $log).Length -gt 100KB) { Set-Content $log '' }
    Add-Content $log ('{0:yyyy-MM-dd HH:mm:ss} {1}' -f (Get-Date), $text)
}

function Start-Guard {
    & $adb disconnect $tv | Out-Null
    & $adb connect $tv | Out-Null
    & $adb -s $tv push $jar /data/local/tmp/wifiscan.jar | Out-Null
    & $adb -s $tv shell 'CLASSPATH=/data/local/tmp/wifiscan.jar setsid nohup app_process / WifiScan guard >> /data/local/tmp/wifiguard.log 2>&1 < /dev/null &' | Out-Null
    Start-Sleep -Seconds 6
    $running = & $adb -s $tv shell 'ps -ef | grep WifiScan | grep -v grep'
    return ("$running" -match 'WifiScan guard')
}

$ping = New-Object System.Net.NetworkInformation.Ping
$applied = $false
$failedPings = 0
$attempts = 0
$shell = New-Object -ComObject WScript.Shell
Add-Type -Namespace F12 -Name Window -MemberDefinition @'
[DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
[DllImport("user32.dll")] public static extern uint GetWindowThreadProcessId(IntPtr h, out uint p);
[DllImport("user32.dll")] public static extern bool ShowWindowAsync(IntPtr h, int n);
[DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
'@
$gameId = 0
$activations = 0
Write-Log 'Avviato'

. (Join-Path $folder 'schermo-hz.ps1')
# Il file segnala che gli Hz sono stati cambiati da qui e vanno ripristinati
$hzMarker = Join-Path $folder 'hz-abbassati.txt'
$tick = -1

while ($true) {
    # Ogni 3 secondi controlla se il gioco si apre o si chiude; il resto ogni 15
    $tick++
    $playing = $null -ne (Get-Process -Name $gameName -ErrorAction SilentlyContinue)
    $lowered = Test-Path $hzMarker
    if ($playing -and -not $lowered) {
        $done = Set-ScreenHz $gameHz
        Set-Content $hzMarker "$gameHz"
        Write-Log "$gameName aperto, monitor a $gameHz Hz: $done"
    } elseif (-not $playing -and $lowered) {
        $done = Set-ScreenHz $normalHz
        # Se non riesce, riprova al giro successivo
        if ($done) { Remove-Item $hzMarker }
        Write-Log "$gameName chiuso, monitor a $normalHz Hz: $done"
    }
    if ($tick % 5 -ne 0) { Start-Sleep -Seconds 3; continue }

    $online = $false
    try { $online = $ping.Send($tvAddress, 1000).Status -eq 'Success' } catch { }

    if (-not $online) {
        $failedPings++
        # Due risposte mancate di fila: la TV e' spenta o si sta riavviando
        if ($failedPings -ge 2) { $applied = $false; $attempts = 0 }
    } else {
        $failedPings = 0
        if (-not $applied -and $attempts -lt 10) {
            $attempts++
            $applied = Start-Guard
            if ($applied) { Write-Log 'Ricerca automatica reti spenta sulla TV' }
            else { Write-Log "Tentativo $attempts non riuscito" }
        }
    }

    # Nel primo minuto circa dopo l'avvio porta il gioco davanti a Steam, poi non lo tocca piu'
    $game = Get-Process -Name $gameName -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($game) {
        if ($game.Id -ne $gameId) {
            $gameId = $game.Id
            $activations = 0
            # Gioco gia' avviato da tempo quando parte questo script: non toccarlo
            if (((Get-Date) - $game.StartTime).TotalSeconds -gt 90) { $activations = 4 }
        }
        if ($activations -lt 4 -and $game.MainWindowHandle -ne 0) {
            $activations++
            $frontId = [uint32]0
            $null = [F12.Window]::GetWindowThreadProcessId([F12.Window]::GetForegroundWindow(), [ref]$frontId)
            $steam = Get-Process -Name steamwebhelper -ErrorAction SilentlyContinue |
                Where-Object { $_.MainWindowTitle -match 'Big Picture' } | Select-Object -First 1
            # Interviene solo se davanti c'e' proprio Steam Big Picture
            if ($steam -and $frontId -eq $steam.Id) {
                $null = [F12.Window]::ShowWindowAsync($steam.MainWindowHandle, 6)
                Start-Sleep -Milliseconds 700
                $null = [F12.Window]::SetForegroundWindow($game.MainWindowHandle)
                $null = $shell.AppActivate($game.Id)
                Write-Log "$gameName portato davanti a Steam"
            }
        }
    }
    Start-Sleep -Seconds 3
}
