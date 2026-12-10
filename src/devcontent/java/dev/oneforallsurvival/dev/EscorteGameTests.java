package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.police.EscortService;
import dev.oneforallsurvival.police.EscortService.Outcome;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.PoliceRestraints;
import dev.oneforallsurvival.police.Restraint;
import dev.oneforallsurvival.police.RestraintService;
import dev.oneforallsurvival.police.RestraintStatePacket;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'escorte d'un menotté (lot P1, tâche 6), côté serveur : un seul escorté par policier, la traction envoyée à son client,
 * le replacement (loin, ou autre dimension) sur une case sûre, le clic main vide par le vrai paquet, et toutes les fins.
 * Les joueurs d'essai ne se déplacent pas d'eux-mêmes : seul un replacement les bouge.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class EscorteGameTests {

    private static final String LOT = "police_escorte";
    /** Hauteur (relative au gabarit) des planchers d'essai, hors de la boîte close : à plus de 10 blocs de son sol. */
    private static final int HAUT = 20;

    private EscorteGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        EscortService.reset();
        RestraintService.reset();
        SoinsGameTests.apres(level);
    }

    /** Un policier et un menotté, côte à côte. */
    private record Paire(JoueurDeTest police, JoueurDeTest cible) {
        ServerPlayer p() {
            return police.joueur();
        }

        ServerPlayer c() {
            return cible.joueur();
        }

        boolean escorte() {
            return EscortService.escortOf(p().getUUID()).filter(c().getUUID()::equals).isPresent();
        }
    }

    private static Paire paire(GameTestHelper helper, SoinsGameTests.Scene s, String nom, double x, double z) {
        JoueurDeTest police = MenottesGameTests.joueur(s, nom + "p", RoleBook.POLICE_ROLE_ID, x, z);
        JoueurDeTest cible = MenottesGameTests.joueur(s, nom + "c", RoleBook.DEFAULT_ROLE_ID, x + 1, z);
        MenottesGameTests.menotterUnEtourdi(police.joueur(), cible.joueur(), new ItemStack(PoliceRegistry.HANDCUFFS.get()));
        helper.assertTrue(Restraint.isCuffed(cible.joueur()) && police.joueur().getMainHandItem().isEmpty(),
                "départ : " + nom + " menotté, main vide");
        cible.contraintesRecues();
        return new Paire(police, cible);
    }

    private static int lignes(GameTestHelper helper, PoliceAction action, ServerPlayer cible) {
        return MenottesGameTests.lignes(helper, action, cible).size();
    }

    private static Optional<RestraintStatePacket> dernierEtat(JoueurDeTest j) {
        List<RestraintStatePacket> recus = j.contraintesRecues();
        return recus.isEmpty() ? Optional.empty() : Optional.of(recus.get(recus.size() - 1));
    }

    private static void cliquer(JoueurDeTest police, ServerPlayer cible, boolean accroupi, InteractionHand main) {
        police.envoyerVanille(ServerboundInteractPacket.createInteractionPacket(cible, accroupi, main),
                ServerboundInteractPacket::new);
        police.joueur().setShiftKeyDown(false);
    }

    private static void placer(GameTestHelper helper, ServerPlayer p, double x, double y, double z) {
        Vec3 la = helper.absoluteVec(new Vec3(x, y, z));
        p.teleportTo(la.x, la.y, la.z);
    }

    // --- Un seul ---------------------------------------------------------------------------------------------------

    /** Un policier escorte une personne à la fois, une personne n'a qu'un escorteur ; le second geste relâche. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unSeulEscorteParPolicier(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            Paire a = paire(helper, s, "es_a", 1.5, 1.5);
            Paire b = paire(helper, s, "es_b", 1.5, 3.5);
            JoueurDeTest libre = MenottesGameTests.joueur(s, "es_libre", RoleBook.DEFAULT_ROLE_ID, 3.5, 1.5);
            JoueurDeTest citoyen = MenottesGameTests.joueur(s, "es_cit", RoleBook.DEFAULT_ROLE_ID, 2.5, 2.5);

            helper.assertTrue(EscortService.toggle(citoyen.joueur(), a.c()) == Outcome.NOT_ALLOWED, "un citoyen : refusé");
            helper.assertTrue(EscortService.toggle(a.p(), libre.joueur()) == Outcome.NOT_CUFFED, "pas menotté");
            helper.assertTrue(EscortService.toggle(a.p(), a.c()) == Outcome.STARTED && a.escorte(), "l'escorte commence");
            helper.assertTrue(EscortService.toggle(a.p(), b.c()) == Outcome.BUSY && a.escorte(),
                    "il escorte déjà quelqu'un");
            helper.assertTrue(EscortService.toggle(b.p(), a.c()) == Outcome.BUSY
                    && EscortService.escortOf(b.p().getUUID()).isEmpty(), "elle est déjà escortée");
            helper.assertTrue(EscortService.toggle(a.p(), a.c()) == Outcome.STOPPED && !a.escorte(), "second geste");
            helper.assertTrue(EscortService.toggle(b.p(), a.c()) == Outcome.STARTED, "libre à un autre policier");

            Paire loin = paire(helper, s, "es_l", 1.5, 5.5);
            placer(helper, loin.p(), 6.5, 1, 1.5);
            helper.assertTrue(EscortService.toggle(loin.p(), loin.c()) == Outcome.NOT_ALLOWED
                    && EscortService.escortOf(loin.p().getUUID()).isEmpty(), "trop loin pour commencer");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    // --- Suivre ----------------------------------------------------------------------------------------------------

    /**
     * Au-delà de 2,5 blocs, un mouvement vers le policier part pour le client de l'escorté (au sol seulement) ; resté à plus
     * de 10 blocs 2 s, il est replacé en moins de 3 s près de lui, sur un sol plein, jamais de l'autre côté d'un mur.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void lEscorteSuitEtSeReplace(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        MinecraftServer serveur = helper.getLevel().getServer();
        Paire a = paire(helper, s, "es_s", 2.5, 2.5);
        helper.assertTrue(EscortService.toggle(a.p(), a.c()) == Outcome.STARTED, "départ");

        a.c().setOnGround(true);
        a.c().hurtMarked = false;
        a.c().setDeltaMovement(Vec3.ZERO);
        EscortService.tick(serveur);
        helper.assertTrue(!a.c().hurtMarked && a.c().getDeltaMovement().equals(Vec3.ZERO), "à un bloc : rien ne bouge");

        placer(helper, a.p(), 2.5, 1, 6.5);
        EscortService.tick(serveur);
        Vec3 elan = a.c().getDeltaMovement();
        helper.assertTrue(a.c().hurtMarked && elan.z > 0.15 && elan.x < 0 && elan.y <= 0,
                "au-delà de 2,5 blocs : tiré vers le policier : " + elan);

        a.c().setOnGround(false);
        a.c().hurtMarked = false;
        a.c().setDeltaMovement(Vec3.ZERO);
        EscortService.tick(serveur);
        helper.assertTrue(!a.c().hurtMarked, "en l'air : pas de mouvement envoyé (il planerait)");

        // Un plancher en hauteur, coupé par un mur : la place « dans le dos » du policier est derrière le mur.
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) {
                helper.setBlock(new BlockPos(x, HAUT - 1, z), Blocks.STONE);
                for (int y = HAUT; y <= HAUT + 2; y++) {
                    helper.setBlock(new BlockPos(x, y, z), z == 2 ? Blocks.STONE : Blocks.AIR);
                }
            }
        }
        a.p().setYRot(0f);
        placer(helper, a.p(), 3.5, HAUT, 3.5);
        double solDepart = a.c().getY();

        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> helper.assertTrue(a.c().getY() == solDepart, "pas avant 2 s : " + a.c().getY()))
                .thenWaitUntil(() -> helper.assertTrue(a.c().distanceTo(a.p()) < 3.0,
                        "replacé près du policier : " + a.c().distanceTo(a.p())))
                .thenExecute(() -> {
                    ServerPlayer c = a.c();
                    BlockPos pieds = c.blockPosition();
                    ServerLevel monde = helper.getLevel();
                    helper.assertTrue(monde.getBlockState(pieds.below()).isFaceSturdy(monde, pieds.below(), Direction.UP),
                            "sur un sol plein : " + monde.getBlockState(pieds.below()));
                    helper.assertTrue(monde.getBlockState(pieds).isAir() && monde.getBlockState(pieds.above()).isAir()
                            && monde.noCollision(c), "jamais dans un mur : " + pieds);
                    int murZ = helper.absolutePos(new BlockPos(3, HAUT, 2)).getZ();
                    helper.assertTrue(c.getZ() > murZ + 1, "jamais de l'autre côté du mur : " + c.getZ() + " / " + murZ);
                    helper.assertTrue(a.escorte(), "l'escorte continue");
                    for (int x = 1; x <= 5; x++) {
                        for (int z = 1; z <= 5; z++) {
                            for (int y = HAUT - 1; y <= HAUT + 2; y++) {
                                helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                            }
                        }
                    }
                    s.ranger();
                })
                .thenSucceed();
    }

    /** Aucune place sûre (policier au-dessus du vide) : l'escorté ne bouge pas ; avec un appui, il le rejoint. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void sansPlaceSureOnAttend(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        MinecraftServer serveur = helper.getLevel().getServer();
        Paire a = paire(helper, s, "es_v", 2.5, 2.5);
        helper.assertTrue(EscortService.toggle(a.p(), a.c()) == Outcome.STARTED, "départ");
        placer(helper, a.p(), 3.5, HAUT, 3.5);
        a.p().setOnGround(false);
        Vec3 depart = a.c().position();
        helper.startSequence()
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertTrue(a.c().position().equals(depart), "rien sous les pieds : on ne le pose pas dans le vide");
                    a.p().setOnGround(true);
                    EscortService.tick(serveur);
                    helper.assertTrue(a.c().position().distanceTo(a.p().position()) < 0.01,
                            "avec un appui, à la place même du policier : " + a.c().position() + " / " + a.p().position());
                    s.ranger();
                })
                .thenSucceed();
    }

    /** Le policier change de dimension : l'escorté le suit aussitôt, et son client apprend de nouveau son état. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void changerDeDimensionReplace(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        MinecraftServer serveur = helper.getLevel().getServer();
        ServerLevel ici = helper.getLevel();
        ServerLevel nether = serveur.getLevel(Level.NETHER);
        helper.assertTrue(nether != null, "le Nether existe");
        Paire a = paire(helper, s, "es_n", 2.5, 2.5);
        BlockPos centre = new BlockPos(a.p().getBlockX(), 100, a.p().getBlockZ());
        try {
            helper.assertTrue(EscortService.toggle(a.p(), a.c()) == Outcome.STARTED, "départ");
            for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-3, -1, -3), centre.offset(3, 2, 3))) {
                nether.setBlockAndUpdate(pos, pos.getY() < centre.getY() ? Blocks.STONE.defaultBlockState()
                        : Blocks.AIR.defaultBlockState());
            }
            a.cible().contraintesRecues();
            a.p().teleportTo(nether, centre.getX() + 0.5, centre.getY(), centre.getZ() + 0.5, 0f, 0f);
            EscortService.tick(serveur);
            ServerPlayer c = a.c();
            helper.assertTrue(c.level() == nether && c.distanceTo(a.p()) < 3.0 && nether.noCollision(c),
                    "dans le Nether, près de lui : " + c.level().dimension().location() + " " + c.position());
            helper.assertTrue(a.escorte() && Restraint.isCuffed(c), "toujours menotté et escorté");
            helper.assertTrue(dernierEtat(a.cible()).filter(e -> e.cuffed()
                    && e.escortedBy().equals(Optional.of(a.p().getUUID()))).isPresent(), "état renvoyé au client");
        } finally {
            Vec3 retour = helper.absoluteVec(new Vec3(2.5, 1, 2.5));
            a.p().teleportTo(ici, retour.x, retour.y, retour.z, 0f, 0f);
            a.c().teleportTo(ici, retour.x, retour.y, retour.z, 0f, 0f);
            for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-3, -1, -3), centre.offset(3, 2, 3))) {
                nether.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
            s.ranger();
        }
        helper.succeed();
    }

    // --- Finir -----------------------------------------------------------------------------------------------------

    /** Le départ du policier, sa mort et la perte du rôle terminent l'escorte ; les menottes restent. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lEscorteSArreteSiLePolicierPartMeurtOuPerdLeRole(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            MinecraftServer serveur = helper.getLevel().getServer();
            Paire part = paire(helper, s, "es_q", 1.5, 1.5);
            Paire meurt = paire(helper, s, "es_m", 1.5, 3.5);
            Paire role = paire(helper, s, "es_r", 1.5, 5.5);
            for (Paire x : List.of(part, meurt, role)) {
                helper.assertTrue(EscortService.toggle(x.p(), x.c()) == Outcome.STARTED, "départ");
                x.cible().contraintesRecues();
            }

            UUID parti = part.p().getUUID();
            part.police().quitter();
            helper.assertTrue(EscortService.escortOf(parti).isEmpty(), "le policier part : fin aussitôt");
            helper.assertTrue(lignes(helper, PoliceAction.ESCORT_END, part.c()) == 1, "une ligne de fin");
            helper.assertTrue(dernierEtat(part.cible()).filter(e -> e.cuffed() && e.escortedBy().isEmpty()).isPresent(),
                    "l'escorté apprend qu'il n'est plus escorté, toujours menotté");

            EscortService.onDeath(new LivingDeathEvent(meurt.p(), meurt.p().damageSources().generic()));
            helper.assertTrue(!meurt.escorte() && lignes(helper, PoliceAction.ESCORT_END, meurt.c()) == 1,
                    "le policier meurt : fin");

            RoleSavedData.get(serveur).book().assign(role.p().getUUID(), RoleBook.DEFAULT_ROLE_ID);
            EscortService.tick(serveur);
            helper.assertTrue(!role.escorte() && lignes(helper, PoliceAction.ESCORT_END, role.c()) == 1,
                    "le rôle perdu : fin");
            for (Paire x : List.of(part, meurt, role)) {
                helper.assertTrue(Restraint.isCuffed(x.c()), "les menottes restent");
            }
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Les menottes ouvertes (clé, équipe) ou le départ de l'escorté terminent l'escorte sur-le-champ. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lEscorteFinitAvecLesMenottesOuLeDepartDeLEscorte(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            Paire cle = paire(helper, s, "es_k", 1.5, 1.5);
            Paire equipe = paire(helper, s, "es_e", 1.5, 3.5);
            Paire depart = paire(helper, s, "es_d", 1.5, 5.5);
            for (Paire x : List.of(cle, equipe, depart)) {
                helper.assertTrue(EscortService.toggle(x.p(), x.c()) == Outcome.STARTED, "départ");
                x.cible().contraintesRecues();
            }
            RestraintService.release(cle.c(), RestraintService.Reason.KEY, equipe.p());
            helper.assertTrue(!cle.escorte() && lignes(helper, PoliceAction.ESCORT_END, cle.c()) == 1, "à la clé");
            helper.assertTrue(dernierEtat(cle.cible()).filter(e -> !e.cuffed()).isPresent(), "client : libre");
            String ouvertes = MenottesGameTests.casier(helper, cle.c(), PoliceAction.UNCUFF_KEY).get(0).text();
            helper.assertTrue(ouvertes.equals("menottes ouvertes à la clé"), "le casier dit ce qui s'ouvre : " + ouvertes);

            RestraintService.release(equipe.c(), RestraintService.Reason.STAFF, null);
            helper.assertTrue(!equipe.escorte() && lignes(helper, PoliceAction.ESCORT_END, equipe.c()) == 1,
                    "par l'équipe");

            UUID parti = depart.c().getUUID();
            ServerPlayer c = depart.c();
            depart.cible().quitter();
            helper.assertTrue(EscortService.escortOfCuffed(parti).isEmpty()
                    && EscortService.escortOf(depart.p().getUUID()).isEmpty(), "l'escorté part");
            helper.assertTrue(lignes(helper, PoliceAction.ESCORT_END, c) == 1, "une ligne de fin");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    // --- Le geste et ses traces ------------------------------------------------------------------------------------

    /** Début et fin : une ligne au journal et au casier chacun, et l'état « escorté par » chez le client. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void escorteNoteeAuCasierEtAuJournal(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            Paire a = paire(helper, s, "es_j", 2.5, 2.5);
            EscortService.toggle(a.p(), a.c());
            helper.assertTrue(dernierEtat(a.cible()).filter(e -> e.cuffed()
                    && e.escortedBy().equals(Optional.of(a.p().getUUID()))).isPresent(), "client : escorté par lui");
            helper.assertTrue(lignes(helper, PoliceAction.ESCORT_START, a.c()) == 1
                    && MenottesGameTests.casier(helper, a.c(), PoliceAction.ESCORT_START).size() == 1
                    && MenottesGameTests.lignes(helper, PoliceAction.ESCORT_START, a.c()).get(0).author()
                            .equals(a.p().getUUID()), "début au journal et au casier, par le policier");
            EscortService.toggle(a.p(), a.c());
            helper.assertTrue(dernierEtat(a.cible()).filter(e -> e.cuffed() && e.escortedBy().isEmpty()).isPresent(),
                    "client : plus escorté");
            helper.assertTrue(lignes(helper, PoliceAction.ESCORT_END, a.c()) == 1
                    && MenottesGameTests.casier(helper, a.c(), PoliceAction.ESCORT_END).size() == 1,
                    "fin au journal et au casier");
            String fin = MenottesGameTests.casier(helper, a.c(), PoliceAction.ESCORT_END).get(0).text();
            helper.assertTrue(fin.startsWith("fin d'escorte"), "le casier dit que c'est l'escorte qui finit : " + fin);
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /**
     * Le vrai paquet de clic : main vide et debout sur un menotté, l'escorte commence ; le clic gardé enfoncé ne l'arrête
     * pas ; un second clic la termine. Accroupi, un objet en main, une clé dans l'autre main ou un citoyen : pas d'escorte.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 100)
    public static void leClicMainVideEscorte(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        Paire a = paire(helper, s, "es_c", 2.5, 2.5);
        JoueurDeTest citoyen = MenottesGameTests.joueur(s, "es_cc", RoleBook.DEFAULT_ROLE_ID, 3.5, 3.5);

        cliquer(citoyen, a.c(), false, InteractionHand.MAIN_HAND);
        helper.assertTrue(EscortService.escortOfCuffed(a.c().getUUID()).isEmpty(), "un citoyen n'escorte pas");
        cliquer(a.police(), a.c(), true, InteractionHand.MAIN_HAND);
        helper.assertTrue(!a.escorte(), "accroupi : le clic reste à la fouille");
        a.p().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        cliquer(a.police(), a.c(), false, InteractionHand.MAIN_HAND);
        helper.assertTrue(!a.escorte(), "un objet en main : pas d'escorte");
        a.p().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        cliquer(a.police(), a.c(), false, InteractionHand.MAIN_HAND);
        helper.assertTrue(a.escorte(), "le clic main vide commence l'escorte");
        cliquer(a.police(), a.c(), false, InteractionHand.MAIN_HAND);
        helper.assertTrue(a.escorte(), "le clic qui se répète (touche gardée) ne l'arrête pas");

        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    cliquer(a.police(), a.c(), false, InteractionHand.MAIN_HAND);
                    helper.assertTrue(!a.escorte(), "un second clic relâche");
                    PoliceRestraints.useCuffs(null);
                    a.p().setItemInHand(InteractionHand.OFF_HAND, new ItemStack(PoliceRegistry.HANDCUFFS_KEY.get()));
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    cliquer(a.police(), a.c(), false, InteractionHand.MAIN_HAND);
                    helper.assertTrue(!a.escorte(), "une clé dans l'autre main : pas d'escorte");
                    cliquer(a.police(), a.c(), false, InteractionHand.OFF_HAND);
                    helper.assertTrue(!Restraint.isCuffed(a.c()), "la clé ouvre les menottes");
                    s.ranger();
                })
                .thenSucceed();
    }
}
