# Essai de banc-processus.ps1 (aucun jeu lancé). Usage : & .\tools\minecraft\essai-banc-processus.ps1 ; code 1 si rouge.
. (Join-Path $PSScriptRoot 'banc-processus.ps1')
$depart = [datetime]'2026-12-13 10:00'
$apres = $depart.AddMinutes(2)
function New-Proc($id, $ligne, $ne) { [pscustomobject]@{ ProcessId = $id; CommandLine = $ligne; CreationDate = $ne } }
$procs = @(
    (New-Proc 1 'java -cp D:\x\Copie\build\a.jar BootstrapLauncher --launchTarget forgeserveruserdev' $apres),
    (New-Proc 2 'java -cp D:\x\Copie-bis\build\a.jar --launchTarget forgeserveruserdev' $apres),
    (New-Proc 3 'java -cp D:\x\Copie\build\a.jar --launchTarget forgeserveruserdev' $depart.AddMinutes(-5)),
    (New-Proc 4 'java -cp D:\x\Copie\build\a.jar --launchTarget forgeclientuserdev' $apres),
    (New-Proc 5 'java -Dfml=D:/x/Copie/run-server --nogui' $apres),
    (New-Proc 6 $null $apres),
    (New-Proc 7 'java -cp D:\x\Copie\a.jar net.minecraftforge.bootstrap.ForgeBootstrap --launchTarget forgegametestserveruserdev' $apres)
)
$choisis = (Select-ServeurDuBanc $procs 'D:\x\Copie' $depart | ForEach-Object { $_.ProcessId }) -join ','
if ($choisis -ne '1,5') { Write-Output "ROUGE : attendu 1,5 ; obtenu '$choisis'"; exit 1 }
# Le script du banc doit bien arrêter ce serveur quand il abandonne.
$banc = Get-Content (Join-Path $PSScriptRoot 'deux-clients.ps1') -Raw
if ($banc -notmatch 'banc-processus\.ps1' -or $banc -notmatch 'Select-ServeurDuBanc') { Write-Output 'ROUGE : deux-clients.ps1 ne l''emploie pas'; exit 1 }
Write-Output 'VERT'
