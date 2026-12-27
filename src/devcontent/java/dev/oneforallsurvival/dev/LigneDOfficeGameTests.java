package dev.oneforallsurvival.dev;

import com.mojang.datafixers.util.Either;
import dev.oneforallsurvival.bench.BenchConfig;
import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.bench.BenchMenu;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneRegistry;
import dev.oneforallsurvival.phone.net.PhoneNetwork;
import dev.oneforallsurvival.phone.net.PhoneSims;
import dev.oneforallsurvival.phone.net.RelayFailure;
import dev.oneforallsurvival.phone.net.RelayPlanner;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.net.SimNumbers;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les réglages ouverts à tous, vrais par défaut pour les joueurs : chaque téléphone a sa ligne « 555-xxxx » sans carte ni
 * antenne ({@code freeLine}), et l'établi d'ingénieur s'ouvre sans être ingénieur ({@code engineerBenchOpenToAll}). Le
 * serveur d'essai les met faux pour les autres essais ({@link ReglagesHistoriquesPourEssais}) ; chaque essai ici les
 * règle puis les rend.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class LigneDOfficeGameTests {

    private static final String LOT = "ligne_office";
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final Vec3 JOUEUR = new Vec3(2.5, 1.0, 2.5);

    private LigneDOfficeGameTests() {}

    private static ItemStack telephone() {
        return new ItemStack(PhoneRegistry.PHONE.get());
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void chaqueTelephoneALaLigne555SansCarteNiAntenne(GameTestHelper helper) {
        PhoneConfig.forceFreeLine(true);
        JoueurDeTest a = JoueurDeTest.rejoindre(helper.getLevel(), "LigneA", helper.absoluteVec(JOUEUR));
        try {
            var serveur = helper.getLevel().getServer();
            ItemStack un = telephone();
            ItemStack deux = telephone();
            helper.assertTrue(PhoneSims.check(serveur, un) == PhoneSims.Validity.ACTIVE, "ligne active sans carte");
            SimCard l1 = PhoneSims.line(serveur, un).orElseThrow();
            SimCard l2 = PhoneSims.line(serveur, deux).orElseThrow();
            helper.assertTrue(SimNumbers.isFree(l1.number()) && SimNumbers.isFree(l2.number()),
                    "numéros en 555 : " + SimNumbers.format(l1.number()) + " / " + SimNumbers.format(l2.number()));
            helper.assertTrue(!l1.number().equals(l2.number()), "deux téléphones, deux numéros");
            helper.assertTrue(SimNumbers.format(l1.number()).matches("555-\\d{4}"), "affiché : " + SimNumbers.format(l1.number()));
            helper.assertTrue(PhoneSims.line(serveur, un).orElseThrow().number().equals(l1.number()),
                    "le numéro suit le téléphone");
            helper.assertTrue(SimNumbers.parse("555-0142").filter("5550142"::equals).isPresent()
                    && SimNumbers.parse("555 0142").isPresent() && SimNumbers.parse("55501").isEmpty(),
                    "lecture des numéros saisis");
            PhoneNetwork.Reading r = PhoneNetwork.reading(a.joueur(), un, false);
            helper.assertTrue(r.status().bars() >= 1 && r.status().sim() == PhoneSims.Validity.ACTIVE,
                    "signal plein sans antenne : " + r.status().bars());
            helper.assertTrue(PhoneNetwork.reading(a.joueur(), un, true).status().bars() == 0, "mode avion : 0 barre");
            helper.succeed();
        } finally {
            PhoneConfig.forceFreeLine(false);
            a.quitter();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unAppelPasseSansAntenneParLeNumero555(GameTestHelper helper) {
        PhoneConfig.forceFreeLine(true);
        JoueurDeTest a = JoueurDeTest.rejoindre(helper.getLevel(), "AppelA", helper.absoluteVec(JOUEUR));
        try {
            var serveur = helper.getLevel().getServer();
            ItemStack appelant = telephone();
            ItemStack appele = telephone();
            String numero = PhoneSims.line(serveur, appele).orElseThrow().number();
            GlobalPos ou = GlobalPos.of(helper.getLevel().dimension(), helper.absolutePos(POS));
            Either<RelayPlanner.Route, RelayFailure> ok = PhoneNetwork.route(serveur, a.joueur(), appelant, false,
                    SimNumbers.format(numero), ou);
            helper.assertTrue(ok.left().isPresent(), "l'appel passe sans antenne : " + ok.right());
            Either<RelayPlanner.Route, RelayFailure> inconnu = PhoneNetwork.route(serveur, a.joueur(), appelant, false,
                    "555-9999".equals(SimNumbers.format(numero)) ? "555-9998" : "555-9999", ou);
            helper.assertTrue(inconnu.right().map(f -> f.reason() == RelayFailure.Reason.CALLEE_UNKNOWN).orElse(false),
                    "numéro inconnu : " + inconnu.right());
            Either<RelayPlanner.Route, RelayFailure> avion = PhoneNetwork.route(serveur, a.joueur(), appelant, true,
                    numero, ou);
            helper.assertTrue(avion.right().map(f -> f.reason() == RelayFailure.Reason.CALLER_AIRPLANE).orElse(false),
                    "mode avion : " + avion.right());
            Optional<SimCard> ligne = PhoneNetwork.lineOf(serveur, SimNumbers.format(numero));
            helper.assertTrue(ligne.isPresent(), "la ligne se retrouve par son numéro");
            helper.succeed();
        } finally {
            PhoneConfig.forceFreeLine(false);
            a.quitter();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void toutLeMondeOuvreLEtabliIngenieur(GameTestHelper helper) {
        BenchConfig.forceEngineerBenchOpenToAll(true);
        ResourceLocation id = new ResourceLocation("oneforallsurvival", "engineer_bench");
        helper.assertTrue(BuiltInRegistries.BLOCK.containsKey(id), "bloc engineer_bench absent");
        helper.setBlock(POS, BuiltInRegistries.BLOCK.get(id));
        JoueurDeTest citoyen = JoueurDeTest.rejoindre(helper.getLevel(), "IngenieurTous", helper.absoluteVec(JOUEUR));
        try {
            RoleSavedData.get(helper.getLevel().getServer()).book().assign(citoyen.uuid(), RoleBook.DEFAULT_ROLE_ID);
            BlockPos banc = helper.absolutePos(POS);
            helper.getLevel().getBlockState(banc).use(helper.getLevel(), citoyen.joueur(), InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(banc), Direction.UP, banc, false));
            helper.assertTrue(citoyen.joueur().containerMenu instanceof BenchMenu m && m.kind() == BenchKind.ENGINEER,
                    "un citoyen ouvre l'établi d'ingénieur : " + citoyen.joueur().containerMenu);
            BenchConfig.forceEngineerBenchOpenToAll(false);
            helper.assertTrue(!BenchKind.ENGINEER.canUse(citoyen.joueur()), "réglage faux : réservé au métier");
            helper.succeed();
        } finally {
            BenchConfig.forceEngineerBenchOpenToAll(false);
            citoyen.joueur().closeContainer();
            citoyen.quitter();
        }
    }
}
