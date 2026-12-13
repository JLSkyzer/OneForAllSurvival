# Usage (depuis la racine du dépôt) : & .\tools\minecraft\deux-clients.ps1
# Banc à deux vrais clients (docs/verifications/deux-clients.md) : UN lancement sous le verrou Minecraft, trois JVM de jeu
# (serveur dédié sans le pack, client a « Robin » dans run/, client b « Maelle » dans run-client2/), coupe-circuit de la
# souris, relevé de la mémoire et du processeur toutes les 5 s (mesures.csv), arrêt du serveur par la console RCON.
# Code de sortie : 0 les deux clients ont fini ; 1 refus ou échec ; 2 alerte (coupe-circuit ou mémoire) : comprendre avant de relancer.
# Paramètres réutilisables (film à deux points de vue) : noms des joueurs, scénario (mode de TelephoneShots), positions des
# fenêtres « x,y » dans la zone de travail du second écran (côte à côte, sans recouvrement, en 1280 x 720).
# -LangueA : langue du client a (« en_us » pour jouer le client anglais) ; b reste en français.
# -Plus : propriétés Gradle ajoutées aux deux clients (par exemple « -PwithVoicePhysics » pour la cagoule).
# -AvecPack : serveur et clients avec le pack (par défaut sans).
# -XmxServeur : tas du serveur (par défaut 3G avec le pack, 2G sans) ; les clients : -Plus « -PjvmXmx=… ».
# -DureeMin : durée annoncée dans la ligne du verrou (« fin estimée HH:mm »).
# -LigneFile : début exact de SA ligne dans la file d'attente (par exemple « OneForAllSurvival — cagoule »), quand
# l'agent s'y est inscrit lui-même. Le script n'attend que derrière les lignes qui précèdent celle-là et ne retire
# qu'elle : plusieurs agents du dépôt partagent le préfixe « OneForAllSurvival ». Sans lui, le script s'inscrit
# avec sa propre ligne (marquée de son pid) et ne retire que celle-ci.
param([int]$MaxMinutes = 25, [int]$RamLibreMinMo = 2000, [string]$NomA = 'Robin', [string]$NomB = 'Maelle',
      [string]$Mode = 'duo', [string]$PositionA = '8,40', [string]$PositionB = '1272,40', [switch]$GarderMonde,
      [string]$Plus = '', [string]$LigneFile = '', [int]$DureeMin = 0,
      [string]$LangueA = 'fr_fr', [switch]$AvecPack, [string]$XmxServeur = '')
$racine = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$ici = $PSScriptRoot
$verrou = Join-Path $env:USERPROFILE '.claude\lancement-minecraft.txt'
$file = Join-Path $env:USERPROFILE '.claude\lancement-minecraft-attente.txt'
$projet = 'OneForAllSurvival'
$script:depart = Get-Date
$libelle = 'deux clients (serveur + 2 clients, 3 JVM, ~15 min)'
$utf8 = New-Object System.Text.UTF8Encoding $false
. (Join-Path $ici 'banc-processus.ps1')

function Read-Lignes($chemin) { if (Test-Path $chemin) { @([IO.File]::ReadAllLines($chemin) | Where-Object { $_.Trim() }) } else { @() } }
# Sa propre ligne de file : celle que l'agent a écrite (-LigneFile), sinon une ligne marquée du pid de ce script.
$maLigne = if ($LigneFile) { $LigneFile } else { "$projet - $libelle - pid $PID" }
function Test-MaLigne($l) { $l.StartsWith($maLigne) }
function Test-Libre { (Read-Lignes $verrou).Count -eq 0 -and ((Read-Lignes $file).Count -eq 0 -or (Test-MaLigne @(Read-Lignes $file)[0])) }

# Console RCON du serveur de développement (mot de passe lu dans run-server/server.properties, jamais affiché).
function Send-Rcon([string]$commande) {
    $p = @{}
    Get-Content (Join-Path $racine 'run-server\server.properties') | ForEach-Object { if ($_ -match '^([^#=]+)=(.*)$') { $p[$matches[1]] = $matches[2] } }
    $c = New-Object Net.Sockets.TcpClient
    $c.Connect('127.0.0.1', [int]$p['rcon.port'])
    $s = $c.GetStream()
    $s.ReadTimeout = 10000
    function Write-Paquet($id, $type, $corps) {
        $b = [Text.Encoding]::UTF8.GetBytes($corps)
        $m = New-Object IO.MemoryStream
        $w = New-Object IO.BinaryWriter $m
        $w.Write([int](10 + $b.Length)); $w.Write([int]$id); $w.Write([int]$type); $w.Write($b); $w.Write([byte]0); $w.Write([byte]0)
        $a = $m.ToArray(); $s.Write($a, 0, $a.Length)
    }
    function Read-Paquet {
        $r = New-Object IO.BinaryReader $s
        $n = $r.ReadInt32(); $id = $r.ReadInt32(); [void]$r.ReadInt32()
        $corps = [Text.Encoding]::UTF8.GetString($r.ReadBytes($n - 8)).TrimEnd([char]0)
        @{ id = $id; corps = $corps }
    }
    Write-Paquet 1 3 $p['rcon.password']
    if ((Read-Paquet).id -eq -1) { $c.Close(); throw 'RCON : mot de passe refusé' }
    Write-Paquet 2 2 $commande
    $rep = (Read-Paquet).corps
    $c.Close()
    $rep
}

function Test-Rcon { try { $c = New-Object Net.Sockets.TcpClient; $c.Connect('127.0.0.1', 25575); $c.Close(); $true } catch { $false } }

# Les JVM de ce banc : rôle d'après la ligne de commande (jamais celle d'un autre projet).
function Get-Banc {
    # Les Gradle de ce banc : nés après le début du script (leur ligne de commande ne nomme pas toujours le dépôt).
    Get-CimInstance Win32_Process -Filter "Name LIKE 'java%'" | Where-Object {
        $_.CommandLine -match 'OneForAllSurvival' -or ($_.CommandLine -match 'gradle' -and $_.CreationDate -gt $script:depart)
    } | ForEach-Object {
        $l = $_.CommandLine
        $role = if ($l -match 'telephoneShots\.role=a') { 'client-a' } elseif ($l -match 'telephoneShots\.role=b') { 'client-b' }
            elseif ($l -match 'forgeserveruserdev|net\.minecraftforge\.bootstrap.*server|--nogui') { 'serveur' }
            elseif ($l -match 'gradle') { 'gradle' } else { 'autre' }
        [pscustomobject]@{ Pid = [int]$_.ProcessId; Role = $role }
    }
}

if (-not (Test-Libre) -and -not (Read-Lignes $file | Where-Object { Test-MaLigne $_ })) {
    [IO.File]::AppendAllText($file, "$maLigne - $(Get-Date -Format HH:mm)`r`n", $utf8)
    Write-Output "En file ; verrou : $((Read-Lignes $verrou) -join ' | ')"
}
$limite = (Get-Date).AddMinutes(8)
while (-not (Test-Libre)) {
    if ((Get-Date) -gt $limite) { Write-Output 'Toujours occupé après 8 min : relancer ce script pour attendre.'; exit 1 }
    Start-Sleep -Seconds 5
}
if (Test-Rcon) { Write-Output 'Un serveur répond déjà sur le port RCON 25575 : rien.'; exit 1 }

$dossier = Join-Path $racine ('build\lancements-minecraft\' + (Get-Date -Format 'dd-HHmmss') + '-deux-clients')
New-Item -ItemType Directory -Force $dossier | Out-Null
$guet = Start-Job -FilePath (Join-Path $ici 'guet.ps1') -ArgumentList $dossier, ($MaxMinutes + 5)
$journalGuet = Join-Path $dossier 'guet.log'
$essais = 0
while (-not (Test-Path $journalGuet) -or -not (Select-String -Path $journalGuet -Pattern 'guet en place' -Quiet)) {
    if (++$essais -gt 60) { Write-Output "Pas de coupe-circuit : rien n'est lancé."; Stop-Job $guet; exit 1 }
    Start-Sleep -Seconds 1
}
# Relu juste avant d'écrire : on n'écrit que dans un verrou vide.
if ((Read-Lignes $verrou).Count) { Write-Output 'Verrou repris entre-temps : rien.'; New-Item (Join-Path $dossier 'fini') -ItemType File | Out-Null; exit 1 }
$marque = "pid $PID"
# La fin estimée est annoncée à la prise : -DureeMin, sinon le plafond des clients plus le démarrage du serveur.
$finEstimee = (Get-Date).AddMinutes($(if ($DureeMin) { $DureeMin } else { $MaxMinutes + 3 })).ToString('HH:mm')
[IO.File]::WriteAllText($verrou, "$projet - $libelle - $(Get-Date -Format HH:mm) - fin estimée $finEstimee - $marque`r`n", $utf8)
# Seulement sa propre ligne (la première qui commence par elle) : jamais celles des autres agents du dépôt.
$retiree = $false
$reste = @(Read-Lignes $file | Where-Object { if (-not $retiree -and (Test-MaLigne $_)) { $retiree = $true; $false } else { $true } })
[IO.File]::WriteAllText($file, (($reste | ForEach-Object { "$_`r`n" }) -join ''), $utf8)
$code = 1
$alerte = $false
$mesures = Join-Path $dossier 'mesures.csv'
'heure;ram_libre_mo;cpu_total_pct;role;pid;memoire_mo;cpu_pct;chromium_mo' | Out-File -Encoding utf8 $mesures
try {
    Write-Output "Verrou pris à $(Get-Date -Format HH:mm:ss) ; journaux : $dossier"
    Set-Location $racine
    # Le monde du banc repart neuf (le monde de l'E2E, « world », n'est pas touché) ; images d'un passage précédent rangées.
    # -GarderMonde : le monde du serveur est gardé (preuve d'une relance : surnoms, par exemple).
    $aEffacer = @('run\frames-duo', 'run-client2\frames-duo')
    if (-not $GarderMonde) { $aEffacer = @('run-server\deux-clients') + $aEffacer }
    foreach ($d in $aEffacer) { if (Test-Path $d) { Remove-Item -Recurse -Force $d } }
    # -AvecPack : le pack complet des deux côtés (lot M3 : Hospitals, Medical Remedies), sans JEI.
    $communs = '--offline --priority low ' + $(if ($AvecPack) { '-PwithPack -PsansJei' } else { '-PsansPack' })
    $tel = "-PwithMcef -PsansWebDisplays -PjvmXmx=3G -PtelephoneShots=frames-duo -PtelephoneShotsMode=$Mode -PtelephoneShotsServer=127.0.0.1 $Plus"
    if (-not $XmxServeur) { $XmxServeur = if ($AvecPack) { '3G' } else { '2G' } }
    $serveur = Start-Process cmd -ArgumentList "/c .\gradlew.bat $communs -PjvmXmx=$XmxServeur -PserverWorld=deux-clients runServer > `"$dossier\serveur.log`" 2>&1" -WindowStyle Hidden -PassThru
    $debut = Get-Date
    while (-not (Test-Rcon)) {
        if ($serveur.HasExited -or ((Get-Date) - $debut).TotalMinutes -gt 6) { throw 'serveur jamais prêt (RCON muet)' }
        Start-Sleep -Seconds 3
    }
    Write-Output "Serveur prêt à $(Get-Date -Format HH:mm:ss)"
    $a = Start-Process cmd -ArgumentList "/c .\gradlew.bat $communs $tel -PtelephoneShotsLangue=$LangueA -PtelephoneShotsRole=a -PtelephoneShotsAutre=$NomB -PfenetrePosition=$PositionA runClient --args=--username=$NomA > `"$dossier\client-a.log`" 2>&1" -WindowStyle Hidden -PassThru
    # Le second Gradle part une fois le premier client lancé : les deux ne recopient pas Chromium en même temps.
    $debut = Get-Date
    while (-not (Get-Banc | Where-Object Role -eq 'client-a')) {
        if ($a.HasExited -or ((Get-Date) - $debut).TotalMinutes -gt 5) { throw 'client a jamais lancé' }
        Start-Sleep -Seconds 2
    }
    Start-Sleep -Seconds 15
    $b = Start-Process cmd -ArgumentList "/c .\gradlew.bat $communs $tel -PtelephoneShotsLangue=fr_fr -PtelephoneShotsRole=b -PtelephoneShotsAutre=$NomA -PfenetrePosition=$PositionB -Pclient2Nom=$NomB runClient2 > `"$dossier\client-b.log`" 2>&1" -WindowStyle Hidden -PassThru
    Write-Output "Clients lancés à $(Get-Date -Format HH:mm:ss)"
    $nCoeurs = [Environment]::ProcessorCount
    $avant = @{}
    $fin = (Get-Date).AddMinutes($MaxMinutes)
    while (-not ($a.HasExited -and $b.HasExited)) {
        if ((Get-Date) -gt $fin) { Write-Output 'Durée maximale atteinte : clients arrêtés.'; $alerte = $true; break }
        if (Test-Path (Join-Path $dossier 'alerte')) { Write-Output 'Coupe-circuit déclenché.'; $alerte = $true; break }
        $os = Get-CimInstance Win32_OperatingSystem
        $libre = [int]($os.FreePhysicalMemory / 1KB)
        $cpu = (Get-CimInstance Win32_Processor | Measure-Object -Property LoadPercentage -Average).Average
        $chromium = [int]((Get-Process -Name 'jcef_helper' -ErrorAction SilentlyContinue | Measure-Object WorkingSet64 -Sum).Sum / 1MB)
        $heure = Get-Date -Format 'HH:mm:ss'
        foreach ($j in Get-Banc) {
            $p = Get-Process -Id $j.Pid -ErrorAction SilentlyContinue
            if (-not $p) { continue }
            $t = $p.TotalProcessorTime.TotalSeconds
            $pct = if ($avant.ContainsKey($j.Pid)) { [math]::Round(100 * ($t - $avant[$j.Pid].t) / ((Get-Date) - $avant[$j.Pid].d).TotalSeconds / $nCoeurs, 1) } else { '' }
            $avant[$j.Pid] = @{ t = $t; d = Get-Date }
            "$heure;$libre;$cpu;$($j.Role);$($j.Pid);$([int]($p.WorkingSet64 / 1MB));$pct;$chromium" | Out-File -Append -Encoding utf8 $mesures
        }
        if ($libre -lt $RamLibreMinMo) { Write-Output "ALERTE mémoire : $libre Mo libres ; clients arrêtés."; $alerte = $true; break }
        Start-Sleep -Seconds 5
    }
    # La garde a pu fermer les deux clients entre deux tours : la boucle sort alors sans avoir lu son alerte.
    if (-not $alerte -and (Test-Path (Join-Path $dossier 'alerte'))) { Write-Output 'Coupe-circuit déclenché.'; $alerte = $true }
    if ($alerte) {
        foreach ($j in Get-Banc | Where-Object { $_.Role -like 'client-*' }) { Stop-Process -Id $j.Pid -Force -ErrorAction SilentlyContinue }
    }
    Write-Output "Clients finis à $(Get-Date -Format HH:mm:ss) ; arrêt du serveur : $(Send-Rcon 'stop')"
    $serveur.WaitForExit(180000) | Out-Null
    $code = if ($alerte) { 2 } else { 0 }
} catch {
    Write-Output "ÉCHEC : $_"
    if (Test-Rcon) { try { Send-Rcon 'stop' | Out-Null } catch { } }
    $code = 1
} finally {
    # Un serveur encore en vie (jamais prêt : la console ne l'atteint pas, et il n'est pas un fils de cmd) garderait le
    # port et la mémoire alors que le verrou est rendu : les JVM de serveur de ce banc, et elles seules, sont arrêtées.
    if ($code -eq 1) {
        foreach ($s in Select-ServeurDuBanc (Get-CimInstance Win32_Process -Filter "Name LIKE 'java%'") $racine $script:depart) {
            Stop-Process -Id $s.ProcessId -Force -ErrorAction SilentlyContinue
            Write-Output "Serveur resté lancé, arrêté (pid $($s.ProcessId))."
        }
        if ($serveur -and -not $serveur.HasExited) { Stop-Process -Id $serveur.Id -Force -ErrorAction SilentlyContinue }
    }
    if ((Read-Lignes $verrou) -join '' -match [regex]::Escape($marque)) { [IO.File]::WriteAllText($verrou, '', $utf8) }
    New-Item (Join-Path $dossier 'fini') -ItemType File -Force | Out-Null
    Wait-Job $guet -Timeout 10 | Out-Null
    Stop-Job $guet -ErrorAction SilentlyContinue
    Write-Output "Verrou libéré à $(Get-Date -Format HH:mm:ss)"
}
foreach ($c in 'client-a', 'client-b') {
    $l = Join-Path $dossier "$c.log"
    if (Test-Path $l) { Write-Output "$c : $((Select-String -Path $l -Pattern '\[telephone\].*bilan' | Select-Object -Last 1).Line)" }
}
exit $code
