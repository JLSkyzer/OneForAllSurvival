package dev.oneforallsurvival.medical;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Réglages du médecin. Fichier SERVER ({@code oneforallsurvival-medical.toml}), sections {@code medical} et {@code
 * wounds} (blessures durables, lot M4). Les lecteurs retombent sur les valeurs par défaut tant que le fichier n'est pas
 * chargé.
 */
public final class MedicalConfig {

    /** Depuis le 19/12/2026 : les premiers secours de tout le monde soignent jusqu'à 50 % d'une partie ; le médecin (ses gestes, quel que soit l'objet) et le lit d'hôpital vont jusqu'à 100 %. */
    static final double DEFAULT_FIRST_AID_CAP = 0.5;
    static final double DEFAULT_FLOOR_HEARTS = 2.0;
    static final double DEFAULT_CRITICAL_LIMB_FLOOR = 1.0;
    static final double DEFAULT_WOUNDED_SPRINT = -0.30;
    static final int DEFAULT_LAVA_DEATH_SECONDS = 5;
    /** Depuis le 19/12/2026 : 90 s à terre (c'était 300 s, clé {@code downedSeconds}, supprimée et ignorée). */
    static final int DEFAULT_DOWNED_TIME_SECONDS = 90;
    static final double DEFAULT_DOWNED_SPEED = -0.50;
    /** Après un relevage, un mob ne remet pas à terre pendant ce délai (secondes de convalescence écoulées). */
    static final int DEFAULT_REVIVE_GRACE_SECONDS = 60;
    /** Vie rendue à un relevé, en pour cent de sa vie maximale (le plancher des blessés, 2 cœurs, en est le minimum). */
    static final int DEFAULT_REVIVE_HEALTH_PERCENT = 40;
    static final double DEFAULT_DEFIB_BONUS_HEARTS = 1.0;
    static final int DEFAULT_DEFIB_CAPACITY = 3000;
    static final int DEFAULT_DEFIB_COST = 1000;
    static final int DEFAULT_DEFIB_USE_TICKS = 20;
    static final int DEFAULT_DEFIB_COOLDOWN_SECONDS = 10;
    static final int DEFAULT_ASSAULT_TRACE_MAX = 500;
    static final int DEFAULT_LAST_BLOW_MINUTES = 30;
    static final int DEFAULT_RECORD_MAX_LINES = 200;
    static final int DEFAULT_RECORD_NOTE_MAX = 200;
    static final int DEFAULT_RECORD_COPY_LINES = 30;
    static final int DEFAULT_DOCTOR_REVIVE_SECONDS = 10;
    static final int DEFAULT_CONVALESCENCE_SECONDS = 300;

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.DoubleValue FIRST_AID_CAP;
    private static final ForgeConfigSpec.IntValue REGEN_SECONDS;
    private static final ForgeConfigSpec.DoubleValue REGEN_POINTS;
    private static final ForgeConfigSpec.IntValue REGEN_REST_FACTOR;
    private static final ForgeConfigSpec.IntValue REGEN_PAUSE_SECONDS;
    private static final ForgeConfigSpec.IntValue REGEN_MIN_FOOD;
    private static final ForgeConfigSpec.DoubleValue REGEN_CAP_FRACTION;
    private static final ForgeConfigSpec.IntValue BLEED_LIGHT_NATURAL_SECONDS;
    private static final ForgeConfigSpec.IntValue FRACTURE_NATURAL_MINUTES;
    private static final ForgeConfigSpec.IntValue FRACTURE_OPEN_NATURAL_MINUTES;
    private static final ForgeConfigSpec.IntValue FRACTURE_SLEEP_BONUS_MINUTES;
    private static final ForgeConfigSpec.DoubleValue FLOOR_HEARTS;
    private static final ForgeConfigSpec.DoubleValue CRITICAL_LIMB_FLOOR;
    private static final ForgeConfigSpec.DoubleValue WOUNDED_SPRINT;
    private static final ForgeConfigSpec.IntValue LAVA_DEATH_SECONDS;
    private static final ForgeConfigSpec.IntValue DOWNED_TIME_SECONDS;
    private static final ForgeConfigSpec.BooleanValue MOB_KNOCKOUT;
    private static final ForgeConfigSpec.BooleanValue DOWNED_MOBS_FLEE;
    private static final ForgeConfigSpec.IntValue REVIVE_GRACE_SECONDS;
    private static final ForgeConfigSpec.IntValue REVIVE_HEALTH_PERCENT;
    private static final ForgeConfigSpec.DoubleValue DOWNED_SPEED;
    private static final ForgeConfigSpec.DoubleValue DEFIB_BONUS_HEARTS;
    private static final ForgeConfigSpec.IntValue DEFIB_CAPACITY;
    private static final ForgeConfigSpec.IntValue DEFIB_COST;
    private static final ForgeConfigSpec.IntValue DEFIB_USE_TICKS;
    private static final ForgeConfigSpec.IntValue DEFIB_COOLDOWN_SECONDS;
    private static final ForgeConfigSpec.IntValue ASSAULT_TRACE_MAX;
    private static final ForgeConfigSpec.IntValue LAST_BLOW_MINUTES;
    private static final ForgeConfigSpec.IntValue RECORD_MAX_LINES;
    private static final ForgeConfigSpec.IntValue RECORD_NOTE_MAX;
    private static final ForgeConfigSpec.IntValue RECORD_COPY_LINES;
    private static final ForgeConfigSpec.IntValue DOCTOR_REVIVE_SECONDS;
    private static final ForgeConfigSpec.IntValue CONVALESCENCE_SECONDS;
    private static final ForgeConfigSpec.ConfigValue<String> CANONICAL_BLOOD_TYPE;
    private static final ForgeConfigSpec.DoubleValue BLEED_LIGHT_POINTS;
    private static final ForgeConfigSpec.DoubleValue BLEED_SEVERE_POINTS;
    private static final ForgeConfigSpec.DoubleValue BLEED_INTERNAL_POINTS;
    private static final ForgeConfigSpec.IntValue BLEED_LIGHT_SECONDS;
    private static final ForgeConfigSpec.IntValue BLEED_SEVERE_SECONDS;
    private static final ForgeConfigSpec.IntValue BLEED_INTERNAL_SECONDS;
    private static final ForgeConfigSpec.DoubleValue BLEED_LOSS_POINTS;
    private static final ForgeConfigSpec.IntValue INTERNAL_SLOW_FACTOR;
    private static final ForgeConfigSpec.DoubleValue FRACTURE_FALL_POINTS;
    private static final ForgeConfigSpec.DoubleValue FRACTURE_HIT_POINTS;
    private static final ForgeConfigSpec.DoubleValue FRACTURE_OPEN_POINTS;
    private static final ForgeConfigSpec.DoubleValue FRACTURE_OPEN_CHANCE;
    private static final ForgeConfigSpec.DoubleValue FRACTURE_HIDDEN_CHANCE;
    private static final ForgeConfigSpec.DoubleValue SPLINT_REDUCTION;
    private static final ForgeConfigSpec.IntValue CONSOLIDATION_MINUTES;
    private static final ForgeConfigSpec.BooleanValue DOCTOR_CAST_AT_ONCE;
    private static final ForgeConfigSpec.IntValue CORTICOID_BONUS_MINUTES;
    private static final ForgeConfigSpec.IntValue CORTICOID_MAX_DOSES;
    private static final ForgeConfigSpec.IntValue INFECTION_CHECK_SECONDS;
    private static final ForgeConfigSpec.DoubleValue INFECTION_BASE_CHANCE;
    private static final ForgeConfigSpec.DoubleValue INFECTION_DIRTY_HANDS_FACTOR;
    private static final ForgeConfigSpec.DoubleValue INFECTION_DIRTY_INSTRUMENT_FACTOR;
    private static final ForgeConfigSpec.IntValue INFECTION_LOCAL_MINUTES;
    private static final ForgeConfigSpec.IntValue INFECTION_FEVER_MINUTES;
    private static final ForgeConfigSpec.IntValue INFECTION_SEVERE_SECONDS;
    private static final ForgeConfigSpec.DoubleValue INFECTION_LOSS_POINTS;
    private static final ForgeConfigSpec.IntValue ANTIBIOTIC_DOSES;
    private static final ForgeConfigSpec.IntValue DOSE_GAP_SECONDS;
    private static final ForgeConfigSpec.IntValue CLEAN_HANDS_MINUTES;
    private static final ForgeConfigSpec.IntValue PAINKILLER_SECONDS;
    private static final ForgeConfigSpec.IntValue OPIOID_SECONDS;
    private static final ForgeConfigSpec.IntValue PILL_REPEAT_SECONDS;
    private static final ForgeConfigSpec.BooleanValue KEEP_ORIGINAL_PILL_EFFECTS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("Médecin : soins et premiers secours.").push("medical");
        FIRST_AID_CAP = builder
                .comment("Plafond des premiers secours, en fraction de la vie maximale d'une partie du corps (0,5 :",
                        "un bandage ou un pansement ne remonte jamais une partie au-delà de la moitié ; 1,0 = pas de",
                        "plafond). Le médecin, le lit d'hôpital et les soins de médecin ne sont pas plafonnés.",
                        "S'applique aux objets de premiers secours dont les données (medical_items) ne donnent pas leur",
                        "propre plafond. Un fichier déjà écrit garde sa valeur : une ancienne valeur de 1,0 (jar du",
                        "19/12/2026) reste à 1,0 tant qu'on ne la remet pas à 0,5.")
                .defineInRange("firstAidCeiling", DEFAULT_FIRST_AID_CAP, 0.05, 1.0);
        FLOOR_HEARTS = builder
                .comment("Plancher des blessés, en cœurs de la barre de vie : un dégât du monde (chute, feu, lave,",
                        "noyade, asphyxie, faim…) ne descend jamais plus bas ; le joueur reste en vie, blessé. Un autre joueur",
                        "et, dans l'Overworld et le Nether, un mob (réglage mobKnockout) mettent à terre à ce niveau ; le vide",
                        "et /kill (tag de types de dégâts oneforallsurvival:always_lethal) tuent encore.")
                .defineInRange("floorHearts", DEFAULT_FLOOR_HEARTS, 0.5, 10.0);
        CRITICAL_LIMB_FLOOR = builder
                .comment("Points que la tête et le torse (les parties qui tuent sous First Aid) gardent toujours face à",
                        "un dégât du monde (1,0 : un demi-cœur).")
                .defineInRange("criticalLimbFloor", DEFAULT_CRITICAL_LIMB_FLOOR, 0.5, 4.0);
        WOUNDED_SPRINT = builder
                .comment("Vitesse de sprint d'un blessé ou d'un convalescent, en fraction ajoutée (-0,30 : 30 % plus lent).",
                        "La marche, le minage et le combat ne sont pas touchés : l'effet Blessé prévient, il ne gêne pas.")
                .defineInRange("woundedSprint", DEFAULT_WOUNDED_SPRINT, -0.9, 0.0);
        LAVA_DEATH_SECONDS = builder
                .comment("Temps passé d'affilée dans la lave, en secondes, au-delà duquel la lave tue malgré le plancher des",
                        "blessés (5 : cinq secondes). C'est la seule exception du monde qui ne laisse pas blessé ; le feu qui",
                        "continue de brûler après la sortie de la lave ne tue toujours pas. 0 : la lave ne tue jamais.")
                .defineInRange("lavaDeathSeconds", DEFAULT_LAVA_DEATH_SECONDS, 0, 120);
        DOWNED_TIME_SECONDS = builder
                .comment("Temps qu'un joueur mis à terre (par un joueur ou par un mob) attend un médecin, en secondes de jeu",
                        "connecté (90 : une minute et demie). Passé ce délai, il se relève seul, au plancher des blessés.",
                        "Clé créée le 19/12/2026 (ancienne clé : downedSeconds, valeur 300 supprimée et ignorée) : un",
                        "fichier déjà écrit ne ressuscite donc pas les cinq minutes.")
                .defineInRange("downedTimeSeconds", DEFAULT_DOWNED_TIME_SECONDS, 1, 3600);
        MOB_KNOCKOUT = builder
                .comment("Vrai : un mob (zombie, squelette et sa flèche, creeper, araignée, piglin, blaze, ghast, loup,",
                        "golem…) dont le coup viderait le joueur jusqu'au plancher des blessés le met à terre, dans",
                        "l'Overworld et le Nether seulement. Dans les autres dimensions un mob laisse seulement blessé,",
                        "comme tout dégât du monde sans auteur mob (chute, feu, noyade, faim, lave…). Faux : un mob laisse",
                        "toujours blessé. Un autre joueur met toujours à terre, partout.")
                .define("mobKnockout", true);
        DOWNED_MOBS_FLEE = builder
                .comment("Vrai : un monstre à moins de 8 blocs d'un joueur à terre s'éloigne de lui. Quel que soit ce",
                        "réglage, tout mob qui visait un joueur à terre perd sa cible et ne la reprend pas.")
                .define("downedMobsFlee", true);
        REVIVE_HEALTH_PERCENT = builder
                .comment("Vie rendue à un joueur qu'on relève (médecin, défibrillateur, fin du temps à terre), en pour cent de",
                        "sa vie maximale : 40 = quatre cœurs sur dix, répartis sur le corps. Jamais moins que le plancher des",
                        "blessés (floorHearts). Le défibrillateur y ajoute defibBonusHearts.")
                .defineInRange("reviveHealthPercent", DEFAULT_REVIVE_HEALTH_PERCENT, 0, 100);
        REVIVE_GRACE_SECONDS = builder
                .comment("Secondes de grâce après un relevage (médecin, défibrillateur, fin du temps à terre) : un mob ne",
                        "remet pas à terre (le plancher des blessés retient le coup comme avant) et les mobs qui visaient",
                        "le joueur l'oublient. Pris sur la convalescence : pas plus long qu'elle. 0 : aucune grâce.")
                .defineInRange("reviveGraceSeconds", DEFAULT_REVIVE_GRACE_SECONDS, 0, 600);
        DOWNED_SPEED = builder
                .comment("Vitesse de déplacement d'un joueur à terre, en fraction ajoutée (-0,50 : deux fois plus lent,",
                        "en plus du ramper).")
                .defineInRange("downedSpeed", DEFAULT_DOWNED_SPEED, -0.95, 0.0);
        DEFIB_BONUS_HEARTS = builder
                .comment("Cœurs de la barre de vie rendus en plus du plancher par un relevage au défibrillateur.")
                .defineInRange("defibBonusHearts", DEFAULT_DEFIB_BONUS_HEARTS, 0.0, 10.0);
        DEFIB_CAPACITY = builder
                .comment("Capacité de la batterie du défibrillateur, en FE (3 000 : trois chocs).")
                .defineInRange("defibCapacity", DEFAULT_DEFIB_CAPACITY, 1, 1000000);
        DEFIB_COST = builder
                .comment("Énergie que coûte un choc de défibrillateur, en FE.")
                .defineInRange("defibCost", DEFAULT_DEFIB_COST, 1, 1000000);
        DEFIB_USE_TICKS = builder
                .comment("Durée du geste du défibrillateur, en tics (20 : une seconde). Interrompu comme un soin :",
                        "bouger, un coup, trop de distance.")
                .defineInRange("defibUseTicks", DEFAULT_DEFIB_USE_TICKS, 1, 1200);
        DEFIB_COOLDOWN_SECONDS = builder
                .comment("Délai entre deux chocs d'un même défibrillateur, en secondes.")
                .defineInRange("defibCooldownSeconds", DEFAULT_DEFIB_COOLDOWN_SECONDS, 0, 600);
        ASSAULT_TRACE_MAX = builder
                .comment("Lignes que garde le registre caché des mises à terre et des achèvements (lu par /medical",
                        "traces, niveau 2) ; les plus anciennes partent au-delà.")
                .defineInRange("assaultTraceMax", DEFAULT_ASSAULT_TRACE_MAX, 10, 10000);
        LAST_BLOW_MINUTES = builder
                .comment("Minutes (temps du monde) pendant lesquelles le stéthoscope du médecin lit la nature du dernier",
                        "coup reçu par un joueur (tranchante, contondante, projectile, chute, brûlure, électricité).")
                .defineInRange("lastBlowMinutes", DEFAULT_LAST_BLOW_MINUTES, 1, 1440);
        RECORD_MAX_LINES = builder
                .comment("Lignes que garde le dossier médical d'un joueur ; les plus anciennes partent au-delà, les",
                        "notes des médecins en dernier.")
                .defineInRange("recordMaxLines", DEFAULT_RECORD_MAX_LINES, 10, 2000);
        RECORD_NOTE_MAX = builder
                .comment("Longueur d'une note de médecin au dossier, en caractères.")
                .defineInRange("recordNoteMax", DEFAULT_RECORD_NOTE_MAX, 10, 500);
        RECORD_COPY_LINES = builder
                .comment("Lignes (les plus récentes) que porte la copie d'un dossier remise au patient.")
                .defineInRange("recordCopyLines", DEFAULT_RECORD_COPY_LINES, 1, 200);
        DOCTOR_REVIVE_SECONDS = builder
                .comment("Durée du relevage d'un joueur à terre par un médecin (accroupi, main vide, clic droit sur le",
                        "joueur à terre), en secondes. Interrompu comme un soin : bouger, un coup, trop de distance.")
                .defineInRange("doctorReviveSeconds", DEFAULT_DOCTOR_REVIVE_SECONDS, 1, 120);
        CONVALESCENCE_SECONDS = builder
                .comment("Durée de la convalescence donnée après tout relevage (médecin, garde-fou, défibrillateur,",
                        "commande de l'équipe), en secondes de jeu connecté. Elle ne se cumule pas : un nouveau",
                        "relevage la remet à cette durée au plus, jamais à la somme.")
                .defineInRange("convalescenceSeconds", DEFAULT_CONVALESCENCE_SECONDS, 1, 3600);
        CANONICAL_BLOOD_TYPE = builder
                .comment("Groupe sanguin donné à tout le monde par le mod (Hospitals). Il n'est montré nulle part :",
                        "le changer ne change rien en jeu.")
                .defineInList("canonicalBloodType", BloodNeutralRules.CANONICAL, BloodNeutralRules.TYPES);
        builder.pop();
        builder.comment("Médecin : blessures durables (saignement, fracture, infection) et médicaments.").push("wounds");
        BLEED_LIGHT_POINTS = builder
                .comment("Points retirés à une partie par un seul coup pour la faire saigner (saignement léger).")
                .defineInRange("bleedLightPoints", 3.0, 0.5, 20.0);
        BLEED_SEVERE_POINTS = builder
                .comment("Points retirés à un membre par un seul coup pour un saignement grave.")
                .defineInRange("bleedSeverePoints", 4.0, 0.5, 20.0);
        BLEED_INTERNAL_POINTS = builder
                .comment("Points retirés au torse par un seul coup pour une hémorragie interne.")
                .defineInRange("bleedInternalPoints", 4.0, 0.5, 20.0);
        BLEED_LIGHT_SECONDS = builder
                .comment("Secondes entre deux pertes d'un saignement léger.")
                .defineInRange("bleedLightSeconds", 8, 1, 600);
        BLEED_SEVERE_SECONDS = builder
                .comment("Secondes entre deux pertes d'un saignement grave.")
                .defineInRange("bleedSevereSeconds", 4, 1, 600);
        BLEED_INTERNAL_SECONDS = builder
                .comment("Secondes entre deux pertes d'une hémorragie interne.")
                .defineInRange("bleedInternalSeconds", 6, 1, 600);
        BLEED_LOSS_POINTS = builder
                .comment("Points perdus à chaque intervalle.")
                .defineInRange("bleedLossPoints", 0.5, 0.1, 4.0);
        INTERNAL_SLOW_FACTOR = builder
                .comment("Facteur d'allongement de l'intervalle d'une hémorragie interne après un premier secours.")
                .defineInRange("internalSlowFactor", 3, 1, 20);
        FRACTURE_FALL_POINTS = builder
                .comment("Points retirés à une jambe ou un pied par une chute pour le fracturer.")
                .defineInRange("fractureFallPoints", 3.0, 0.5, 20.0);
        FRACTURE_HIT_POINTS = builder
                .comment("Points retirés à un membre par un coup violent pour le fracturer.")
                .defineInRange("fractureHitPoints", 4.0, 0.5, 20.0);
        FRACTURE_OPEN_POINTS = builder
                .comment("Points à partir desquels une fracture peut être ouverte.")
                .defineInRange("fractureOpenPoints", 4.0, 0.5, 20.0);
        FRACTURE_OPEN_CHANCE = builder
                .comment("Chance d'une fracture ouverte au-delà de fractureOpenPoints.")
                .defineInRange("fractureOpenChance", 0.35, 0.0, 1.0);
        FRACTURE_HIDDEN_CHANCE = builder
                .comment("Part des fractures cachées.")
                .defineInRange("fractureHiddenChance", 0.3, 0.0, 1.0);
        SPLINT_REDUCTION = builder
                .comment("Part du malus de fracture ôtée par l'attelle.")
                .defineInRange("splintReduction", 0.5, 0.0, 1.0);
        CONSOLIDATION_MINUTES = builder
                .comment("Temps du monde entre le plâtre et la guérison, en minutes.")
                .defineInRange("consolidationMinutes", 60, 1, 1440);
        DOCTOR_CAST_AT_ONCE = builder
                .comment("Vrai : le plâtre posé par un médecin (ou l'équipe) retire la fracture aussitôt, sans attendre",
                        "consolidationMinutes. Faux : le plâtre consolide pendant consolidationMinutes (ancien comportement).")
                .define("doctorCastAtOnce", true);
        CORTICOID_BONUS_MINUTES = builder
                .comment("Minutes ôtées au temps de consolidation restant par dose de corticoïde.")
                .defineInRange("corticoidBonusMinutes", 6, 0, 1440);
        CORTICOID_MAX_DOSES = builder
                .comment("Doses de corticoïde comptées par fracture.")
                .defineInRange("corticoidMaxDoses", 3, 0, 20);
        INFECTION_CHECK_SECONDS = builder
                .comment("Secondes entre deux contrôles d'une plaie ouverte.")
                .defineInRange("infectionCheckSeconds", 60, 1, 3600);
        INFECTION_BASE_CHANCE = builder
                .comment("Chance d'infection de base à chaque contrôle.")
                .defineInRange("infectionBaseChance", 0.02, 0.0, 1.0);
        INFECTION_DIRTY_HANDS_FACTOR = builder
                .comment("Multiplicateur du risque quand le soignant a les mains sales.")
                .defineInRange("infectionDirtyHandsFactor", 3.0, 1.0, 100.0);
        INFECTION_DIRTY_INSTRUMENT_FACTOR = builder
                .comment("Multiplicateur du risque avec un instrument sale.")
                .defineInRange("infectionDirtyInstrumentFactor", 5.0, 1.0, 100.0);
        INFECTION_LOCAL_MINUTES = builder
                .comment("Minutes connecté avant qu'une infection locale devienne une fièvre.")
                .defineInRange("infectionLocalMinutes", 20, 1, 1440);
        INFECTION_FEVER_MINUTES = builder
                .comment("Minutes connecté avant qu'une fièvre devienne une infection grave.")
                .defineInRange("infectionFeverMinutes", 20, 1, 1440);
        INFECTION_SEVERE_SECONDS = builder
                .comment("Secondes entre deux pertes de vie au torse d'une infection grave.")
                .defineInRange("infectionSevereSeconds", 10, 1, 600);
        INFECTION_LOSS_POINTS = builder
                .comment("Points perdus au torse à chaque intervalle d'une infection grave.")
                .defineInRange("infectionLossPoints", 0.5, 0.1, 4.0);
        ANTIBIOTIC_DOSES = builder
                .comment("Doses d'une famille d'antibiotiques pour guérir une infection locale ou fiévreuse.")
                .defineInRange("antibioticDoses", 3, 1, 20);
        DOSE_GAP_SECONDS = builder
                .comment("Écart minimal entre deux doses comptées, en secondes.")
                .defineInRange("doseGapSeconds", 120, 0, 3600);
        CLEAN_HANDS_MINUTES = builder
                .comment("Durée des mains propres après un lavage, en minutes.")
                .defineInRange("cleanHandsMinutes", 5, 1, 120);
        PAINKILLER_SECONDS = builder
                .comment("Secondes de suspension des malus par un antalgique.")
                .defineInRange("painkillerSeconds", 90, 1, 3600);
        OPIOID_SECONDS = builder
                .comment("Secondes de suspension des malus par un opioïde.")
                .defineInRange("opioidSeconds", 240, 1, 3600);
        PILL_REPEAT_SECONDS = builder
                .comment("Écart sous lequel la même famille de pilules ne fait rien de plus et donne la nausée.")
                .defineInRange("pillRepeatSeconds", 120, 0, 3600);
        KEEP_ORIGINAL_PILL_EFFECTS = builder
                .comment("Vrai : les pilules utiles gardent en plus les effets que leur mod d'origine leur donne",
                        "(régénération, force, bonus de vie…). Faux : elles ne font que ce que ce mod définit.")
                .define("keepOriginalPillEffects", false);
        builder.pop();
        builder.comment("Médecin : guérison naturelle. Seuls guérissent d'eux-mêmes : le saignement léger, les fractures",
                "et la régénération lente (plafonnée à une fraction du maximum de chaque partie). L'infection (à aucun",
                "stade, ni par le temps ni par une nuit dormie) et le saignement grave ou interne (même sous garrot ou",
                "ralenti) exigent un médecin ou un traitement. Un délai de 0 coupe la règle correspondante.")
                .push("natural");
        REGEN_SECONDS = builder
                .comment("Régénération lente de la vie des parties du corps (First Aid coupe la régénération de",
                        "Minecraft) : secondes de jeu connecté entre deux pas, éveillé (90 : une partie de 4 points",
                        "se remplit en 12 minutes). 0 = pas de régénération. Une partie qui saigne ou qui est",
                        "infectée ne régénère pas. Le lit d'hôpital reste plus rapide (moniteur, perfusion) et n'est",
                        "pas plafonné.")
                .defineInRange("regenSeconds", 90, 0, 600);
        REGEN_POINTS = builder
                .comment("Points de partie rendus à chaque pas de régénération (une partie ordinaire a 4 points).")
                .defineInRange("regenPoints", 0.5, 0.1, 4.0);
        REGEN_REST_FACTOR = builder
                .comment("Allongé ou endormi (lit, lit d'hôpital), la régénération va ce nombre de fois plus vite.")
                .defineInRange("regenRestFactor", 3, 1, 20);
        REGEN_PAUSE_SECONDS = builder
                .comment("Secondes sans dégât (hors saignement et infection) avant que la régénération reprenne.")
                .defineInRange("regenCombatPauseSeconds", 20, 0, 600);
        REGEN_MIN_FOOD = builder
                .comment("Niveau de faim minimal (0 à 20, 6 = on peut sprinter) pour régénérer.")
                .defineInRange("regenMinFood", 6, 0, 20);
        REGEN_CAP_FRACTION = builder
                .comment("Plafond de la régénération lente, en fraction du maximum de chaque partie (0,5 : une partie à",
                        "4 points ne monte pas au-delà de 2). 1,0 = plus de plafond. Une partie déjà au-dessus n'est pas",
                        "abaissée, elle ne monte simplement plus. Vaut aussi couché ou endormi ; le lit d'hôpital et les",
                        "objets de soin ne sont pas plafonnés par ce réglage.")
                .defineInRange("regenCapFraction", 0.5, 0.05, 1.0);
        BLEED_LIGHT_NATURAL_SECONDS = builder
                .comment("Secondes de jeu connecté après lesquelles un saignement léger s'arrête seul (150 = 2 min 30).",
                        "Le saignement grave (même sous garrot, qui le retient sans refermer la plaie) et l'interne ne",
                        "s'arrêtent jamais seuls : il faut un médecin.")
                .defineInRange("bleedLightNaturalSeconds", 150, 0, 3600);
        FRACTURE_NATURAL_MINUTES = builder
                .comment("Temps du monde, en minutes, pour qu'une fracture fermée se consolide seule (120 = deux heures,",
                        "le double du plâtre). Une fracture cachée guérit seule aussi, sans message d'os.")
                .defineInRange("fractureNaturalMinutes", 120, 0, 2880);
        FRACTURE_OPEN_NATURAL_MINUTES = builder
                .comment("Idem pour une fracture ouverte (très lent ; l'opération du médecin la referme tout de suite).")
                .defineInRange("fractureOpenNaturalMinutes", 240, 0, 2880);
        FRACTURE_SLEEP_BONUS_MINUTES = builder
                .comment("Minutes retirées à la consolidation d'une fracture (plâtrée ou non) par nuit dormie.")
                .defineInRange("fractureSleepBonusMinutes", 30, 0, 1440);
        builder.pop();
        SPEC = builder.build();
    }

    private MedicalConfig() {}

    /** Plafond des premiers secours par défaut, en fraction du maximum d'une partie. */
    public static float firstAidCap() {
        try {
            return FIRST_AID_CAP.get().floatValue();
        } catch (IllegalStateException e) {
            return (float) DEFAULT_FIRST_AID_CAP;
        }
    }

    /** Secondes entre deux pas de régénération lente, éveillé (0 : coupée). */
    public static int regenSeconds() {
        return read(REGEN_SECONDS, 90);
    }

    /** Points de partie rendus à chaque pas de régénération. */
    public static float regenPoints() {
        return read(REGEN_POINTS, 0.5);
    }

    /** Facteur de vitesse de la régénération allongé ou endormi. */
    public static int regenRestFactor() {
        return read(REGEN_REST_FACTOR, 3);
    }

    /** Secondes sans dégât avant que la régénération reprenne. */
    public static int regenCombatPauseSeconds() {
        return read(REGEN_PAUSE_SECONDS, 20);
    }

    /** Faim minimale pour régénérer. */
    public static int regenMinFood() {
        return read(REGEN_MIN_FOOD, 6);
    }

    /** Plafond de la régénération lente, en fraction du maximum de chaque partie (1 : aucun). */
    public static double regenCapFraction() {
        try {
            return REGEN_CAP_FRACTION.get();
        } catch (IllegalStateException e) {
            return 0.5;
        }
    }

    /** Secondes connecté après lesquelles un saignement léger s'arrête seul (0 : jamais). */
    public static int bleedLightNaturalSeconds() {
        return read(BLEED_LIGHT_NATURAL_SECONDS, 150);
    }

    /** Minutes du monde pour qu'une fracture fermée se consolide seule (0 : jamais). */
    public static int fractureNaturalMinutes() {
        return read(FRACTURE_NATURAL_MINUTES, 120);
    }

    /** Minutes du monde pour qu'une fracture ouverte guérisse seule (0 : jamais). */
    public static int fractureOpenNaturalMinutes() {
        return read(FRACTURE_OPEN_NATURAL_MINUTES, 240);
    }

    /** Minutes que retire une nuit dormie à la consolidation d'une fracture. */
    public static int fractureSleepBonusMinutes() {
        return read(FRACTURE_SLEEP_BONUS_MINUTES, 30);
    }

    /** Plancher des blessés, en cœurs de la barre de vie. */
    public static float floorHearts() {
        return read(FLOOR_HEARTS, DEFAULT_FLOOR_HEARTS);
    }

    /** Points que la tête et le torse gardent face à un dégât du monde. */
    public static float criticalLimbFloor() {
        return read(CRITICAL_LIMB_FLOOR, DEFAULT_CRITICAL_LIMB_FLOOR);
    }

    /** Vitesse de sprint ajoutée d'un blessé ou d'un convalescent (négative). */
    public static float woundedSprint() {
        return read(WOUNDED_SPRINT, DEFAULT_WOUNDED_SPRINT);
    }

    /** Secondes d'affilée dans la lave au bout desquelles elle tue (0 : jamais). */
    public static int lavaDeathSeconds() {
        return read(LAVA_DEATH_SECONDS, DEFAULT_LAVA_DEATH_SECONDS);
    }

    /** Temps à terre, en secondes de jeu connecté. */
    public static int downedTimeSeconds() {
        return read(DOWNED_TIME_SECONDS, DEFAULT_DOWNED_TIME_SECONDS);
    }

    /** Un mob met-il à terre (Overworld et Nether) ? */
    public static boolean mobKnockout() {
        try {
            return MOB_KNOCKOUT.get();
        } catch (IllegalStateException e) {
            return true;
        }
    }

    /** Les monstres fuient-ils un joueur à terre ? */
    public static boolean downedMobsFlee() {
        try {
            return DOWNED_MOBS_FLEE.get();
        } catch (IllegalStateException e) {
            return true;
        }
    }

    /** Vitesse de déplacement ajoutée d'un joueur à terre (négative). */
    public static float downedSpeed() {
        return read(DOWNED_SPEED, DEFAULT_DOWNED_SPEED);
    }

    /** Cœurs rendus en plus du plancher par le défibrillateur. */
    public static float defibBonusHearts() {
        return read(DEFIB_BONUS_HEARTS, DEFAULT_DEFIB_BONUS_HEARTS);
    }

    /** Capacité de la batterie du défibrillateur, en FE. */
    public static int defibCapacity() {
        try {
            return DEFIB_CAPACITY.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DEFIB_CAPACITY;
        }
    }

    /** FE que coûte un choc. */
    public static int defibCost() {
        try {
            return DEFIB_COST.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DEFIB_COST;
        }
    }

    /** Durée du geste du défibrillateur, en tics. */
    public static int defibUseTicks() {
        try {
            return DEFIB_USE_TICKS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DEFIB_USE_TICKS;
        }
    }

    /** Délai entre deux chocs, en secondes. */
    public static int defibCooldownSeconds() {
        try {
            return DEFIB_COOLDOWN_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DEFIB_COOLDOWN_SECONDS;
        }
    }

    /** Durée pendant laquelle la nature du dernier coup se lit au stéthoscope, en minutes. */
    public static int lastBlowMinutes() {
        try {
            return LAST_BLOW_MINUTES.get();
        } catch (IllegalStateException e) {
            return DEFAULT_LAST_BLOW_MINUTES;
        }
    }

    /** Lignes gardées par le registre des mises à terre et achèvements. */
    public static int assaultTraceMax() {
        try {
            return ASSAULT_TRACE_MAX.get();
        } catch (IllegalStateException e) {
            return DEFAULT_ASSAULT_TRACE_MAX;
        }
    }

    /** Lignes gardées par un dossier médical. */
    public static int recordMaxLines() {
        try {
            return RECORD_MAX_LINES.get();
        } catch (IllegalStateException e) {
            return DEFAULT_RECORD_MAX_LINES;
        }
    }

    /** Longueur d'une note de médecin. */
    public static int recordNoteMax() {
        try {
            return RECORD_NOTE_MAX.get();
        } catch (IllegalStateException e) {
            return DEFAULT_RECORD_NOTE_MAX;
        }
    }

    /** Lignes portées par la copie d'un dossier. */
    public static int recordCopyLines() {
        try {
            return RECORD_COPY_LINES.get();
        } catch (IllegalStateException e) {
            return DEFAULT_RECORD_COPY_LINES;
        }
    }

    /** Durée du relevage par un médecin, en secondes. */
    public static int doctorReviveSeconds() {
        try {
            return DOCTOR_REVIVE_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_DOCTOR_REVIVE_SECONDS;
        }
    }

    /** Vie rendue à un relevé, en pour cent de sa vie maximale. */
    public static int reviveHealthPercent() {
        try {
            return REVIVE_HEALTH_PERCENT.get();
        } catch (IllegalStateException e) {
            return DEFAULT_REVIVE_HEALTH_PERCENT;
        }
    }

    /** Secondes pendant lesquelles un relevé ne retombe pas à terre sous les coups d'un mob (0 : aucune). */
    public static int reviveGraceSeconds() {
        try {
            return REVIVE_GRACE_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_REVIVE_GRACE_SECONDS;
        }
    }

    /** Durée de la convalescence après un relevage, en secondes de jeu connecté. */
    public static int convalescenceSeconds() {
        try {
            return CONVALESCENCE_SECONDS.get();
        } catch (IllegalStateException e) {
            return DEFAULT_CONVALESCENCE_SECONDS;
        }
    }

    /** Le groupe sanguin de tout le monde. */
    public static String canonicalBloodType() {
        try {
            return CANONICAL_BLOOD_TYPE.get();
        } catch (IllegalStateException e) {
            return BloodNeutralRules.CANONICAL;
        }
    }


    /** Points retirés à une partie par un seul coup pour la faire saigner (saignement léger). */
    public static float bleedLightPoints() {
        return read(BLEED_LIGHT_POINTS, 3.0);
    }

    /** Points retirés à un membre par un seul coup pour un saignement grave. */
    public static float bleedSeverePoints() {
        return read(BLEED_SEVERE_POINTS, 4.0);
    }

    /** Points retirés au torse par un seul coup pour une hémorragie interne. */
    public static float bleedInternalPoints() {
        return read(BLEED_INTERNAL_POINTS, 4.0);
    }

    /** Secondes entre deux pertes d'un saignement léger. */
    public static int bleedLightSeconds() {
        return read(BLEED_LIGHT_SECONDS, 8);
    }

    /** Secondes entre deux pertes d'un saignement grave. */
    public static int bleedSevereSeconds() {
        return read(BLEED_SEVERE_SECONDS, 4);
    }

    /** Secondes entre deux pertes d'une hémorragie interne. */
    public static int bleedInternalSeconds() {
        return read(BLEED_INTERNAL_SECONDS, 6);
    }

    /** Points perdus à chaque intervalle. */
    public static float bleedLossPoints() {
        return read(BLEED_LOSS_POINTS, 0.5);
    }

    /** Facteur d'allongement de l'intervalle d'une hémorragie interne après un premier secours. */
    public static int internalSlowFactor() {
        return read(INTERNAL_SLOW_FACTOR, 3);
    }

    /** Points retirés à une jambe ou un pied par une chute pour le fracturer. */
    public static float fractureFallPoints() {
        return read(FRACTURE_FALL_POINTS, 3.0);
    }

    /** Points retirés à un membre par un coup violent pour le fracturer. */
    public static float fractureHitPoints() {
        return read(FRACTURE_HIT_POINTS, 4.0);
    }

    /** Points à partir desquels une fracture peut être ouverte. */
    public static float fractureOpenPoints() {
        return read(FRACTURE_OPEN_POINTS, 4.0);
    }

    /** Chance d'une fracture ouverte au-delà de fractureOpenPoints. */
    public static float fractureOpenChance() {
        return read(FRACTURE_OPEN_CHANCE, 0.35);
    }

    /** Part des fractures cachées. */
    public static float fractureHiddenChance() {
        return read(FRACTURE_HIDDEN_CHANCE, 0.3);
    }

    /** Part du malus de fracture ôtée par l'attelle. */
    public static float splintReduction() {
        return read(SPLINT_REDUCTION, 0.5);
    }

    /** Temps du monde entre le plâtre et la guérison, en minutes. */
    public static int consolidationMinutes() {
        return read(CONSOLIDATION_MINUTES, 60);
    }

    /** Le plâtre d'un médecin retire-t-il la fracture aussitôt ? */
    public static boolean doctorCastAtOnce() {
        try {
            return DOCTOR_CAST_AT_ONCE.get();
        } catch (IllegalStateException e) {
            return true;
        }
    }

    /** Minutes ôtées au temps de consolidation restant par dose de corticoïde. */
    public static int corticoidBonusMinutes() {
        return read(CORTICOID_BONUS_MINUTES, 6);
    }

    /** Doses de corticoïde comptées par fracture. */
    public static int corticoidMaxDoses() {
        return read(CORTICOID_MAX_DOSES, 3);
    }

    /** Secondes entre deux contrôles d'une plaie ouverte. */
    public static int infectionCheckSeconds() {
        return read(INFECTION_CHECK_SECONDS, 60);
    }

    /** Chance d'infection de base à chaque contrôle. */
    public static float infectionBaseChance() {
        return read(INFECTION_BASE_CHANCE, 0.02);
    }

    /** Multiplicateur du risque quand le soignant a les mains sales. */
    public static float infectionDirtyHandsFactor() {
        return read(INFECTION_DIRTY_HANDS_FACTOR, 3.0);
    }

    /** Multiplicateur du risque avec un instrument sale. */
    public static float infectionDirtyInstrumentFactor() {
        return read(INFECTION_DIRTY_INSTRUMENT_FACTOR, 5.0);
    }

    /** Minutes connecté avant qu'une infection locale devienne une fièvre. */
    public static int infectionLocalMinutes() {
        return read(INFECTION_LOCAL_MINUTES, 20);
    }

    /** Minutes connecté avant qu'une fièvre devienne une infection grave. */
    public static int infectionFeverMinutes() {
        return read(INFECTION_FEVER_MINUTES, 20);
    }

    /** Secondes entre deux pertes d'une infection grave. */
    public static int infectionSevereSeconds() {
        return read(INFECTION_SEVERE_SECONDS, 10);
    }

    /** Points perdus à chaque intervalle d'une infection grave. */
    public static float infectionLossPoints() {
        return read(INFECTION_LOSS_POINTS, 0.5);
    }

    /** Doses d'une famille d'antibiotiques pour guérir une infection locale ou fiévreuse. */
    public static int antibioticDoses() {
        return read(ANTIBIOTIC_DOSES, 3);
    }

    /** Écart minimal entre deux doses comptées, en secondes. */
    public static int doseGapSeconds() {
        return read(DOSE_GAP_SECONDS, 120);
    }

    /** Durée des mains propres après un lavage, en minutes. */
    public static int cleanHandsMinutes() {
        return read(CLEAN_HANDS_MINUTES, 5);
    }

    /** Secondes de suspension des malus par un antalgique. */
    public static int painkillerSeconds() {
        return read(PAINKILLER_SECONDS, 90);
    }

    /** Secondes de suspension des malus par un opioïde. */
    public static int opioidSeconds() {
        return read(OPIOID_SECONDS, 240);
    }

    /** Écart sous lequel la même famille de pilules ne fait rien de plus et donne la nausée. */
    public static int pillRepeatSeconds() {
        return read(PILL_REPEAT_SECONDS, 120);
    }

    /** Vrai si les pilules utiles gardent les effets de leur mod d'origine. */
    public static boolean keepOriginalPillEffects() {
        try {
            return KEEP_ORIGINAL_PILL_EFFECTS.get();
        } catch (IllegalStateException e) {
            return false;
        }
    }

    private static int read(ForgeConfigSpec.IntValue value, int fallback) {
        try {
            return value.get();
        } catch (IllegalStateException e) {
            return fallback;
        }
    }

    private static float read(ForgeConfigSpec.DoubleValue value, double fallback) {
        try {
            return value.get().floatValue();
        } catch (IllegalStateException e) {
            return (float) fallback;
        }
    }
}
