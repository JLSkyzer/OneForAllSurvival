# Blesse

**phrases courtes, définir chaque terme, exemple concret, messages d'erreur exacts**


# Blesse

**Blessé** = joueur à terre : **90 s** à attendre un médecin, puis se relève seul.

**À terre** = mis à terre par un joueur ou un monstre (Overworld/Nether seulement).

**Mort** = joueur décédé : pas de soin possible.

**Plancher des blessés** = **2 cœurs** de vie minimale : aucun dégât ne descend plus bas.

**Relèvement** = geste du médecin ou du garde-fou : **10 s** au sol, puis **30 s** convalescence.

**Défibrillation** = choc électrique via défibrillateur : **60 s** grâce, **40 %** de la vie rendue.

**Médecin** = soigne à terre : pas de plafond, mains propres **5 min**.

**Garde-fou** = soigne comme un médecin, pas de rôle.

**Équipe** = soigne comme un médecin, pas de rôle.

**Hôpital** = soigne comme un médecin, pas de rôle.

**Convalescence** = **30 s** après un relevage : un nouveau relevage la remet à cette durée.

## Erreurs possibles

* **« Relèvement impossible »** = patient mort, ou pas de médecin.
* **« Soin impossible »** = patient à terre (pas de médecin).
* **« Soin inutile »** = patient mort, ou dossier médical plein (max **200 lignes**).
* **« Défibrillateur vide »** = batterie **< 1000 FE**.
* **« Plâtre refusé »** = médecin absent, ou fracture déjà plâtrée.
* **« Garde-fou refusé »** = pas de rôle de garde-fou.
