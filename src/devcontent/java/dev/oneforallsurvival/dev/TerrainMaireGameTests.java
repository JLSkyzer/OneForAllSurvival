package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.grid.BreakerBlock;
import dev.oneforallsurvival.grid.BreakerBlockEntity;
import dev.oneforallsurvival.grid.GridRegistry;
import dev.oneforallsurvival.grid.MeterBlockEntity;
import dev.oneforallsurvival.grid.supplier.PowerPairing;
import dev.oneforallsurvival.grid.supplier.PowerStationBlock;
import dev.oneforallsurvival.grid.supplier.PowerSupplier;
import dev.oneforallsurvival.grid.supplier.PowerSuppliers;
import dev.oneforallsurvival.machine.InlineEnergyBlock;
import dev.oneforallsurvival.phone.PhoneRegistry;
import dev.oneforallsurvival.phone.net.AntennaBlock;
import dev.oneforallsurvival.phone.net.AntennaItem;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.townhall.Announcements;
import dev.oneforallsurvival.townhall.FieldDecisions;
import dev.oneforallsurvival.townhall.FieldGesture;
import dev.oneforallsurvival.townhall.RecordAuthor;
import dev.oneforallsurvival.townhall.RecordSubject;
import dev.oneforallsurvival.townhall.TownRecord;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les gestes de terrain du maire sur le réseau d'un autre au registre public (lot maire M3, tâche 1) : bris,
 * jumelage, bascule d'un disjoncteur, pose du matériel d'un autre, fondation à son nom. Une ligne par geste, après
 * l'effet ; rien pour le fondateur, l'ingénieur sur un bloc, ni pour un geste refusé.
 *
 * <p>Chaque essai tient dans un seul appel : le maire, qui est celui du serveur, est rendu avant qu'un autre ne tourne.
 * Les lignes se comparent par contenu (celles de l'essai, après la dernière d'avant), jamais par compte du registre.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class TerrainMaireGameTests {

    private static final String LOT = "maire_terrain";
    private static final String AVIS = "message.oneforallsurvival.townhall.field.";

    private static final BlockPos POSTE = new BlockPos(2, 0, 2);
    private static final BlockPos COMPTEUR = new BlockPos(2, 0, 5);
    private static final BlockPos DISJONCTEUR = new BlockPos(3, 0, 5);
    private static final BlockPos AUTRE_POSE = new BlockPos(5, 0, 2);
    private static final BlockPos AUTRE_ANTENNE = new BlockPos(5, 0, 4);
    private static final Vec3 JOUEUR = new Vec3(5.5, 0, 6.5);

    private TerrainMaireGameTests() {}

    private static void boite(GameTestHelper helper) {
        for (int x = 0; x <= 7; x++) {
            for (int z = 0; z <= 7; z++) {
                boolean bord = x == 0 || x == 7 || z == 0 || z == 7;
                helper.setBlock(new BlockPos(x, -1, z), Blocks.STONE);
                for (int y = 0; y <= 3; y++) {
                    helper.setBlock(new BlockPos(x, y, z), bord ? Blocks.STONE : Blocks.AIR);
                }
                helper.setBlock(new BlockPos(x, 4, z), Blocks.STONE);
            }
        }
        helper.setBlock(new BlockPos(4, 4, 4), Blocks.GLOWSTONE);
        BlockPos a = helper.absolutePos(new BlockPos(0, -1, 0));
        BlockPos b = helper.absolutePos(new BlockPos(8, 5, 8));
        AABB zone = new AABB(a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ());
        for (Entity reste : helper.getLevel().getEntities((Entity) null, zone, e -> !(e instanceof ServerPlayer))) {
            reste.discard();
        }
    }

    /** Joueurs, maire, équipe et réseaux d'un essai : tout est rendu, même si l'essai échoue. */
    private static final class Essai implements AutoCloseable {
        final GameTestHelper helper;
        final String sfx;
        private final List<JoueurDeTest> joueurs = new ArrayList<>();
        private final List<GameProfile> equipe = new ArrayList<>();
        private final List<UUID> uuids = new ArrayList<>();
        private final Optional<UUID> maireAvant;
        private final long ligneAvant;

        Essai(GameTestHelper helper) {
            this.helper = helper;
            boite(helper);
            String s = Long.toString(System.nanoTime(), 36);
            this.sfx = s.substring(Math.max(0, s.length() - 5));
            this.maireAvant = livre().mayor();
            livre().removeMayor();
            this.ligneAvant = TownRecord.get(serveur()).lastSeq();
        }

        MinecraftServer serveur() {
            return helper.getLevel().getServer();
        }

        PowerSuppliers registre() {
            return PowerSuppliers.get(serveur());
        }

        RoleBook livre() {
            return RoleSavedData.get(serveur()).book();
        }

        JoueurDeTest joueur(String court) {
            String nom = court + "_" + sfx;
            JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(JOUEUR));
            Vec3 ici = helper.absoluteVec(JOUEUR);
            j.joueur().teleportTo(ici.x, ici.y, ici.z);
            j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            joueurs.add(j);
            uuids.add(j.uuid());
            livre().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
            helper.assertTrue(!j.joueur().hasPermissions(2), "pas de l'équipe : " + nom);
            return j;
        }

        /** Le même joueur, reconnecté (il garde son nom, donc son identifiant). */
        JoueurDeTest revenir(JoueurDeTest parti) {
            JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom(parti), helper.absoluteVec(JOUEUR));
            joueurs.add(j);
            return j;
        }

        JoueurDeTest maire(String court) {
            JoueurDeTest j = joueur(court);
            livre().appointMayor(j.uuid());
            return j;
        }

        JoueurDeTest ingenieur(String court) {
            JoueurDeTest j = joueur(court);
            livre().assign(j.uuid(), RoleBook.ENGINEER_ROLE_ID);
            return j;
        }

        /** Un fournisseur sans poste, au nom de ce joueur. */
        PowerSupplier fournisseur(JoueurDeTest fondateur, String nom) {
            PowerSuppliers.Result r = registre().found(fondateur.uuid(), nom(fondateur), nom + " " + sfx);
            helper.assertTrue(r.founded(), "fondation de " + nom + " : " + r.status());
            return r.supplier();
        }

        MeterBlockEntity compteur(String abonne) {
            helper.setBlock(COMPTEUR, GridRegistry.METER.get().defaultBlockState()
                    .setValue(InlineEnergyBlock.FACING, Direction.EAST));
            MeterBlockEntity be = (MeterBlockEntity) helper.getBlockEntity(COMPTEUR);
            be.setSubscriber(abonne);
            be.serial();
            return be;
        }

        BreakerBlockEntity disjoncteur(String abonne) {
            helper.setBlock(DISJONCTEUR, GridRegistry.BREAKER.get().defaultBlockState()
                    .setValue(InlineEnergyBlock.FACING, Direction.EAST));
            BreakerBlockEntity be = (BreakerBlockEntity) helper.getBlockEntity(DISJONCTEUR);
            be.setSubscriber(abonne);
            return be;
        }

        /** Les lignes de terrain écrites depuis le début de l'essai, dans l'ordre. */
        List<TownRecord.Entry> lignes() {
            List<TownRecord.Entry> out = new ArrayList<>();
            for (TownRecord.Entry e : TownRecord.get(serveur()).latest(100)) {
                if (e.seq() > ligneAvant && e.subject().equals(RecordSubject.FIELD_ACTION.name())) {
                    out.add(e);
                }
            }
            out.sort((x, y) -> Long.compare(x.seq(), y.seq()));
            return Collections.unmodifiableList(out);
        }

        List<String> gestes() {
            return lignes().stream().map(TownRecord.Entry::after).toList();
        }

        void attendre(String quoi, FieldGesture... attendus) {
            List<String> noms = new ArrayList<>();
            for (FieldGesture g : attendus) {
                noms.add(g.name());
            }
            helper.assertTrue(gestes().equals(noms), quoi + " : attendu " + noms + ", vu " + gestes());
        }

        @Override
        public void close() {
            for (GameProfile profil : equipe) {
                serveur().getPlayerList().getOps().remove(profil);
            }
            if (maireAvant.isPresent()) {
                livre().appointMayor(maireAvant.get());
            } else {
                livre().removeMayor();
            }
            for (JoueurDeTest j : joueurs) {
                if (j.connecte()) {
                    j.quitter();
                }
            }
            boite(helper);
            for (UUID uuid : uuids) {
                livre().assign(uuid, RoleBook.DEFAULT_ROLE_ID);
                registre().byFounder(uuid).ifPresent(s -> registre().removeIfEmpty(s.id()));
                OperateurDEssai.oublier(serveur(), uuid);
            }
        }
    }

    private static String nom(JoueurDeTest j) {
        return j.joueur().getGameProfile().getName();
    }

    private static BlockHitResult tir(GameTestHelper helper, BlockPos pos) {
        BlockPos abs = helper.absolutePos(pos);
        return new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false);
    }

    private static void clicDroit(GameTestHelper helper, ServerPlayer p, BlockPos pos) {
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.gameMode.useItemOn(p, p.serverLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, tir(helper, pos));
    }

    private static boolean casser(GameTestHelper helper, ServerPlayer p, BlockPos pos) {
        return p.gameMode.destroyBlock(helper.absolutePos(pos));
    }

    /** Pose comme le ferait le joueur : l'objet en main, un clic sur le sol sous {@code pos}. */
    private static void poser(GameTestHelper helper, ServerPlayer p, BlockPos pos, ItemStack pile) {
        p.setItemInHand(InteractionHand.MAIN_HAND, pile);
        BlockPos sol = helper.absolutePos(pos.below());
        InteractionResult r = pile.useOn(new UseOnContext(p.serverLevel(), p, InteractionHand.MAIN_HAND, pile,
                new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false)));
        helper.assertTrue(r.consumesAction(), "la pose devait réussir en " + pos + " : " + r);
    }

    private static boolean ferme(GameTestHelper helper) {
        return helper.getBlockState(DISJONCTEUR).getValue(BreakerBlock.CLOSED);
    }

    /** Jumelés par {@code jumeleur}, accord et acceptation sans passer par les gestes inscrits. */
    private static void raccorder(GameTestHelper helper, Essai essai, ServerPlayer jumeleur, PowerSupplier s,
            JoueurDeTest fondateur, JoueurDeTest client, boolean avecDisjoncteur) {
        MeterBlockEntity c = essai.compteur(nom(client));
        helper.assertTrue(PowerPairing.pairMeter(jumeleur, s, c) == PowerPairing.PairResult.PAIRED, "jumelage compteur");
        if (avecDisjoncteur) {
            BreakerBlockEntity d = essai.disjoncteur(nom(client));
            helper.assertTrue(PowerPairing.pairBreaker(jumeleur, s, d) == PowerPairing.PairResult.PAIRED,
                    "jumelage disjoncteur");
        }
        String code = essai.registre().codeOf(c.serial()).orElseThrow(() -> new AssertionError("pas de code"));
        helper.assertTrue(PowerPairing.consent(client.joueur(), code) == PowerPairing.Outcome.DONE, "accord");
        helper.assertTrue(PowerPairing.accept(fondateur.joueur(), c.serial()) == PowerPairing.Outcome.DONE, "acceptation");
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void chaqueGesteDeTerrainSInscritUneFois(GameTestHelper helper) {
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest fondateur = essai.joueur("mt_fond");
            JoueurDeTest client = essai.joueur("mt_cli");
            JoueurDeTest maire = essai.maire("mt_maire");
            PowerSupplier s = essai.fournisseur(fondateur, "Terrain");
            long annonce = Announcements.get(essai.serveur()).latest().map(Announcements.Announcement::seq).orElse(0L);

            raccorder(helper, essai, maire.joueur(), s, fondateur, client, true);
            essai.attendre("jumelages", FieldGesture.PAIR_METER, FieldGesture.PAIR_BREAKER);

            UUID compteur = ((MeterBlockEntity) helper.getBlockEntity(COMPTEUR)).serial();
            PowerPairing.setCut(essai.serveur(), compteur, true);
            helper.assertTrue(!ferme(helper), "coupé : le disjoncteur est ouvert");
            client.messagesRecus();
            fondateur.messagesRecus();
            clicDroit(helper, maire.joueur(), DISJONCTEUR); // referme, et rétablit le client : une seule ligne
            helper.assertTrue(ferme(helper) && !essai.registre().clientOf(compteur).orElseThrow(AssertionError::new).cut(),
                    "refermé et rétabli");
            clicDroit(helper, maire.joueur(), DISJONCTEUR);
            helper.assertTrue(!ferme(helper), "rouvert");
            essai.attendre("bascules", FieldGesture.PAIR_METER, FieldGesture.PAIR_BREAKER, FieldGesture.BREAKER_CLOSE,
                    FieldGesture.BREAKER_OPEN);
            List<String> auClient = client.messagesRecus();
            helper.assertTrue(auClient.contains(AVIS + "breaker_open") && auClient.contains(AVIS + "breaker_close"),
                    "le client connecté apprend la bascule : " + auClient);
            List<String> auFondateur = fondateur.messagesRecus();
            helper.assertTrue(auFondateur.contains(AVIS + "breaker_open") && auFondateur.contains(AVIS + "breaker_close"),
                    "le fondateur aussi : " + auFondateur);

            // En créatif aussi, un bris part et s'inscrit.
            maire.joueur().gameMode.changeGameModeForPlayer(GameType.CREATIVE);
            helper.assertTrue(casser(helper, maire.joueur(), DISJONCTEUR), "le maire démonte le disjoncteur");
            maire.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            client.messagesRecus();
            fondateur.messagesRecus();
            helper.assertTrue(casser(helper, maire.joueur(), COMPTEUR), "le maire démonte le compteur");
            essai.attendre("bris : le compteur cassé ne compte qu'une fois", FieldGesture.PAIR_METER,
                    FieldGesture.PAIR_BREAKER, FieldGesture.BREAKER_CLOSE, FieldGesture.BREAKER_OPEN,
                    FieldGesture.BREAK_BREAKER, FieldGesture.BREAK_METER);
            auClient = client.messagesRecus();
            helper.assertTrue(auClient.contains(PowerPairing.MESSAGE + "detached")
                    && !auClient.contains(AVIS + "break_meter"), "un seul avis au client connecté : " + auClient);
            helper.assertTrue(fondateur.messagesRecus().contains(AVIS + "break_meter"), "le fondateur est prévenu");

            for (TownRecord.Entry e : essai.lignes()) {
                helper.assertTrue(e.target().equals(s.name()) && e.before().equals(nom(client))
                        && e.author().kind() == RecordAuthor.Kind.MAYOR && e.author().name().equals(nom(maire))
                        && e.reason().isEmpty() && e.amount() == 0L, "ligne : " + e);
            }
            helper.assertTrue(Announcements.get(essai.serveur()).latest().map(Announcements.Announcement::seq).orElse(0L)
                    == annonce, "aucune annonce pour un geste de terrain");
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lePosteEtLAntenne(GameTestHelper helper) {
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest fondateur = essai.joueur("mt_pfond");
            JoueurDeTest operateur = essai.joueur("mt_ofond");
            JoueurDeTest maire = essai.maire("mt_pmaire");
            poser(helper, fondateur.joueur(), POSTE, new ItemStack(GridRegistry.POWER_STATION_ITEM.get()));
            helper.assertTrue(PowerStationBlock.found(fondateur.joueur(), helper.absolutePos(POSTE),
                    "Poste " + essai.sfx).map(PowerSuppliers.Result::founded).orElse(false), "poste fondé");
            PhoneOperator op = OperateurDEssai.fonder(helper, operateur, "Onde " + essai.sfx);
            fondateur.messagesRecus();
            operateur.messagesRecus();

            helper.assertTrue(casser(helper, maire.joueur(), POSTE), "le maire démonte le poste");
            helper.assertTrue(casser(helper, maire.joueur(), OperateurDEssai.ANTENNE), "le maire démonte l'antenne");
            essai.attendre("poste et antenne", FieldGesture.BREAK_STATION, FieldGesture.BREAK_ANTENNA);
            TownRecord.Entry poste = essai.lignes().get(0);
            TownRecord.Entry antenne = essai.lignes().get(1);
            helper.assertTrue(poste.target().equals("Poste " + essai.sfx) && poste.before().equals(nom(fondateur)),
                    "ligne du poste : " + poste);
            helper.assertTrue(antenne.target().equals(op.name()) && antenne.before().equals(nom(operateur)),
                    "ligne de l'antenne : " + antenne);
            helper.assertTrue(fondateur.messagesRecus().contains(AVIS + "break_station"), "fondateur prévenu (poste)");
            helper.assertTrue(operateur.messagesRecus().contains(AVIS + "break_antenna"), "opérateur prévenu (antenne)");
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMaireReposeOuFondeAuNomDUnAutre(GameTestHelper helper) {
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest fondateur = essai.joueur("mt_rfond");
            JoueurDeTest operateur = essai.joueur("mt_rope");
            JoueurDeTest maire = essai.maire("mt_rmaire");
            PowerSupplier s = essai.fournisseur(fondateur, "Repose");
            PhoneOperator op = OperateurDEssai.fonder(helper, operateur, "Echo " + essai.sfx);
            helper.setBlock(OperateurDEssai.ANTENNE, Blocks.AIR);
            fondateur.messagesRecus();
            operateur.messagesRecus();

            ItemStack poste = new ItemStack(GridRegistry.POWER_STATION_ITEM.get());
            PowerStationBlock.markItem(poste, s);
            poser(helper, maire.joueur(), AUTRE_POSE, poste);
            ItemStack antenne = new ItemStack(PhoneRegistry.ANTENNA_ITEM.get());
            AntennaItem.markOperator(antenne, op);
            poser(helper, maire.joueur(), AUTRE_ANTENNE, antenne);
            essai.attendre("matériel reposé", FieldGesture.PLACE_STATION, FieldGesture.PLACE_ANTENNA);
            helper.assertTrue(fondateur.messagesRecus().contains(AVIS + "place_station")
                    && operateur.messagesRecus().contains(AVIS + "place_antenna"), "fondateurs prévenus");
            helper.setBlock(AUTRE_POSE, Blocks.AIR);
            helper.setBlock(AUTRE_ANTENNE, Blocks.AIR);
            essai.registre().removeIfEmpty(s.id());
            OperateurDEssai.oublier(essai.serveur(), operateur.uuid());

            // Un poste et une antenne neufs posés par un autre : le maire, même ingénieur, les fonde à son nom (au
            // panneau, le grade prime).
            essai.livre().assign(maire.uuid(), RoleBook.ENGINEER_ROLE_ID);
            poser(helper, fondateur.joueur(), AUTRE_POSE, new ItemStack(GridRegistry.POWER_STATION_ITEM.get()));
            helper.assertTrue(PowerStationBlock.found(maire.joueur(), helper.absolutePos(AUTRE_POSE),
                    "Cadeau " + essai.sfx).map(PowerSuppliers.Result::founded).orElse(false), "poste fondé");
            poser(helper, operateur.joueur(), AUTRE_ANTENNE, new ItemStack(PhoneRegistry.ANTENNA_ITEM.get()));
            helper.assertTrue(AntennaBlock.found(maire.joueur(), helper.absolutePos(AUTRE_ANTENNE),
                    "Don " + essai.sfx).map(PhoneOperators.Result::founded).orElse(false), "antenne fondée");
            essai.attendre("fondations", FieldGesture.PLACE_STATION, FieldGesture.PLACE_ANTENNA,
                    FieldGesture.FOUND_SUPPLIER, FieldGesture.FOUND_OPERATOR);
            helper.assertTrue(essai.lignes().get(2).before().equals(nom(fondateur))
                    && essai.lignes().get(3).before().equals(nom(operateur)), "au nom du poseur : " + essai.lignes());
            helper.assertTrue(fondateur.messagesRecus().contains(AVIS + "found_supplier")
                    && operateur.messagesRecus().contains(AVIS + "found_operator"), "poseurs prévenus");
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leFondateurEtLIngenieurNInscriventRien(GameTestHelper helper) {
        try (Essai essai = new Essai(helper)) {
            // Le maire chez lui.
            JoueurDeTest maire = essai.maire("mt_fmaire");
            JoueurDeTest client = essai.joueur("mt_fcli");
            PowerSupplier s = essai.fournisseur(maire, "Chez Moi");
            raccorder(helper, essai, maire.joueur(), s, maire, client, true);
            clicDroit(helper, maire.joueur(), DISJONCTEUR);
            helper.assertTrue(!ferme(helper), "le maire ouvre chez lui");
            helper.assertTrue(casser(helper, maire.joueur(), DISJONCTEUR) && casser(helper, maire.joueur(), COMPTEUR),
                    "il démonte chez lui");
            poser(helper, maire.joueur(), POSTE, new ItemStack(GridRegistry.POWER_STATION_ITEM.get()));
            helper.assertTrue(casser(helper, maire.joueur(), POSTE), "il démonte son poste");

            // Un simple ingénieur, puis le maire qui est ingénieur : sur un bloc, c'est leur métier.
            JoueurDeTest fondateur = essai.joueur("mt_ffond");
            JoueurDeTest ingenieur = essai.ingenieur("mt_fing");
            PowerSupplier autre = essai.fournisseur(fondateur, "Metier");
            for (JoueurDeTest acteur : List.of(ingenieur, maire)) {
                essai.livre().assign(acteur.uuid(), RoleBook.ENGINEER_ROLE_ID);
                raccorder(helper, essai, acteur.joueur(), autre, fondateur, client, true);
                clicDroit(helper, acteur.joueur(), DISJONCTEUR);
                helper.assertTrue(!ferme(helper), nom(acteur) + " ouvre");
                helper.assertTrue(casser(helper, acteur.joueur(), DISJONCTEUR)
                        && casser(helper, acteur.joueur(), COMPTEUR), nom(acteur) + " démonte");
            }
            essai.attendre("rien au registre");
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unGesteRefuseNEcritRien(GameTestHelper helper) {
        Consumer<BlockEvent.BreakEvent> protection = event -> event.setCanceled(true);
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest fondateur = essai.joueur("mt_xfond");
            JoueurDeTest client = essai.joueur("mt_xcli");
            JoueurDeTest citoyen = essai.joueur("mt_xcit");
            JoueurDeTest maire = essai.maire("mt_xmaire");
            PowerSupplier s = essai.fournisseur(fondateur, "Refus");
            raccorder(helper, essai, fondateur.joueur(), s, fondateur, client, true);

            clicDroit(helper, citoyen.joueur(), DISJONCTEUR);
            helper.assertTrue(ferme(helper) && !casser(helper, citoyen.joueur(), COMPTEUR), "un citoyen ne peut rien");

            FakePlayer automate = FakePlayerFactory.get(helper.getLevel(), maire.joueur().getGameProfile());
            clicDroit(helper, automate, DISJONCTEUR);
            helper.assertTrue(ferme(helper) && !casser(helper, automate, COMPTEUR), "un automate au nom du maire non plus");
            helper.assertTrue(!FieldDecisions.townHand(automate, fondateur.uuid()), "ce n'est pas la main de la ville");

            // Un bris annulé par une protection arrivée après les contrôles du mod.
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOW, false, BlockEvent.BreakEvent.class, protection);
            helper.assertTrue(!casser(helper, maire.joueur(), COMPTEUR), "le bris est annulé");
            MinecraftForge.EVENT_BUS.unregister(protection);

            // Scellé : la bascule du maire est refusée.
            helper.setBlock(DISJONCTEUR, helper.getBlockState(DISJONCTEUR).setValue(BreakerBlock.CLOSED, false)
                    .setValue(BreakerBlock.SEALED, true));
            clicDroit(helper, maire.joueur(), DISJONCTEUR);
            helper.assertTrue(!ferme(helper), "scellé");

            // Blocs non jumelés : à personne, rien au registre.
            helper.setBlock(DISJONCTEUR, Blocks.AIR);
            essai.disjoncteur("Personne");
            clicDroit(helper, maire.joueur(), DISJONCTEUR);
            helper.assertTrue(!ferme(helper) && casser(helper, maire.joueur(), DISJONCTEUR), "bloc nu : le jeu seul");
            essai.attendre("rien au registre");
            helper.succeed();
        } finally {
            MinecraftForge.EVENT_BUS.unregister(protection);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leFondateurAbsentEstPrevenu(GameTestHelper helper) {
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest fondateur = essai.joueur("mt_abfond");
            JoueurDeTest operateur = essai.joueur("mt_abope");
            JoueurDeTest client = essai.joueur("mt_abcli");
            JoueurDeTest maire = essai.maire("mt_abmaire");
            PowerSupplier s = essai.fournisseur(fondateur, "Absent");
            raccorder(helper, essai, fondateur.joueur(), s, fondateur, client, true);
            OperateurDEssai.fonder(helper, operateur, "Loin " + essai.sfx);
            fondateur.quitter();
            client.quitter();
            operateur.quitter();

            clicDroit(helper, maire.joueur(), DISJONCTEUR);
            helper.assertTrue(casser(helper, maire.joueur(), COMPTEUR)
                    && casser(helper, maire.joueur(), OperateurDEssai.ANTENNE), "gestes faits en leur absence");

            List<String> auFondateur = essai.revenir(fondateur).messagesALaConnexion();
            helper.assertTrue(auFondateur.contains(AVIS + "breaker_open") && auFondateur.contains(AVIS + "break_meter"),
                    "le fondateur absent : " + auFondateur);
            List<String> auClient = essai.revenir(client).messagesALaConnexion();
            helper.assertTrue(auClient.contains(AVIS + "breaker_open") && auClient.contains(AVIS + "break_meter"),
                    "le client absent : " + auClient);
            helper.assertTrue(essai.revenir(operateur).messagesALaConnexion().contains(AVIS + "break_antenna"),
                    "l'opérateur absent");
            helper.succeed();
        }
    }
}
