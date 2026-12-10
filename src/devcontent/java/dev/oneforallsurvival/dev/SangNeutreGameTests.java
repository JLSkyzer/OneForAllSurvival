package dev.oneforallsurvival.dev;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.HospitalsBlood;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleGate;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Le groupe sanguin n'existe pas (lot M3, tâche 5). Ces essais ne prouvent quelque chose que lancés avec Hospitals
 * ({@code -PwithPack}) ; sans lui, ils passent trivialement. Les noms, infobulles et images sont lus dans les fichiers :
 * le serveur ne charge pas les paquets de ressources, le vrai client les prouve à part.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class SangNeutreGameTests {

    private static final String LOT = "sang_neutre";
    private static final String NONE_KEY = "message.oneforallsurvival.blood.none";
    private static final List<String> GROUPES = List.of("o", "a", "b", "ab");
    private static final String CANON = "hospitals:bloodbagonegative";
    /** « O+ », « AB- », ou une lettre de groupe seule. */
    private static final Pattern GROUPE = Pattern.compile(
            "(?<![\\p{L}\\p{N}'’])(AB|A|B|O)\\s?([+]|-(?![\\p{L}])|(?![\\p{L}\\p{N}'’+-]))");

    private SangNeutreGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsReservesGameTests.ranger();
    }

    private static boolean sansHospitals(GameTestHelper helper) {
        if (ModList.get().isLoaded("hospitals")) {
            return false;
        }
        helper.succeed();
        return true;
    }

    private static JoueurDeTest joueur(GameTestHelper helper, String nom, String role, double x) {
        return SoinsReservesGameTests.joueur(helper, nom, role, new Vec3(x, 1, 1.5));
    }

    private static ItemStack pile(String id, int n) {
        return SoinsReservesGameTests.pile(new ResourceLocation(id), n);
    }

    private static int compte(ServerPlayer p, String id) {
        Inventory inventaire = p.getInventory();
        int n = 0;
        for (int i = 0; i < inventaire.getContainerSize(); i++) {
            ItemStack s = inventaire.getItem(i);
            if (new ResourceLocation(id).equals(ForgeRegistries.ITEMS.getKey(s.getItem()))) {
                n += s.getCount();
            }
        }
        return n;
    }

    private static String type(ServerPlayer p) {
        return HospitalsBlood.type(p).orElse("(aucun)");
    }

    private static List<String> poches() {
        List<String> out = new ArrayList<>();
        for (String g : GROUPES) {
            out.add("hospitals:bloodbag" + g + "positive");
            out.add("hospitals:bloodbag" + g + "negative");
        }
        return out;
    }

    private static List<String> seringues() {
        List<String> out = new ArrayList<>();
        for (String g : GROUPES) {
            out.add("hospitals:syringe_blood_" + g + "_positive");
            out.add("hospitals:syringe_blood_" + g + "_negative");
        }
        return out;
    }

    /** Connexion (Hospitals y tire un groupe au hasard parmi huit), clone, réapparition, changement de dimension. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void chaqueJoueurALeMemeGroupe(GameTestHelper helper) {
        if (sansHospitals(helper)) {
            return;
        }
        try {
            List<ServerPlayer> joueurs = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                joueurs.add(joueur(helper, "sg_co" + i, RoleBook.DEFAULT_ROLE_ID, 0.5 + i).joueur());
            }
            for (ServerPlayer p : joueurs) {
                helper.assertTrue(type(p).equals("O-"), "à la connexion : " + type(p));
            }
            ServerPlayer p = joueurs.get(0);
            ServerPlayer ancien = joueurs.get(1);

            HospitalsBlood.setType(ancien, "B+");
            ForgeEventFactory.onPlayerClone(p, ancien, true);
            helper.assertTrue(type(p).equals("O-"), "après le clone : " + type(p));

            HospitalsBlood.setType(p, "A+");
            ForgeEventFactory.firePlayerRespawnEvent(p, false);
            helper.assertTrue(type(p).equals("O-"), "après la réapparition : " + type(p));

            HospitalsBlood.setType(p, "AB-");
            ForgeEventFactory.firePlayerChangedDimensionEvent(p, Level.NETHER, Level.OVERWORLD);
            helper.assertTrue(type(p).equals("O-"), "après un changement de dimension : " + type(p));
            helper.succeed();
        } finally {
            SoinsReservesGameTests.ranger();
        }
    }

    /** Un médecin blessé et des poches d'autres groupes : le kit marche, une seule poche part, sans effet néfaste. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leKitDePerfusionAccepteTouteLaPoche(GameTestHelper helper) {
        if (sansHospitals(helper)) {
            return;
        }
        try {
            ServerPlayer p = joueur(helper, "sg_kit", RoleBook.DOCTOR_ROLE_ID, 1.5).joueur();
            SoinsReservesGameTests.enMain(p, pile("hospitals:iv_kit", 1));
            p.getInventory().setItem(5, pile("hospitals:bloodbagapositive", 2));
            p.getInventory().setItem(6, pile("hospitals:bloodbagabnegative", 1));
            // Le kit ne soigne que blessé. First Aid recalcule la vie au tic du joueur, que personne ne donne à un
            // joueur d'essai.
            FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 1f);
            FirstAidBody.set(p, EnumPlayerPart.RIGHT_LEG, 1f);
            for (int i = 0; i < 40 && p.getHealth() >= p.getMaxHealth(); i++) {
                p.doTick();
            }
            helper.assertTrue(p.getHealth() < p.getMaxHealth(), "vie encore pleine : " + p.getHealth());
            // Un groupe laissé par un autre mod : le geste le ramène avant celui d'Hospitals.
            HospitalsBlood.setType(p, "B+");
            SoinsReservesGameTests.utiliser(p);
            int restantes = poches().stream().mapToInt(id -> compte(p, id)).sum();
            helper.assertTrue(restantes == 2 && compte(p, "hospitals:bloodbagused") == 1,
                    "une poche consommée : restantes " + restantes + ", usagées " + compte(p, "hospitals:bloodbagused"));
            helper.assertTrue(compte(p, CANON) == 1 && compte(p, "hospitals:bloodbagabnegative") == 1,
                    "seule la plus grosse pile devient commune : O- " + compte(p, CANON) + ", AB- "
                            + compte(p, "hospitals:bloodbagabnegative"));
            helper.assertTrue(p.hasEffect(MobEffects.REGENERATION), "régénération attendue : " + p.getActiveEffects());
            helper.assertTrue(!p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && !p.hasEffect(MobEffects.WEAKNESS),
                    "aucun malus de groupe : " + p.getActiveEffects());
            helper.succeed();
        } finally {
            SoinsReservesGameTests.ranger();
        }
    }

    /** La seringue remplie sur soi, puis sur un autre joueur, est toujours la même. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneSeringueDePrelevementNePorteAucunGroupe(GameTestHelper helper) {
        if (sansHospitals(helper)) {
            return;
        }
        try {
            ServerPlayer p = joueur(helper, "sg_ser", RoleBook.DOCTOR_ROLE_ID, 1.5).joueur();
            ServerPlayer autre = joueur(helper, "sg_pat", RoleBook.DEFAULT_ROLE_ID, 3.5).joueur();
            String commune = "hospitals:syringe_blood_o_negative";

            HospitalsBlood.setType(p, "A+");
            SoinsReservesGameTests.enMain(p, pile("hospitals:empty_syringe", 1));
            SoinsReservesGameTests.utiliser(p);
            helper.assertTrue(compte(p, commune) == 1, "sur soi : " + p.getInventory().items);

            p.getInventory().clearContent();
            HospitalsBlood.setType(autre, "B+");
            ItemStack seringue = pile("hospitals:empty_syringe", 1);
            SoinsReservesGameTests.enMain(p, seringue);
            helper.assertTrue(ForgeHooks.onPlayerAttackTarget(p, autre), "le prélèvement du médecin n'est pas annulé");
            seringue.getItem().hurtEnemy(seringue, autre, p);
            int total = seringues().stream().mapToInt(id -> compte(p, id)).sum();
            helper.assertTrue(compte(p, commune) == 1 && total == 1, "sur un autre : " + p.getInventory().items);
            helper.succeed();
        } finally {
            SoinsReservesGameTests.ranger();
        }
    }

    /** Le testeur (créatif ou ancien objet) ne lit rien : ni sur soi, ni en frappant, et il ne s'use pas. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leTesteurNAffichePasDeGroupe(GameTestHelper helper) {
        if (sansHospitals(helper)) {
            return;
        }
        try {
            JoueurDeTest medecin = joueur(helper, "sg_tst", RoleBook.DOCTOR_ROLE_ID, 1.5);
            ServerPlayer p = medecin.joueur();
            ServerPlayer autre = joueur(helper, "sg_cob", RoleBook.DEFAULT_ROLE_ID, 3.5).joueur();
            SoinsReservesGameTests.enMain(p, pile("hospitals:blood_type_tester", 1));
            medecin.textesRecus();
            medecin.clesRecues();
            SoinsReservesGameTests.utiliser(p);
            helper.assertTrue(!ForgeHooks.onPlayerAttackTarget(p, autre), "le coup du testeur est annulé");
            List<String> textes = medecin.textesRecus();
            helper.assertTrue(textes.stream().noneMatch(t -> t.contains("lood Type")), "groupe affiché : " + textes);
            helper.assertTrue(medecin.clesRecues().contains(NONE_KEY), "le refus est dit");
            helper.assertTrue(p.getMainHandItem().getDamageValue() == 0 && p.getMainHandItem().getCount() == 1,
                    "le testeur ne s'use pas");
            helper.succeed();
        } finally {
            SoinsReservesGameTests.ranger();
        }
    }

    /** {@code /blood} d'Hospitals ne lit ni n'écrit rien, même avec les droits d'équipe, même derrière {@code /execute}. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laCommandeDesGroupesEstFermee(GameTestHelper helper) {
        if (sansHospitals(helper)) {
            return;
        }
        try {
            JoueurDeTest equipe = joueur(helper, "sg_cmd", RoleBook.DEFAULT_ROLE_ID, 1.5);
            ServerPlayer p = equipe.joueur();
            String nom = p.getGameProfile().getName();
            var commandes = p.server.getCommands();
            var source = p.createCommandSourceStack().withPermission(4);
            equipe.textesRecus();
            equipe.clesRecues();
            commandes.performPrefixedCommand(source, "blood type set " + nom + " A+");
            commandes.performPrefixedCommand(source, "execute run blood type get " + nom);
            List<String> textes = equipe.textesRecus();
            helper.assertTrue(type(p).equals("O-"), "le groupe a été changé : " + type(p));
            helper.assertTrue(textes.stream().noneMatch(t -> t.contains("lood type of")), "groupe affiché : " + textes);
            helper.assertTrue(equipe.clesRecues().contains(NONE_KEY), "le refus est dit");
            helper.succeed();
        } finally {
            SoinsReservesGameTests.ranger();
        }
    }

    private static Path fichier(String mod, String... chemin) {
        String[] reste = Arrays.copyOfRange(chemin, 1, chemin.length);
        List<String> parties = new ArrayList<>(List.of(chemin[0]));
        parties.addAll(List.of(reste));
        return ModList.get().getModFileById(mod).getFile().findResource(parties.toArray(String[]::new));
    }

    private static void lire(Map<String, String> table, Path fichier) throws IOException {
        JsonObject json = JsonParser.parseString(Files.readString(fichier, StandardCharsets.UTF_8)).getAsJsonObject();
        json.entrySet().forEach(e -> table.put(e.getKey(), e.getValue().getAsString()));
    }

    /** La langue du client : celle d'Hospitals, puis les fichiers de notre paquet par-dessus. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void aucunNomNiInfobulleNeDitUnGroupe(GameTestHelper helper) throws IOException {
        if (sansHospitals(helper)) {
            return;
        }
        Pattern sang = Pattern.compile(
                "item\\.hospitals\\.(bloodbag|syringe_blood|blood_type_tester|empty_syringe|iv_kit|mixed_blood|textbookblood).*");
        for (String langue : List.of("en_us", "fr_fr")) {
            Map<String, String> table = new TreeMap<>();
            lire(table, fichier("hospitals", "assets", "hospitals", "lang", "en_us.json"));
            Path base = fichier("oneforallsurvival", "resourcepacks", "sang_neutre", "assets", "hospitals", "lang",
                    "en_us.json");
            helper.assertTrue(Files.exists(base), "paquet absent : " + base);
            lire(table, base);
            if (langue.equals("fr_fr")) {
                lire(table, base.resolveSibling("fr_fr.json"));
            }
            List<String> fautes = new ArrayList<>();
            table.forEach((cle, valeur) -> {
                if (sang.matcher(cle).matches() && GROUPE.matcher(valeur).find()) {
                    fautes.add(cle + " = " + valeur);
                }
            });
            helper.assertTrue(fautes.isEmpty(), langue + " : " + fautes);
            List<String> nomsPoches = poches().stream().map(id -> table.get("item." + id.replace(':', '.')))
                    .distinct().toList();
            List<String> nomsSeringues = seringues().stream().map(id -> table.get("item." + id.replace(':', '.')))
                    .distinct().toList();
            helper.assertTrue(nomsPoches.size() == 1 && nomsSeringues.size() == 1,
                    langue + " : un seul nom de poche et de seringue : " + nomsPoches + " " + nomsSeringues);
            // Témoin : sans notre paquet, le motif voit bien les groupes d'Hospitals.
            Map<String, String> nu = new TreeMap<>();
            lire(nu, fichier("hospitals", "assets", "hospitals", "lang", "en_us.json"));
            helper.assertTrue(poches().stream()
                    .allMatch(id -> GROUPE.matcher(nu.get("item." + id.replace(':', '.'))).find()), "témoin du motif");
        }
        helper.succeed();
    }

    /** Les poches (groupe écrit sur l'étiquette) et la page « Blood Mechanics » sont redessinées par le paquet. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesImagesDuSangSontRedessinees(GameTestHelper helper) throws IOException {
        if (sansHospitals(helper)) {
            return;
        }
        List<String> images = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            images.add("textures/item/bloodbagtype" + i + ".png");
        }
        images.add("textures/screens/bm_medium.png");
        byte[] premiere = null;
        for (String image : images) {
            Path leur = fichier("hospitals", "assets", "hospitals", image);
            Path notre = fichier("oneforallsurvival", "resourcepacks", "sang_neutre", "assets", "hospitals", image);
            helper.assertTrue(Files.exists(leur), "image disparue d'Hospitals : " + image);
            helper.assertTrue(Files.exists(notre) && !Arrays.equals(Files.readAllBytes(leur), Files.readAllBytes(notre)),
                    "image non redessinée : " + image);
            if (image.startsWith("textures/item/")) {
                byte[] octets = Files.readAllBytes(notre);
                helper.assertTrue(premiere == null || Arrays.equals(premiere, octets), "poches différentes : " + image);
                premiere = octets;
            }
        }
        helper.succeed();
    }

    /** La réserve du lot M1 est inchangée : un citoyen ne se perfuse pas, et sa poche n'est pas touchée. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unNonMedecinResteRefuse(GameTestHelper helper) {
        if (sansHospitals(helper)) {
            return;
        }
        try {
            JoueurDeTest citoyen = joueur(helper, "sg_cit", RoleBook.DEFAULT_ROLE_ID, 1.5);
            ServerPlayer p = citoyen.joueur();
            SoinsReservesGameTests.enMain(p, pile("hospitals:iv_kit", 1));
            p.getInventory().setItem(5, pile("hospitals:bloodbagapositive", 1));
            citoyen.clesRecues();
            InteractionResult r = SoinsReservesGameTests.utiliser(p);
            helper.assertTrue(r == InteractionResult.FAIL, "refusé au citoyen : " + r);
            helper.assertTrue(compte(p, "hospitals:bloodbagapositive") == 1 && compte(p, CANON) == 0,
                    "poche intacte");
            helper.assertTrue(citoyen.clesRecues().contains(RoleGate.DOCTOR_ONLY_KEY), "refus du médecin");
            helper.succeed();
        } finally {
            SoinsReservesGameTests.ranger();
        }
    }
}
