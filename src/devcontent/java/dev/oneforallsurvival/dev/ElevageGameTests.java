package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.farm.care.AnimalCare;
import dev.oneforallsurvival.farm.care.AnimalCareEvents;
import dev.oneforallsurvival.farm.care.AnimalCareRules;
import dev.oneforallsurvival.farm.care.AnimalCareRules.Hunger;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** L'élevage (lot B de l'agriculteur, feature 28) : faim, eau, espace, effets, repas à la main, lecture exacte. */
@GameTestHolder("agrib")
@PrefixGameTestTemplate(false)
public final class ElevageGameTests {

    private static final String LOT = "agri_elevage";
    /** Assez de ticks vécus sans repas pour des centaines de jours : un animal n'en meurt pas. */
    private static final long DES_JOURS = 24_000L * 1000L;

    private ElevageGameTests() {}

    private static <E extends Mob> E animal(GameTestHelper helper, EntityType<E> type, double x, double z) {
        E e = helper.spawn(type, new Vec3(x, 2.0, z));
        e.setNoAi(true);
        return e;
    }

    private static AABB piece(GameTestHelper helper) {
        return new AABB(helper.absolutePos(new BlockPos(-1, 0, -1)).getCenter(),
                helper.absolutePos(new BlockPos(9, 6, 9)).getCenter());
    }

    private static int oeufs(GameTestHelper helper, Entity pres) {
        AABB boite = pres.getBoundingBox().inflate(2.0);
        int n = 0;
        for (ItemEntity item : helper.getLevel().getEntitiesOfClass(ItemEntity.class, boite)) {
            if (item.getItem().is(Items.EGG)) {
                n += item.getItem().getCount();
            }
        }
        return n;
    }

    private static void eau(GameTestHelper helper) {
        helper.setBlock(new BlockPos(4, 2, 4), Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
    }

    private static JoueurDeTest joueur(GameTestHelper helper, String nom, String role) {
        Vec3 ici = helper.absoluteVec(new Vec3(4.5, 2.0, 5.5));
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, ici);
        j.joueur().teleportTo(ici.x, ici.y, ici.z);
        j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), role);
        j.joueur().getInventory().clearContent();
        return j;
    }

    private static void ranger(GameTestHelper helper, JoueurDeTest j) {
        j.joueur().setShiftKeyDown(false);
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
        j.quitter();
    }

    @GameTest(template = "test/plancher", batch = LOT + "_1", timeoutTicks = 400)
    public static void lAnimalAffameNeMeurtJamaisEtNePondPlus(GameTestHelper helper) {
        Chicken affamee = animal(helper, EntityType.CHICKEN, 1.5, 1.5);
        Chicken normale = animal(helper, EntityType.CHICKEN, 6.5, 6.5);
        long avant = DES_JOURS;
        AnimalCare.setSinceMeal(affamee, avant);
        affamee.eggTime = 100;
        normale.eggTime = 100;
        helper.runAfterDelay(170, () -> {
            helper.assertTrue(affamee.isAlive() && !affamee.isRemoved(), "l'animal affamé est toujours là");
            helper.assertTrue(affamee.getHealth() == affamee.getMaxHealth(), "aucun dégât de faim : " + affamee.getHealth());
            helper.assertTrue(AnimalCare.hunger(affamee) == Hunger.HUNGRY, "état : " + AnimalCare.hunger(affamee));
            helper.assertTrue(AnimalCare.sinceMeal(affamee) > avant, "la faim avance par les ticks de l'animal chargé");
            helper.assertTrue(oeufs(helper, affamee) == 0, "affamée : aucun œuf, vu " + oeufs(helper, affamee));
            helper.assertTrue(oeufs(helper, normale) >= 1, "normale : elle pond comme en vanilla, vu " + oeufs(helper, normale));
            helper.assertTrue(AnimalCare.hunger(normale) == Hunger.NORMAL, "neuve : normale, vu " + AnimalCare.hunger(normale));
            helper.succeed();
        });
    }

    @GameTest(template = "test/plancher", batch = LOT + "_2", timeoutTicks = 300)
    public static void unAnimalAffameNeSeReproduitNeSeTraitNiNePondPlus(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // Reproduction : deux vaches affamées n'ont pas de veau ; deux vaches normales, si.
        Cow a = animal(helper, EntityType.COW, 1.5, 1.5);
        Cow b = animal(helper, EntityType.COW, 2.5, 1.5);
        Cow c = animal(helper, EntityType.COW, 6.5, 6.5);
        Cow d = animal(helper, EntityType.COW, 7.5, 6.5);
        AnimalCare.setSinceMeal(a, DES_JOURS);
        a.spawnChildFromBreeding(level, b);
        helper.assertTrue(level.getEntitiesOfClass(Cow.class, piece(helper), Cow::isBaby).isEmpty(), "affamées : pas de veau");
        helper.assertTrue(a.getAge() == 6000 && b.getAge() == 6000, "elles gardent leur attente, rien n'est perdu : " + a.getAge());
        c.spawnChildFromBreeding(level, d);
        helper.assertTrue(level.getEntitiesOfClass(Cow.class, piece(helper), Cow::isBaby).size() == 1, "normales : un veau");
        // Traite : une vache affamée refuse le seau ; une vache normale le remplit.
        JoueurDeTest j = joueur(helper, "ElevageTraite", RoleBook.DEFAULT_ROLE_ID);
        try {
            j.joueur().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            j.joueur().interactOn(b, InteractionHand.MAIN_HAND);
            helper.assertTrue(j.joueur().getMainHandItem().is(Items.MILK_BUCKET), "normale : le lait vient comme en vanilla : "
                    + j.joueur().getMainHandItem());
            j.joueur().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
            AnimalCare.setSinceMeal(b, DES_JOURS);
            j.joueur().interactOn(b, InteractionHand.MAIN_HAND);
            helper.assertTrue(j.joueur().getMainHandItem().is(Items.BUCKET), "affamée : toujours le seau vide");
            helper.assertTrue(j.clesRecues().contains("message.oneforallsurvival.livestock.too_hungry"), "message de faim");
            AnimalCare.setSinceMeal(b, 0L);
            j.joueur().interactOn(b, InteractionHand.MAIN_HAND);
            helper.assertTrue(j.joueur().getMainHandItem().is(Items.MILK_BUCKET), "repue : le lait vient : "
                    + j.joueur().getMainHandItem());
        } finally {
            ranger(helper, j);
        }
        // Laine : une brebis tondue affamée la garde, une brebis normale tondue la retrouve comme en vanilla.
        Sheep s = animal(helper, EntityType.SHEEP, 3.5, 6.5);
        s.setSheared(true);
        AnimalCare.setSinceMeal(s, DES_JOURS);
        helper.runAfterDelay(60, () -> {
            s.setSheared(false);
            helper.runAfterDelay(3, () -> {
                helper.assertTrue(s.isSheared(), "affamée : la laine ne repousse pas");
                helper.assertTrue(s.isAlive(), "toujours vivante");
                helper.succeed();
            });
        });
    }

    @GameTest(template = "test/plancher", batch = LOT + "_3", timeoutTicks = 400)
    public static void unAnimalRassasieDonneUnePonteEtUneViandeDePlus(GameTestHelper helper) {
        eau(helper);
        Chicken rassasiee = animal(helper, EntityType.CHICKEN, 3.5, 3.5);
        Chicken normale = animal(helper, EntityType.CHICKEN, 7.5, 6.5);
        AnimalCare.setSinceMeal(rassasiee, 0L);
        AnimalCare.setSinceMeal(normale, AnimalCareRules.DEFAULTS.satedTicks() + 100);
        rassasiee.eggTime = 100;
        normale.eggTime = 100;
        Sheep brebis = animal(helper, EntityType.SHEEP, 2.5, 2.5);
        brebis.setSheared(true);
        AnimalCare.setSinceMeal(brebis, 0L);
        helper.runAfterDelay(95, () -> {
            helper.assertTrue(AnimalCare.hunger(rassasiee) == Hunger.SATED, "rassasiée : " + AnimalCare.hunger(rassasiee));
            helper.assertTrue(oeufs(helper, rassasiee) >= 1, "rassasiée : l'œuf est déjà là");
            helper.assertTrue(oeufs(helper, normale) == 0, "normale : pas encore (vanilla), vu " + oeufs(helper, normale));
            // La laine repousse : une chance sur 40 par seconde vécue, jouée sur 400 secondes (jamais rien : 4 chances sur 100 000).
            for (int sec = 0; sec < 400 && brebis.isSheared(); sec++) {
                brebis.tickCount = 20 * (sec + 5) - brebis.getId();
                AnimalCareEvents.onTick(new LivingEvent.LivingTickEvent(brebis));
            }
            helper.assertTrue(!brebis.isSheared(), "rassasiée : la laine a repoussé");
            // La viande en plus : un tirage de 400 abattages d'une vache rassasiée, d'une normale et d'une affamée.
            Cow vache = animal(helper, EntityType.COW, 6.5, 2.5);
            JoueurDeTest tueur = joueur(helper, "ElevageViande", RoleBook.DEFAULT_ROLE_ID);
            try {
                AnimalCare.setSinceMeal(vache, 0L);
                AnimalCare.refresh(helper.getLevel(), vache);
                helper.assertTrue(AnimalCare.hunger(vache) == Hunger.SATED, "vache rassasiée avec eau et espace");
                DamageSource coup = helper.getLevel().damageSources().playerAttack(tueur.joueur());
                int rassasie = extras(vache, coup, 400);
                AnimalCare.setSinceMeal(vache, AnimalCareRules.DEFAULTS.satedTicks() + 1);
                int normal = extras(vache, coup, 400);
                AnimalCare.setSinceMeal(vache, DES_JOURS);
                int affame = extras(vache, coup, 400);
                helper.assertTrue(rassasie > 50 && rassasie < 160, "environ 25 % de plus quand rassasiée : " + rassasie + " / 400");
                helper.assertTrue(normal == 0 && affame == 0, "rien de plus sinon : " + normal + ", " + affame);
            } finally {
                ranger(helper, tueur);
            }
            helper.succeed();
        });
    }

    /** Nombre de fois, sur {@code essais}, où l'abattage ajoute un morceau de viande aux butins. */
    private static int extras(Cow vache, DamageSource coup, int essais) {
        int plus = 0;
        for (int i = 0; i < essais; i++) {
            List<ItemEntity> butins = new ArrayList<>();
            butins.add(new ItemEntity(vache.level(), vache.getX(), vache.getY(), vache.getZ(), new ItemStack(Items.BEEF, 2)));
            MinecraftForge.EVENT_BUS.post(new LivingDropsEvent(vache, coup, butins, 0, true));
            if (butins.size() > 1) {
                plus++;
            }
        }
        return plus;
    }

    @GameTest(template = "test/plancher", batch = LOT + "_4", timeoutTicks = 200)
    public static void sansEauOuTropSerreOnNeDepassePasNormal(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<Chicken> poules = new ArrayList<>();
        // Neuf poules : sous le plafond de 12, même si une bête d'un gabarit voisin passe à portée.
        for (int i = 0; i < 9; i++) {
            Chicken p = animal(helper, EntityType.CHICKEN, 1.5 + (i % 6), 1.5 + (i / 6) * 2);
            AnimalCare.setSinceMeal(p, 0L);
            poules.add(p);
        }
        Chicken temoin = poules.get(0);
        AnimalCare.refresh(level, temoin);
        helper.assertTrue(AnimalCare.hunger(temoin) == Hunger.NORMAL, "sans eau : jamais au-dessus de normal, vu " + AnimalCare.hunger(temoin));
        helper.assertTrue(AnimalCare.sinceMeal(temoin) == 0L, "la faim, elle, n'a pas bougé");
        eau(helper);
        AnimalCare.refresh(level, temoin);
        helper.assertTrue(AnimalCare.hunger(temoin) == Hunger.SATED, "avec eau et peu d'animaux : rassasié, vu " + AnimalCare.hunger(temoin)
                + " (eau " + AnimalCare.watered(temoin) + ", espace " + AnimalCare.spaced(temoin) + ", bêtes à portée "
                + level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, temoin.getBoundingBox().inflate(8)).size() + ")");
        for (int i = 0; i < 5; i++) {
            animal(helper, EntityType.CHICKEN, 3.5 + i, 7.5);
        }
        AnimalCare.refresh(level, temoin);
        helper.assertTrue(!AnimalCare.spaced(temoin) && AnimalCare.hunger(temoin) == Hunger.NORMAL,
                "14 animaux ou plus : à l'étroit, jamais au-dessus de normal, vu " + AnimalCare.hunger(temoin));
        helper.assertTrue(temoin.isAlive(), "personne ne souffre de l'entassement");
        // Jamais en dessous de ce que dit la faim : affamé reste affamé, normal reste normal.
        AnimalCare.setSinceMeal(temoin, AnimalCareRules.DEFAULTS.satedTicks() + 5);
        helper.assertTrue(AnimalCare.hunger(temoin) == Hunger.NORMAL, "normal reste normal");
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT + "_5", timeoutTicks = 200)
    public static void nourrirALaMainCompteCommeUnRepas(GameTestHelper helper) {
        JoueurDeTest j = joueur(helper, "ElevageMain", RoleBook.DEFAULT_ROLE_ID);
        try {
            Cow vache = animal(helper, EntityType.COW, 4.5, 4.5);
            AnimalCare.setSinceMeal(vache, DES_JOURS);
            helper.assertTrue(AnimalCare.hunger(vache) == Hunger.HUNGRY, "affamée au départ");
            j.joueur().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT, 3));
            j.joueur().interactOn(vache, InteractionHand.MAIN_HAND);
            helper.assertTrue(j.joueur().getMainHandItem().getCount() == 2, "un blé consommé : " + j.joueur().getMainHandItem());
            helper.assertTrue(AnimalCare.sinceMeal(vache) == 0L && AnimalCare.rawHungerIsSated(vache),
                    "le repas remet la faim à zéro, par un citoyen : " + AnimalCare.sinceMeal(vache));
            // Un objet que l'animal n'accepte pas n'est pas un repas.
            Cow autre = animal(helper, EntityType.COW, 6.5, 6.5);
            AnimalCare.setSinceMeal(autre, DES_JOURS);
            j.joueur().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BEEF, 3));
            j.joueur().interactOn(autre, InteractionHand.MAIN_HAND);
            helper.assertTrue(AnimalCare.sinceMeal(autre) >= DES_JOURS, "du bœuf n'est pas un repas pour une vache");
            // Main secondaire : le blé compte aussi comme un repas, et le seau n'y contourne pas le refus de traire.
            Cow gauche = animal(helper, EntityType.COW, 2.5, 6.5);
            AnimalCare.setSinceMeal(gauche, DES_JOURS);
            j.joueur().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            j.joueur().setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.BUCKET));
            j.joueur().interactOn(gauche, InteractionHand.OFF_HAND);
            helper.assertTrue(j.joueur().getOffhandItem().is(Items.BUCKET), "seau en main secondaire : pas de lait d'une affamée");
            j.joueur().setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.WHEAT, 2));
            j.joueur().interactOn(gauche, InteractionHand.OFF_HAND);
            helper.assertTrue(AnimalCare.sinceMeal(gauche) == 0L, "blé en main secondaire : un repas");
            helper.succeed();
        } finally {
            ranger(helper, j);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT + "_6", timeoutTicks = 200)
    public static void seulUnAgriculteurLitLEtatExact(GameTestHelper helper) {
        Cow vache = animal(helper, EntityType.COW, 4.5, 4.5);
        JoueurDeTest citoyen = joueur(helper, "ElevageCitoyen", RoleBook.DEFAULT_ROLE_ID);
        JoueurDeTest agri = joueur(helper, "ElevageAgri", RoleBook.FARMER_ROLE_ID);
        try {
            citoyen.joueur().setShiftKeyDown(true);
            citoyen.joueur().interactOn(vache, InteractionHand.MAIN_HAND);
            List<String> cles = citoyen.clesRecues();
            helper.assertTrue(cles.contains("message.oneforallsurvival.farmer_only"), "refus du citoyen : " + cles);
            helper.assertTrue(!cles.contains("message.oneforallsurvival.livestock.report"), "rien de lu : " + cles);
            agri.joueur().setShiftKeyDown(true);
            agri.joueur().interactOn(vache, InteractionHand.MAIN_HAND);
            cles = agri.clesRecues();
            helper.assertTrue(cles.contains("message.oneforallsurvival.livestock.report"), "lecture de l'agriculteur : " + cles);
            // Debout, main vide : un clic droit ordinaire ne lit rien et ne refuse rien.
            agri.joueur().setShiftKeyDown(false);
            agri.joueur().interactOn(vache, InteractionHand.MAIN_HAND);
            helper.assertTrue(agri.clesRecues().isEmpty(), "debout : aucun message");
            helper.succeed();
        } finally {
            ranger(helper, citoyen);
            ranger(helper, agri);
        }
    }
}
