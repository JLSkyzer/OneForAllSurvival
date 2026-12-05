package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.phone.net.AntennaRules;
import dev.oneforallsurvival.phone.net.OperatorCommands;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.repair.RepairRegistry;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La taxe sur le téléphone fixée par le maire (lot T6, tâche 1) : {@code /operator tax <pourcent>}, au lendemain. La
 * taxe est un réglage global du serveur : l'essai a son lot, et l'{@code @AfterBatch} rend la taxe du lendemain, le
 * maire, l'équipe, les rôles et les opérateurs tels qu'ils étaient.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AbonnementMaireGameTests {

    private static final String LOT = "telephone_t6_taxe";

    /** Ce que l'essai a changé, rendu par {@link #ranger} (à la fin de l'essai, et après le lot s'il a échoué). */
    private static final List<Runnable> A_RENDRE = new ArrayList<>();

    private AbonnementMaireGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        ranger();
    }

    private static void ranger() {
        for (int i = A_RENDRE.size() - 1; i >= 0; i--) {
            A_RENDRE.get(i).run();
        }
        A_RENDRE.clear();
    }

    private static JoueurDeTest joueur(GameTestHelper helper, String nom) {
        MinecraftServer serveur = helper.getLevel().getServer();
        String suffixe = Long.toString(System.nanoTime(), 36);
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(),
                nom + "_" + suffixe.substring(Math.max(0, suffixe.length() - 5)),
                helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 1, 1.5)));
        UUID uuid = j.uuid();
        EconomyLedger.get(serveur).markStartingGiven(uuid);
        RoleSavedData.get(serveur).book().assign(uuid, RoleBook.DEFAULT_ROLE_ID);
        OperateurDEssai.oublier(serveur, uuid);
        A_RENDRE.add(() -> {
            if (j.connecte()) {
                j.quitter();
            }
            RoleSavedData.get(serveur).book().assign(uuid, RoleBook.DEFAULT_ROLE_ID);
            OperateurDEssai.oublier(serveur, uuid);
        });
        return j;
    }

    private static int commande(JoueurDeTest j, CommandSourceStack source, String commande) {
        return j.joueur().server.getCommands().performPrefixedCommand(source, commande);
    }

    /**
     * Citoyen, fondateur, ingénieur outillé et faux joueur au nom du maire ne fixent pas la taxe ; le maire et l'équipe,
     * si : au lendemain (celle du jour ne bouge pas), avec une ligne {@code phone.tax} à leur nom au journal.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seulsLeMaireEtLEquipeFixentLaTaxe(GameTestHelper helper) {
        try {
            MinecraftServer serveur = helper.getLevel().getServer();
            PhoneOperators registre = PhoneOperators.get(serveur);
            EconomyLedger journal = EconomyLedger.get(serveur);
            RoleBook livre = RoleSavedData.get(serveur).book();
            Optional<Integer> avant = registre.nextTaxPercent();
            A_RENDRE.add(() -> registre.resetNextTax(avant.orElse(null)));
            registre.resetNextTax(null);
            int duJour = registre.taxPercent();

            JoueurDeTest citoyen = joueur(helper, "tx_c");
            JoueurDeTest fondateur = joueur(helper, "tx_f");
            JoueurDeTest ingenieur = joueur(helper, "tx_i");
            livre.assign(ingenieur.uuid(), RoleBook.ENGINEER_ROLE_ID);
            ingenieur.joueur().setItemInHand(InteractionHand.MAIN_HAND,
                    new ItemStack(RepairRegistry.MAINTENANCE_TOOL.get()));
            helper.assertTrue(AntennaRules.hasMaintenanceTool(ingenieur.joueur()), "l'ingénieur tient l'outil");
            PhoneOperators.Result fonde = registre.found(fondateur.uuid(),
                    fondateur.joueur().getGameProfile().getName(), "Taxe " + fondateur.joueur().getGameProfile()
                            .getName().substring(5), EconomyClock.now());
            helper.assertTrue(fonde.founded(), "fondation : " + fonde.status());
            PhoneOperator op = fonde.operator();
            JoueurDeTest maire = joueur(helper, "tx_m");
            Optional<UUID> maireAvant = livre.mayor();
            A_RENDRE.add(() -> {
                if (maireAvant.isPresent()) {
                    livre.appointMayor(maireAvant.get());
                } else {
                    livre.removeMayor();
                }
            });
            livre.appointMayor(maire.uuid());
            JoueurDeTest equipe = joueur(helper, "tx_e");
            serveur.getPlayerList().getOps().add(new ServerOpListEntry(equipe.joueur().getGameProfile(), 4, false));
            A_RENDRE.add(() -> serveur.getPlayerList().getOps().remove(equipe.joueur().getGameProfile()));

            // Le journal est plafonné : en passe complète il est plein et son compte ne bouge plus. On compare ses
            // lignes de tête.
            List<EconomyLedger.Entry> tete = List.copyOf(journal.entries(0));
            for (JoueurDeTest sansDroit : List.of(citoyen, fondateur, ingenieur)) {
                helper.assertTrue(!sansDroit.joueur().hasPermissions(2), "hors de l'équipe");
                sansDroit.clesRecues();
                CommandSourceStack source = sansDroit.joueur().createCommandSourceStack();
                helper.assertTrue(OperatorCommands.setTax(source, registre, 5) == OperatorCommands.Result.NOT_ALLOWED,
                        "refusé : " + sansDroit.joueur().getGameProfile().getName());
                helper.assertTrue(commande(sansDroit, source, "operator tax 5") == 0, "commande refusée");
                helper.assertTrue(sansDroit.clesRecues().contains(OperatorCommands.KEY + "not_mayor"), "refus clair");
            }
            FakePlayer faux = FakePlayerFactory.get(helper.getLevel(), new GameProfile(maire.uuid(), "[Automate]"));
            helper.assertTrue(OperatorCommands.setTax(faux.createCommandSourceStack(), registre, 5)
                    == OperatorCommands.Result.NOT_ALLOWED, "un faux joueur au nom du maire : refusé");
            helper.assertTrue(registre.nextTaxPercent().isEmpty() && registre.taxPercent() == duJour
                    && journal.entries(0).equals(tete) && registre.byId(op.id()).isPresent(), "rien n'a changé");

            CommandSourceStack duMaire = maire.joueur().createCommandSourceStack();
            maire.clesRecues();
            helper.assertTrue(OperatorCommands.setTax(duMaire, registre, 21) == OperatorCommands.Result.OUT_OF_RANGE
                    && maire.clesRecues().contains(OperatorCommands.KEY + "tax_out_of_range")
                    && registre.nextTaxPercent().isEmpty() && journal.entries(0).equals(tete), "au-delà : refusé, dit");

            helper.assertTrue(OperatorCommands.setTax(duMaire, registre, 12) == OperatorCommands.Result.DONE,
                    "le maire fixe la taxe");
            helper.assertTrue(registre.nextTaxPercent().equals(Optional.of(12)) && registre.taxPercent() == duJour,
                    "au lendemain : celle du jour ne bouge pas");
            helper.assertTrue(maire.clesRecues().contains(OperatorCommands.KEY + "tax_set"), "le maire en est informé");
            verifierLigne(helper, journal, tete, maire.uuid(), "12");
            List<EconomyLedger.Entry> apresLeMaire = List.copyOf(journal.entries(0));

            helper.assertTrue(commande(equipe, equipe.joueur().createCommandSourceStack(), "operator tax 8") == 1
                    && registre.nextTaxPercent().equals(Optional.of(8)), "l'équipe fixe la taxe par la commande");
            verifierLigne(helper, journal, apresLeMaire, equipe.uuid(), "8");

            equipe.clesRecues();
            helper.assertTrue(commande(equipe, equipe.joueur().createCommandSourceStack(), "operator list") >= 1
                    && equipe.clesRecues().contains(OperatorCommands.KEY + "list_tax"), "la liste montre la taxe");
            helper.succeed();
        } finally {
            ranger();
        }
    }

    /** Une ligne {@code phone.tax} de cet auteur, et une seule, s'est ajoutée devant celles d'{@code avant}. */
    private static void verifierLigne(GameTestHelper helper, EconomyLedger journal, List<EconomyLedger.Entry> avant,
            UUID auteur, String pourcent) {
        List<EconomyLedger.Entry> lignes = journal.entries(0);
        EconomyLedger.Entry ligne = lignes.get(0);
        helper.assertTrue(ligne.kind().equals(EconomyLedger.KIND_PHONE_TAX) && auteur.equals(ligne.author())
                && ligne.reason().contains(pourcent + " %"), "une ligne phone.tax avec son auteur : " + ligne);
        helper.assertTrue(avant.isEmpty() ? lignes.size() == 1 : lignes.get(1).equals(avant.get(0)),
                "une seule ligne ajoutée : " + lignes.subList(0, Math.min(3, lignes.size())));
    }
}
