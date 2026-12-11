package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.grid.BreakerBlockEntity;
import dev.oneforallsurvival.grid.GridRegistry;
import dev.oneforallsurvival.grid.MeterBlockEntity;
import dev.oneforallsurvival.grid.supplier.PowerActionPacket;
import dev.oneforallsurvival.grid.supplier.PowerClient;
import dev.oneforallsurvival.grid.supplier.PowerPairing;
import dev.oneforallsurvival.grid.supplier.PowerPanelPacket;
import dev.oneforallsurvival.grid.supplier.PowerStationBlock;
import dev.oneforallsurvival.grid.supplier.PowerSupplier;
import dev.oneforallsurvival.grid.supplier.PowerSuppliers;
import dev.oneforallsurvival.machine.InlineEnergyBlock;
import dev.oneforallsurvival.phone.net.OperatorActionPacket;
import dev.oneforallsurvival.phone.net.OperatorActions;
import dev.oneforallsurvival.phone.net.OperatorCommands;
import dev.oneforallsurvival.phone.net.OperatorView;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import dev.oneforallsurvival.townhall.FieldGesture;
import dev.oneforallsurvival.townhall.RecordAuthor;
import dev.oneforallsurvival.townhall.RecordSubject;
import dev.oneforallsurvival.townhall.TownRecord;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le motif aux panneaux du poste et de l'antenne (lot maire M3, tâche 2) : le maire (ou l'équipe) chez un autre ne
 * fait rien sans motif, le motif va au registre, le fondateur n'a rien à écrire chez lui, et le serveur seul décide,
 * panneau déjà ouvert compris.
 *
 * <p>Chaque essai tient dans un seul appel ; les lignes se comparent par contenu, après la dernière d'avant.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PanneauMotifGameTests {

    private static final String LOT = "maire_motif";
    private static final String MOTIF = "Prix abusif signalé";

    private static final BlockPos POSTE = new BlockPos(2, 0, 2);
    private static final BlockPos COMPTEUR = new BlockPos(2, 0, 4);
    private static final BlockPos DISJONCTEUR = new BlockPos(3, 0, 4);
    private static final Vec3 JOUEUR = new Vec3(4.5, 0, 3.5);

    private PanneauMotifGameTests() {}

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

    /** Joueurs, maire et réseaux d'un essai : tout est rendu, même si l'essai échoue. */
    private static final class Essai implements AutoCloseable {
        final GameTestHelper helper;
        final String sfx;
        private final List<JoueurDeTest> joueurs = new ArrayList<>();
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
            JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), court + "_" + sfx, helper.absoluteVec(JOUEUR));
            Vec3 ici = helper.absoluteVec(JOUEUR);
            j.joueur().teleportTo(ici.x, ici.y, ici.z);
            j.joueur().gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            joueurs.add(j);
            livre().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
            helper.assertTrue(!j.joueur().hasPermissions(2), "pas de l'équipe : " + court);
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

        /** Un poste posé par {@code j} (l'objet en main) puis fondé. */
        PowerSupplier poste(JoueurDeTest j, String nom) {
            ServerPlayer p = j.joueur();
            ItemStack pile = new ItemStack(GridRegistry.POWER_STATION_ITEM.get());
            p.setItemInHand(InteractionHand.MAIN_HAND, pile);
            BlockPos sol = helper.absolutePos(POSTE.below());
            pile.useOn(new UseOnContext(p.serverLevel(), p, InteractionHand.MAIN_HAND, pile,
                    new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false)));
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            Optional<PowerSuppliers.Result> r = PowerStationBlock.found(p, helper.absolutePos(POSTE), nom + " " + sfx);
            helper.assertTrue(r.isPresent() && r.get().founded(), "poste fondé : " + r);
            return r.get().supplier();
        }

        /** Un compteur et un disjoncteur jumelés par le fondateur, accord du client ; {@code accepte} : actif. */
        UUID client(PowerSupplier s, JoueurDeTest fondateur, JoueurDeTest client, boolean accepte) {
            String abonne = client.joueur().getGameProfile().getName();
            helper.setBlock(COMPTEUR, GridRegistry.METER.get().defaultBlockState()
                    .setValue(InlineEnergyBlock.FACING, Direction.EAST));
            MeterBlockEntity compteur = (MeterBlockEntity) helper.getBlockEntity(COMPTEUR);
            compteur.setSubscriber(abonne);
            UUID serie = compteur.serial();
            helper.assertTrue(PowerPairing.pairMeter(fondateur.joueur(), s, compteur) == PowerPairing.PairResult.PAIRED,
                    "jumelage compteur");
            helper.setBlock(DISJONCTEUR, GridRegistry.BREAKER.get().defaultBlockState()
                    .setValue(InlineEnergyBlock.FACING, Direction.EAST));
            BreakerBlockEntity disjoncteur = (BreakerBlockEntity) helper.getBlockEntity(DISJONCTEUR);
            disjoncteur.setSubscriber(abonne);
            helper.assertTrue(PowerPairing.pairBreaker(fondateur.joueur(), s, disjoncteur)
                    == PowerPairing.PairResult.PAIRED, "jumelage disjoncteur");
            String code = registre().codeOf(serie).orElseThrow(() -> new AssertionError("pas de code"));
            helper.assertTrue(PowerPairing.consent(client.joueur(), code) == PowerPairing.Outcome.DONE, "accord");
            if (accepte) {
                helper.assertTrue(PowerPairing.accept(fondateur.joueur(), serie) == PowerPairing.Outcome.DONE,
                        "acceptation");
            }
            return serie;
        }

        PowerClient lire(UUID compteur) {
            return registre().clientOf(compteur).orElseThrow(() -> new AssertionError("client perdu"));
        }

        PowerSupplier lire(PowerSupplier s) {
            return registre().byId(s.id()).orElseThrow(() -> new AssertionError("fournisseur perdu"));
        }

        long derniereLigne() {
            return TownRecord.get(serveur()).lastSeq();
        }

        /** Les lignes de cet essai, dans l'ordre. */
        List<TownRecord.Entry> lignes() {
            List<TownRecord.Entry> out = new ArrayList<>();
            for (TownRecord.Entry e : TownRecord.get(serveur()).latest(100)) {
                if (e.seq() > ligneAvant) {
                    out.add(e);
                }
            }
            out.sort((x, y) -> Long.compare(x.seq(), y.seq()));
            return out;
        }

        @Override
        public void close() {
            if (maireAvant.isPresent()) {
                livre().appointMayor(maireAvant.get());
            } else {
                livre().removeMayor();
            }
            for (JoueurDeTest j : joueurs) {
                for (PowerSupplier s : registre().byFounder(j.uuid()).stream().toList()) {
                    for (PowerClient c : List.copyOf(registre().clients(s.id()))) {
                        PowerPairing.detachFromPanel(j.joueur(), c.meterSerial());
                    }
                }
            }
            for (JoueurDeTest j : joueurs) {
                if (j.connecte()) {
                    j.quitter();
                }
            }
            boite(helper);
            for (JoueurDeTest j : joueurs) {
                livre().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
                registre().byFounder(j.uuid()).ifPresent(s -> registre().removeIfEmpty(s.id()));
                OperateurDEssai.oublier(serveur(), j.uuid());
            }
        }
    }

    private static PowerActionPacket.Result panneau(JoueurDeTest j, PowerActionPacket paquet) {
        PowerActionPacket.clearThrottle(j.uuid());
        j.panneauxRecus();
        j.messagesRecus();
        return PowerActionPacket.apply(j.joueur(), paquet);
    }

    private static boolean demandeMotif(JoueurDeTest j) {
        List<PowerPanelPacket> etats = j.panneauxRecus();
        return !etats.isEmpty() && etats.get(etats.size() - 1).townDecision();
    }

    private static String nom(JoueurDeTest j) {
        return j.joueur().getGameProfile().getName();
    }

    private static final String REFUS = PowerActionPacket.MESSAGE + "reason_required";

    @GameTest(template = "test/plancher", batch = LOT)
    public static void sansMotifRienNeBouge(GameTestHelper helper) {
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest fondateur = essai.joueur("pm_f");
            JoueurDeTest client = essai.joueur("pm_c");
            JoueurDeTest maire = essai.maire("pm_m");
            PowerSupplier s = essai.poste(fondateur, "Motif");
            BlockPos poste = helper.absolutePos(POSTE);
            UUID compteur = essai.client(s, fondateur, client, false);
            long avant = essai.derniereLigne();

            for (String vide : new String[] {"", "   ", "§c"}) {
                for (PowerActionPacket p : new PowerActionPacket[] {PowerActionPacket.price(poste, 3L, vide),
                        PowerActionPacket.subscription(poste, 4L, vide),
                        PowerActionPacket.onMeter(PowerActionPacket.ACCEPT, poste, compteur, vide),
                        PowerActionPacket.onMeter(PowerActionPacket.REFUSE, poste, compteur, vide)}) {
                    helper.assertTrue(panneau(maire, p) == PowerActionPacket.Result.REFUSED, "refusé : " + p);
                    helper.assertTrue(maire.messagesRecus().contains(REFUS), "le motif est réclamé : " + p);
                    helper.assertTrue(demandeMotif(maire), "l'état renvoyé porte le champ : " + p);
                }
            }
            helper.assertTrue(essai.lire(s).nextPrice() == null && essai.lire(s).nextSubscription() == null,
                    "tarif inchangé");
            helper.assertTrue(essai.lire(compteur).state() == PowerClient.State.AWAITING_ACCEPT, "demande inchangée");

            helper.assertTrue(PowerPairing.accept(fondateur.joueur(), compteur) == PowerPairing.Outcome.DONE, "actif");
            helper.assertTrue(panneau(maire, PowerActionPacket.onMeter(PowerActionPacket.CUT, poste, compteur))
                    == PowerActionPacket.Result.REFUSED && !essai.lire(compteur).cut(), "coupure refusée");
            helper.assertTrue(panneau(maire, PowerActionPacket.onMeter(PowerActionPacket.DETACH, poste, compteur))
                    == PowerActionPacket.Result.REFUSED && essai.registre().clientOf(compteur).isPresent(),
                    "détachement refusé");
            helper.assertTrue(PowerPairing.setCut(fondateur.joueur(), compteur, true) == PowerPairing.Outcome.DONE,
                    "coupé par le fondateur");
            helper.assertTrue(panneau(maire, PowerActionPacket.onMeter(PowerActionPacket.RESTORE, poste, compteur))
                    == PowerActionPacket.Result.REFUSED && essai.lire(compteur).cut(), "rétablissement refusé");
            helper.assertTrue(essai.derniereLigne() == avant, "rien au registre : " + essai.lignes());
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMotifVaAuRegistre(GameTestHelper helper) {
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest fondateur = essai.joueur("pv_f");
            JoueurDeTest client = essai.joueur("pv_c");
            JoueurDeTest maire = essai.maire("pv_m");
            PowerSupplier s = essai.poste(fondateur, "Avec");
            BlockPos poste = helper.absolutePos(POSTE);
            UUID compteur = essai.client(s, fondateur, client, false);
            long avant = essai.derniereLigne();

            fondateur.messagesRecus();
            helper.assertTrue(panneau(maire, PowerActionPacket.price(poste, 1L, "  " + MOTIF + " "))
                    == PowerActionPacket.Result.DONE, "prix");
            helper.assertTrue(fondateur.messagesRecus().contains(PowerPairing.MESSAGE + "tariff_by_mayor"),
                    "le fondateur apprend le prix");
            helper.assertTrue(panneau(maire, PowerActionPacket.subscription(poste, 2L, MOTIF))
                    == PowerActionPacket.Result.DONE, "abonnement");
            helper.assertTrue(fondateur.messagesRecus().contains(PowerPairing.MESSAGE + "tariff_by_mayor"),
                    "le fondateur apprend l'abonnement");
            String[] sujets = {RecordSubject.POWER_PRICE.name(), RecordSubject.POWER_SUBSCRIPTION.name()};
            List<TownRecord.Entry> lignes = essai.lignes().stream().filter(e -> e.seq() > avant).toList();
            helper.assertTrue(lignes.size() == 2 && lignes.get(0).subject().equals(sujets[0])
                    && lignes.get(1).subject().equals(sujets[1])
                    && lignes.stream().allMatch(e -> e.reason().equals(MOTIF)), "motif au registre : " + lignes);

            long apresTarif = essai.derniereLigne();
            client.messagesRecus();
            int[] gestes = {PowerActionPacket.ACCEPT, PowerActionPacket.CUT, PowerActionPacket.RESTORE,
                    PowerActionPacket.DETACH};
            FieldGesture[] attendus = {FieldGesture.ACCEPT_CLIENT, FieldGesture.CUT, FieldGesture.RESTORE,
                    FieldGesture.DETACH};
            for (int geste : gestes) {
                fondateur.messagesRecus();
                helper.assertTrue(panneau(maire, PowerActionPacket.onMeter(geste, poste, compteur, MOTIF))
                        == PowerActionPacket.Result.DONE, "geste " + geste);
                helper.assertTrue(fondateur.messagesRecus().stream()
                        .anyMatch(m -> m.startsWith("message.oneforallsurvival.townhall.field.")),
                        "le fondateur est prévenu du geste " + geste);
            }
            verifierGestes(helper, essai, apresTarif, s, client, maire, attendus);

            // Refuser une demande.
            long avantRefus = essai.derniereLigne();
            UUID autre = essai.client(s, fondateur, client, false);
            helper.assertTrue(panneau(maire, PowerActionPacket.onMeter(PowerActionPacket.REFUSE, poste, autre, MOTIF))
                    == PowerActionPacket.Result.DONE, "refus");
            verifierGestes(helper, essai, avantRefus, s, client, maire, FieldGesture.REFUSE_CLIENT);
            // Un geste impossible (client disparu) n'écrit rien.
            long fin = essai.derniereLigne();
            helper.assertTrue(panneau(maire, PowerActionPacket.onMeter(PowerActionPacket.CUT, poste, autre, MOTIF))
                    == PowerActionPacket.Result.STALE && essai.derniereLigne() == fin, "geste périmé : rien");
            helper.succeed();
        }
    }

    private static void verifierGestes(GameTestHelper helper, Essai essai, long apres, PowerSupplier s,
            JoueurDeTest client, JoueurDeTest maire, FieldGesture... attendus) {
        List<TownRecord.Entry> lignes = essai.lignes().stream().filter(e -> e.seq() > apres).toList();
        helper.assertTrue(lignes.size() == attendus.length, "une ligne par geste : " + lignes);
        for (int i = 0; i < attendus.length; i++) {
            TownRecord.Entry e = lignes.get(i);
            helper.assertTrue(e.subject().equals(RecordSubject.FIELD_ACTION.name())
                    && e.after().equals(attendus[i].name()) && e.reason().equals(MOTIF) && e.target().equals(s.name())
                    && e.before().equals(nom(client)) && e.author().kind() == RecordAuthor.Kind.MAYOR
                    && e.author().name().equals(nom(maire)), "ligne " + attendus[i] + " : " + e);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leForfaitDemandeAussiUnMotif(GameTestHelper helper) {
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest fondateur = essai.joueur("pf_f");
            JoueurDeTest maire = essai.maire("pf_m");
            PhoneOperator op = OperateurDEssai.fonder(helper, fondateur, "Motif " + essai.sfx);
            PhoneOperators operateurs = PhoneOperators.get(essai.serveur());
            long tarif = Math.min(1L, operateurs.nextTariffCap().orElse(operateurs.tariffCap()));
            long avant = essai.derniereLigne();

            OperatorView vue = ouvrir(helper, maire, OperateurDEssai.ANTENNE);
            helper.assertTrue(vue.rights().town() && vue.rights().tariff(), "le champ du motif : " + vue.rights());
            for (String vide : new String[] {"", "  "}) {
                maire.messagesRecus();
                OperatorActions.clearThrottle(maire.uuid());
                OperatorActions.Result r = OperatorActions.apply(maire.joueur(), new OperatorActionPacket(vue.session(),
                        OperatorActionPacket.Action.SET_TARIFF, "", tarif, vide));
                helper.assertTrue(r == OperatorActions.Result.REFUSED, "sans motif : " + r);
                helper.assertTrue(maire.messagesRecus().contains(OperatorActions.MESSAGE + "reason_required"),
                        "le motif est réclamé");
            }
            helper.assertTrue(operateurs.byId(op.id()).orElseThrow(AssertionError::new).nextTariff() == null
                    && essai.derniereLigne() == avant, "forfait et registre inchangés");

            fondateur.messagesRecus();
            OperatorActions.clearThrottle(maire.uuid());
            helper.assertTrue(OperatorActions.apply(maire.joueur(), new OperatorActionPacket(vue.session(),
                    OperatorActionPacket.Action.SET_TARIFF, "", tarif, MOTIF)) == OperatorActions.Result.DONE,
                    "avec motif");
            List<TownRecord.Entry> lignes = essai.lignes().stream().filter(e -> e.seq() > avant).toList();
            helper.assertTrue(lignes.size() == 1 && lignes.get(0).subject().equals(RecordSubject.PHONE_TARIFF.name())
                    && lignes.get(0).reason().equals(MOTIF) && lignes.get(0).target().equals(op.name()),
                    "ligne du forfait : " + lignes);
            helper.assertTrue(fondateur.messagesRecus().contains(OperatorCommands.MESSAGE + "tariff_by_mayor"),
                    "le fondateur de l'opérateur est prévenu");
            helper.succeed();
        }
    }

    private static OperatorView ouvrir(GameTestHelper helper, JoueurDeTest j, BlockPos pos) {
        j.panneauxOperateurRecus();
        ServerPlayer p = j.joueur();
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        BlockPos abs = helper.absolutePos(pos);
        p.gameMode.useItemOn(p, p.serverLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));
        List<OperatorView> vues = j.panneauxOperateurRecus();
        helper.assertTrue(vues.size() == 1, "une vue à l'ouverture : " + vues.size());
        return vues.get(0);
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leFondateurNAAucunMotifADonner(GameTestHelper helper) {
        try (Essai essai = new Essai(helper)) {
            // Le maire chez lui : ni motif, ni ligne.
            JoueurDeTest maire = essai.maire("pn_m");
            JoueurDeTest client = essai.joueur("pn_c");
            PowerSupplier s = essai.poste(maire, "Chez Moi");
            BlockPos poste = helper.absolutePos(POSTE);
            UUID compteur = essai.client(s, maire, client, true);
            long avant = essai.derniereLigne();
            helper.assertTrue(panneau(maire, PowerActionPacket.price(poste, 1L)) == PowerActionPacket.Result.DONE,
                    "son prix, sans motif");
            helper.assertTrue(!demandeMotif(maire), "aucun champ chez soi");
            helper.assertTrue(panneau(maire, PowerActionPacket.onMeter(PowerActionPacket.CUT, poste, compteur))
                    == PowerActionPacket.Result.DONE && essai.lire(compteur).cut(), "sa coupure, sans motif");
            helper.assertTrue(essai.derniereLigne() == avant, "rien au registre : " + essai.lignes());

            PhoneOperator op = OperateurDEssai.fonder(helper, maire, "Maison " + essai.sfx);
            OperatorView vue = ouvrir(helper, maire, OperateurDEssai.ANTENNE);
            helper.assertTrue(!vue.rights().town(), "aucun champ chez soi : " + vue.rights());
            OperatorActions.clearThrottle(maire.uuid());
            helper.assertTrue(OperatorActions.apply(maire.joueur(), new OperatorActionPacket(vue.session(),
                    OperatorActionPacket.Action.SET_TARIFF, "", 0L)) == OperatorActions.Result.DONE
                    && essai.derniereLigne() == avant, "son forfait, sans motif ni ligne : " + op.name());
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lIngenieurSansGradeAgitCommeAvant(GameTestHelper helper) {
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest fondateur = essai.joueur("pi_f");
            JoueurDeTest client = essai.joueur("pi_c");
            JoueurDeTest ingenieur = essai.ingenieur("pi_i");
            PowerSupplier s = essai.poste(fondateur, "Metier");
            BlockPos poste = helper.absolutePos(POSTE);
            UUID compteur = essai.client(s, fondateur, client, true);
            long avant = essai.derniereLigne();
            helper.assertTrue(panneau(ingenieur, PowerActionPacket.onMeter(PowerActionPacket.CUT, poste, compteur))
                    == PowerActionPacket.Result.DONE && essai.lire(compteur).cut(), "l'ingénieur coupe sans motif");
            helper.assertTrue(!demandeMotif(ingenieur), "aucun champ pour lui");
            helper.assertTrue(essai.derniereLigne() == avant, "rien au registre : " + essai.lignes());
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leGradeChangePanneauOuvert(GameTestHelper helper) {
        try (Essai essai = new Essai(helper)) {
            JoueurDeTest fondateur = essai.joueur("pg_f");
            // Ingénieur : il garde l'accès au panneau avant et après le grade.
            JoueurDeTest elu = essai.ingenieur("pg_e");
            PowerSupplier s = essai.poste(fondateur, "Grade");
            BlockPos poste = helper.absolutePos(POSTE);
            long avant = essai.derniereLigne();
            elu.panneauxRecus();
            PowerActionPacket.sendState(elu.joueur(), poste, true);
            helper.assertTrue(!demandeMotif(elu), "panneau ouvert avant la nomination : aucun champ");

            essai.livre().appointMayor(elu.uuid());
            helper.assertTrue(panneau(elu, PowerActionPacket.price(poste, 1L)) == PowerActionPacket.Result.REFUSED,
                    "nommé depuis : le serveur exige le motif");
            helper.assertTrue(demandeMotif(elu), "l'état renvoyé porte le champ");
            helper.assertTrue(essai.lire(s).nextPrice() == null && essai.derniereLigne() == avant, "rien n'a bougé");

            essai.livre().removeMayor();
            helper.assertTrue(panneau(elu, PowerActionPacket.price(poste, 1L)) == PowerActionPacket.Result.DONE,
                    "grade retiré : il agit comme ingénieur");
            helper.assertTrue(!demandeMotif(elu), "le champ disparaît");
            helper.assertTrue(essai.derniereLigne() == avant, "rien au registre : " + essai.lignes());
            helper.succeed();
        }
    }
}
