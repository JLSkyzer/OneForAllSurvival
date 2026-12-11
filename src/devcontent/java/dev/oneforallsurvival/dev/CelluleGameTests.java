package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.medical.DownedState;
import dev.oneforallsurvival.medical.MedicalEffects;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.police.CriminalRecords;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.Restraint;
import dev.oneforallsurvival.police.RestraintService;
import dev.oneforallsurvival.police.cell.CellDoorBlock;
import dev.oneforallsurvival.police.cell.CellService;
import dev.oneforallsurvival.police.cell.CellService.Outcome;
import dev.oneforallsurvival.role.RoleBook;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * L'incarcération (lot P2, tâche 6) : menottes tombées et porte verrouillée, parois protégées contre le détenu seul,
 * évasion notée, masqué jamais nommé, porte rendue au départ du dernier. La salle est celle de
 * {@link PorteCelluleGameTests} ; le policier est dehors à l'est (5,5 ; 1 ; 2,5).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class CelluleGameTests {

    private static final String LOT = "police_cellule";
    /** Ses explosions débordent sur les essais voisins. */
    private static final String LOT_FORCE = "police_cellule_force";
    static final BlockPos DOOR = new BlockPos(1, 2, 2);
    private static final long MINUTE = 60_000L;

    /** L'horloge du lot : chaque essai l'avance, ses joueurs sont les siens. */
    private static final AtomicLong HORLOGE = new AtomicLong(8_000_000_000_000L);

    private CelluleGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        rendre(level);
    }

    @AfterBatch(batch = LOT_FORCE)
    public static void apresForce(ServerLevel level) {
        rendre(level);
    }

    static void rendre(ServerLevel level) {
        for (ServerPlayer p : List.copyOf(level.getServer().getPlayerList().getPlayers())) {
            CellService.release(p, CellService.CellRelease.STAFF, null);
            RestraintService.release(p, RestraintService.Reason.STAFF, null);
        }
        CellService.useClock(null);
        RestraintService.useClock(null);
        CellService.reset();
        RestraintService.reset();
        SoinsGameTests.apres(level);
    }

    static JoueurDeTest officier(SoinsGameTests.Scene s, String nom, double z) {
        JoueurDeTest j = s.joueur(nom, RoleBook.POLICE_ROLE_ID, new Vec3(5.5, 1, z));
        j.joueur().getInventory().clearContent();
        return j;
    }

    static JoueurDeTest citoyen(SoinsGameTests.Scene s, String nom, double x, double y, double z) {
        JoueurDeTest j = s.joueur(nom, RoleBook.DEFAULT_ROLE_ID, new Vec3(x, y, z));
        j.joueur().getInventory().clearContent();
        return j;
    }

    static void menotter(GameTestHelper helper, JoueurDeTest police, JoueurDeTest cible) {
        helper.assertTrue(MenottesGameTests.menotterUnEtourdi(police.joueur(), cible.joueur(),
                new ItemStack(PoliceRegistry.HANDCUFFS.get())) == RestraintService.Outcome.DONE, "départ : menotté");
        police.joueur().getInventory().clearContent();
    }

    static Outcome incarcerer(GameTestHelper helper, JoueurDeTest police, JoueurDeTest cible, int minutes) {
        return CellService.jail(police.joueur(), cible.joueur(), helper.absolutePos(DOOR), minutes);
    }

    static void placer(GameTestHelper helper, JoueurDeTest j, double x, double y, double z) {
        Vec3 v = helper.absoluteVec(new Vec3(x, y, z));
        j.joueur().teleportTo(v.x, v.y, v.z);
    }

    /** Avance l'horloge et échantillonne, une minute au plus à la fois. */
    static void passer(GameTestHelper helper, AtomicLong horloge, long millis) {
        long reste = millis;
        do {
            long pas = Math.min(reste, MINUTE);
            horloge.addAndGet(pas);
            CellService.sample(helper.getLevel().getServer(), horloge.get());
            reste -= pas;
        } while (reste > 0);
    }

    static boolean porteVerrouillee(GameTestHelper helper) {
        return helper.getLevel().getBlockState(helper.absolutePos(DOOR)).getValue(CellDoorBlock.LOCKED)
                && helper.getLevel().getBlockState(helper.absolutePos(DOOR.above())).getValue(CellDoorBlock.LOCKED);
    }

    static List<PoliceAction> casier(GameTestHelper helper, JoueurDeTest j) {
        return CriminalRecords.get(helper.getLevel().getServer()).lines(j.uuid()).stream()
                .map(CriminalRecords.Line::action).toList();
    }

    private static boolean casse(GameTestHelper helper, JoueurDeTest j, BlockPos pos) {
        return j.joueur().gameMode.destroyBlock(helper.absolutePos(pos));
    }

    private interface Corps {
        void run(SoinsGameTests.Scene s, JoueurDeTest police, JoueurDeTest detenu);
    }

    /** La salle, un policier dehors et un citoyen dedans ; tout le monde est libéré et rendu à la fin. */
    private static void essai(GameTestHelper helper, Corps corps) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest police = officier(s, "ce_pol", 2.5);
        JoueurDeTest detenu = citoyen(s, "ce_det", 2.5, 2, 2.5);
        PorteCelluleGameTests.salle(helper);
        CellService.useClock(HORLOGE::get);
        try {
            corps.run(s, police, detenu);
        } finally {
            CellService.release(detenu.joueur(), CellService.CellRelease.STAFF, null);
            RestraintService.release(detenu.joueur(), RestraintService.Reason.STAFF, null);
            CellService.useClock(null);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lIncarcerationFaitTomberLesMenottesEtVerrouille(GameTestHelper helper) {
        essai(helper, (s, police, detenu) -> {
            menotter(helper, police, detenu);
            Outcome trop = incarcerer(helper, police, detenu, 31);
            Outcome rien = incarcerer(helper, police, detenu, 0);
            helper.assertTrue(trop == Outcome.BAD_DURATION && rien == Outcome.BAD_DURATION
                    && Restraint.isCuffed(detenu.joueur()) && !CellService.isJailed(detenu.joueur()),
                    "31 et 0 minutes refusées : " + trop + " " + rien);
            JoueurDeTest passant = citoyen(s, "ce_pas", 5.5, 1, 4.5);
            Outcome civil = incarcerer(helper, passant, detenu, 5);
            helper.assertTrue(civil == Outcome.NOT_ALLOWED, "un citoyen n'incarcère pas : " + civil);

            Outcome r = incarcerer(helper, police, detenu, 30);
            helper.assertTrue(r == Outcome.DONE, "incarcéré : " + r);
            helper.assertTrue(CellService.isJailed(detenu.joueur()) && !Restraint.isCuffed(detenu.joueur()),
                    "détenu, sans menottes");
            helper.assertTrue(police.joueur().getInventory().countItem(PoliceRegistry.HANDCUFFS.get()) == 1,
                    "les menottes reviennent au policier");
            helper.assertTrue(porteVerrouillee(helper), "la porte est verrouillée, les deux moitiés");
            helper.assertTrue(CellService.remainingMinutes(detenu.joueur()).orElse(0) == 30, "30 minutes");
            helper.assertTrue(casier(helper, detenu).contains(PoliceAction.JAIL), "au casier");
            Outcome encore = incarcerer(helper, police, detenu, 5);
            helper.assertTrue(encore == Outcome.ALREADY, "déjà détenu : " + encore);
        });
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void onNIncarcerePasUnJoueurLibre(GameTestHelper helper) {
        essai(helper, (s, police, detenu) -> {
            ServerPlayer p = detenu.joueur();
            Outcome libre = incarcerer(helper, police, detenu, 5);
            helper.assertTrue(libre == Outcome.NOT_CUFFED && !porteVerrouillee(helper), "libre : " + libre);
            menotter(helper, police, detenu);

            DownedState.put(p, new DownedState(6000, helper.getLevel().getGameTime()));
            Outcome aTerre = incarcerer(helper, police, detenu, 5);
            DownedState.clear(p);
            MedicalEffects.remove(p, MedicalRegistry.DOWNED.get());
            p.setForcedPose(null);
            helper.assertTrue(aTerre == Outcome.NOT_ALLOWED && !CellService.isJailed(p), "à terre : " + aTerre);

            placer(helper, police, 5.5, 20, 2.5);
            Outcome loin = incarcerer(helper, police, detenu, 5);
            placer(helper, police, 5.5, 1, 2.5);
            helper.assertTrue(loin == Outcome.TOO_FAR, "policier loin de la porte : " + loin);

            placer(helper, detenu, 5.5, 1, 4.5);
            Outcome dehors = incarcerer(helper, police, detenu, 5);
            helper.assertTrue(dehors == Outcome.OPEN && !porteVerrouillee(helper), "hors de la cellule : " + dehors);
            placer(helper, detenu, 2.5, 2, 2.5);
            helper.setBlock(new BlockPos(4, 2, 2), Blocks.AIR);
            Outcome perce = incarcerer(helper, police, detenu, 5);
            helper.assertTrue(perce == Outcome.OPEN && Restraint.isCuffed(p), "cellule percée : " + perce);
            helper.setBlock(new BlockPos(4, 2, 2), Blocks.STONE);
            // Adossé aux barreaux : ses pieds sont dans leur case, il est pourtant dedans.
            placer(helper, detenu, 2.5, 2, 1.9);
            Outcome adosse = incarcerer(helper, police, detenu, 5);
            helper.assertTrue(adosse == Outcome.DONE, "adossé aux barreaux : " + adosse);
            passer(helper, HORLOGE, 20_000L);
            helper.assertTrue(CellService.isJailed(p), "adossé aux barreaux : pas une évasion");
        });
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unDetenuNeCasseRienDeSaCellule(GameTestHelper helper) {
        essai(helper, (s, police, detenu) -> {
            menotter(helper, police, detenu);
            helper.assertTrue(incarcerer(helper, police, detenu, 5) == Outcome.DONE, "incarcéré");
            BlockPos[] parois = {new BlockPos(2, 1, 2), new BlockPos(3, 4, 3), new BlockPos(2, 2, 4),
                    new BlockPos(2, 2, 1), new BlockPos(4, 2, 2), DOOR, DOOR.above()};
            for (BlockPos pos : parois) {
                Block avant = helper.getLevel().getBlockState(helper.absolutePos(pos)).getBlock();
                boolean cassee = casse(helper, detenu, pos);
                helper.assertTrue(!cassee && helper.getLevel().getBlockState(helper.absolutePos(pos)).is(avant),
                        "le détenu ne casse pas " + pos + " (" + avant + ")");
            }
            // Ce qui est dans la cellule reste à lui.
            helper.setBlock(new BlockPos(3, 2, 3), Blocks.OAK_PLANKS);
            helper.assertTrue(casse(helper, detenu, new BlockPos(3, 2, 3)), "un bloc posé dedans se casse");

            JoueurDeTest ailleurs = citoyen(s, "ce_aut", 5.5, 1, 4.5);
            dev.oneforallsurvival.police.cell.Detention.write(ailleurs.joueur(),
                    new dev.oneforallsurvival.police.cell.Detention(police.uuid(), "x", MINUTE, 0L,
                            helper.getLevel().dimension(), helper.absolutePos(new BlockPos(7, 2, 7)),
                            List.of(helper.absolutePos(new BlockPos(6, 2, 6))), 0L));
            boolean parLAutre = casse(helper, ailleurs, new BlockPos(4, 3, 3));
            dev.oneforallsurvival.police.cell.Detention.write(ailleurs.joueur(), null);
            helper.assertTrue(parLAutre, "un détenu d'une autre cellule casse celle-ci");
            helper.assertTrue(casse(helper, ailleurs, new BlockPos(4, 2, 2)), "un complice casse la paroi");
        });
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leDetenuNeSortPasSeul(GameTestHelper helper) {
        essai(helper, (s, police, detenu) -> {
            ServerLevel level = helper.getLevel();
            ServerPlayer p = detenu.joueur();
            JoueurDeTest temoin = citoyen(s, "ce_tem", 5.5, 1, 4.5);
            menotter(helper, police, detenu);
            helper.assertTrue(incarcerer(helper, police, detenu, 5) == Outcome.DONE, "incarcéré");

            for (JoueurDeTest j : new JoueurDeTest[] {detenu, temoin}) {
                ServerPlayer qui = j.joueur();
                boolean attendu = j == detenu;
                var perle = ForgeEventFactory.onEnderPearlLand(qui, qui.getX() + 6, qui.getY(), qui.getZ(),
                        new ThrownEnderpearl(level, qui), 5.0f, null);
                var chorus = ForgeEventFactory.onChorusFruitTeleport(qui, qui.getX() + 6, qui.getY(), qui.getZ());
                helper.assertTrue(perle.isCanceled() == attendu && chorus.isCanceled() == attendu,
                        "perle et chorus, détenu " + attendu + " : " + perle.isCanceled() + " " + chorus.isCanceled());
                Boat bateau = EntityType.BOAT.create(level);
                bateau.setPos(qui.position());
                level.addFreshEntity(bateau);
                boolean monte = qui.startRiding(bateau);
                qui.stopRiding();
                bateau.discard();
                helper.assertTrue(monte != attendu, "bateau, détenu " + attendu + " : monté " + monte);
            }
            placer(helper, detenu, 2.5, 2, 2.5);
            placer(helper, temoin, 5.5, 1, 4.5);

            BlockPos sol = helper.absolutePos(new BlockPos(3, 1, 3));
            BlockHitResult sur = new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PISTON));
            p.gameMode.useItemOn(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND, sur);
            helper.assertTrue(helper.getLevel().getBlockState(sol.above()).isAir(), "pas de piston : "
                    + helper.getLevel().getBlockState(sol.above()));
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
            p.gameMode.useItemOn(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND, sur);
            helper.assertTrue(helper.getLevel().getBlockState(sol.above()).isAir(), "pas de feu");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_PLANKS));
            p.gameMode.useItemOn(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND, sur);
            helper.assertTrue(helper.getLevel().getBlockState(sol.above()).is(Blocks.OAK_PLANKS),
                    "témoin : un autre bloc se pose");
            helper.setBlock(new BlockPos(3, 2, 3), Blocks.AIR);
            p.getInventory().clearContent();

            BlockPos porte = helper.absolutePos(DOOR);
            p.gameMode.useItemOn(p, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(porte), Direction.EAST, porte, false));
            helper.assertTrue(!level.getBlockState(porte).getValue(net.minecraft.world.level.block.DoorBlock.OPEN),
                    "la porte reste fermée");
        });
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unComplicePerceEtLaPeineSArrete(GameTestHelper helper) {
        essai(helper, (s, police, detenu) -> {
            ServerPlayer p = detenu.joueur();
            menotter(helper, police, detenu);
            helper.assertTrue(incarcerer(helper, police, detenu, 5) == Outcome.DONE, "incarcéré");
            JoueurDeTest autre = officier(s, "ce_pol2", 4.5);
            JoueurDeTest complice = citoyen(s, "ce_com", 5.5, 1, 4.5);
            casse(helper, complice, new BlockPos(4, 2, 2));
            casse(helper, complice, new BlockPos(4, 3, 2));
            passer(helper, HORLOGE, 20_000L);
            helper.assertTrue(CellService.isJailed(p), "paroi percée, détenu resté : la peine continue");

            police.messagesRecus();
            autre.messagesRecus();
            complice.messagesRecus();
            placer(helper, detenu, 6.5, 1, 2.5);
            passer(helper, HORLOGE, 1_000L);
            passer(helper, HORLOGE, 4_000L);
            helper.assertTrue(CellService.isJailed(p), "moins de 5 s dehors : encore détenu");
            passer(helper, HORLOGE, 2_000L);
            helper.assertTrue(!CellService.isJailed(p), "5 s dehors : la peine s'arrête");
            helper.assertTrue(casier(helper, detenu).contains(PoliceAction.JAIL_ESCAPE), "évasion au casier : "
                    + casier(helper, detenu));
            String avis = "message.oneforallsurvival.cell.escaped";
            helper.assertTrue(police.messagesRecus().contains(avis) && autre.messagesRecus().contains(avis),
                    "les policiers connectés sont avertis");
            helper.assertTrue(!complice.messagesRecus().contains(avis), "pas les autres");
            helper.assertTrue(porteVerrouillee(helper), "la porte reste verrouillée");
        });
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unMasqueNEstPasNomme(GameTestHelper helper) {
        essai(helper, (s, police, detenu) -> {
            ServerPlayer p = detenu.joueur();
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ForgeRegistries.ITEMS.getValue(
                    new ResourceLocation(OneForAllSurvival.MODID, "cagoule"))));
            menotter(helper, police, detenu);
            police.textesRecus();
            helper.assertTrue(incarcerer(helper, police, detenu, 5) == Outcome.DONE, "un masqué s'incarcère");
            helper.assertTrue(casier(helper, detenu).isEmpty(), "aucune ligne au casier : " + casier(helper, detenu));
            placer(helper, detenu, 6.5, 1, 2.5);
            passer(helper, HORLOGE, 1_000L);
            passer(helper, HORLOGE, 6_000L);
            helper.assertTrue(!CellService.isJailed(p), "évadé");
            helper.assertTrue(casier(helper, detenu).isEmpty(), "toujours aucune ligne");
            List<String> lus = police.textesRecus();
            String nom = p.getGameProfile().getName();
            helper.assertTrue(!lus.isEmpty() && lus.stream().noneMatch(t -> t.contains(nom)),
                    "le policier ne lit jamais son nom : " + lus);
        });
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void laPorteSeDeverrouilleQuandLeDernierSort(GameTestHelper helper) {
        essai(helper, (s, police, detenu) -> {
            JoueurDeTest second = citoyen(s, "ce_sec", 3.5, 2, 3.5);
            ServerPlayer p = detenu.joueur();
            menotter(helper, police, detenu);
            helper.assertTrue(incarcerer(helper, police, detenu, 5) == Outcome.DONE, "premier incarcéré");
            menotter(helper, police, second);
            helper.assertTrue(incarcerer(helper, police, second, 10) == Outcome.DONE, "second incarcéré");
            helper.assertTrue(CellService.occupants(helper.getLevel(), helper.absolutePos(DOOR)).size() == 2,
                    "deux détenus derrière la porte");
            detenu.messagesRecus();
            passer(helper, HORLOGE, 5 * MINUTE);
            helper.assertTrue(!CellService.isJailed(p) && CellService.isJailed(second.joueur()), "le premier a fini");
            helper.assertTrue(porteVerrouillee(helper), "la porte reste verrouillée pour le second");
            helper.assertTrue(detenu.messagesRecus().contains("message.oneforallsurvival.cell.end_you.served"),
                    "il est prévenu");
            passer(helper, HORLOGE, 5 * MINUTE);
            helper.assertTrue(!CellService.isJailed(second.joueur()) && !porteVerrouillee(helper),
                    "le dernier sorti, la porte se déverrouille");
            helper.assertTrue(CellService.occupants(helper.getLevel(), helper.absolutePos(DOOR)).isEmpty(), "vide");
        });
    }

    @GameTest(template = "test/plancher", batch = LOT_FORCE)
    public static void saTntNOuvrePasSaCellule(GameTestHelper helper) {
        essai(helper, (s, police, detenu) -> {
            ServerLevel level = helper.getLevel();
            menotter(helper, police, detenu);
            helper.assertTrue(incarcerer(helper, police, detenu, 5) == Outcome.DONE, "incarcéré");
            JoueurDeTest complice = citoyen(s, "ce_tnt", 5.5, 1, 4.5);
            // Les joueurs à l'abri du souffle.
            for (JoueurDeTest j : new JoueurDeTest[] {police, detenu, complice}) {
                placer(helper, j, j.joueur().getX() - helper.absoluteVec(Vec3.ZERO).x, 40, 2.5);
            }
            Vec3 centre = helper.absoluteVec(new Vec3(3.0, 2.1, 3.0));
            BlockPos paroi = new BlockPos(4, 2, 3);
            PrimedTnt sienne = new PrimedTnt(level, centre.x, centre.y, centre.z, detenu.joueur());
            level.explode(sienne, centre.x, centre.y, centre.z, 4.0f, Level.ExplosionInteraction.TNT);
            helper.assertTrue(level.getBlockState(helper.absolutePos(paroi)).is(Blocks.STONE)
                    && level.getBlockState(helper.absolutePos(new BlockPos(3, 1, 3))).is(Blocks.STONE),
                    "sa charge ne perce pas");
            level.explode(null, centre.x, centre.y, centre.z, 4.0f, Level.ExplosionInteraction.TNT);
            helper.assertTrue(level.getBlockState(helper.absolutePos(paroi)).is(Blocks.STONE),
                    "une charge sans auteur née dans la cellule non plus");
            PrimedTnt autre = new PrimedTnt(level, centre.x, centre.y, centre.z, complice.joueur());
            level.explode(autre, centre.x, centre.y, centre.z, 4.0f, Level.ExplosionInteraction.TNT);
            helper.assertTrue(level.getBlockState(helper.absolutePos(paroi)).isAir(), "celle d'un complice perce");
            for (BlockPos pos : BlockPos.betweenClosed(1, 1, 1, 4, 4, 4)) {
                helper.setBlock(pos.immutable(), Blocks.AIR);
            }
        });
    }
}
