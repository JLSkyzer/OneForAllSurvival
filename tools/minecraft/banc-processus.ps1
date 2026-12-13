# Choix des processus d'un banc, à part pour être éprouvé sans lancer le jeu (essai-banc-processus.ps1).

# Les serveurs de CE banc encore en vie : une JVM de serveur, née après le début du script, et dont la ligne de commande
# nomme CETTE copie de travail. Jamais celle d'un autre projet, d'une autre copie ni d'un essai plus ancien.
function Select-ServeurDuBanc($processus, [string]$racine, [datetime]$depart) {
    $chemin = [regex]::Escape($racine.TrimEnd('\', '/').Replace('\', '/')) + '(/|"|;|\s|$)'
    @($processus | Where-Object {
        $_.CommandLine -and $_.CreationDate -gt $depart -and $_.CommandLine -notmatch 'gametest' -and
        $_.CommandLine -match 'forgeserveruserdev|net\.minecraftforge\.bootstrap.*server|--nogui' -and
        $_.CommandLine.Replace('\', '/') -match $chemin
    })
}
