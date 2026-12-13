package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.ward.BedService;
import dev.oneforallsurvival.hospital.ward.PerfusionService;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.role.RoleBook;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Les outils des essais de la salle d'hôpital (lot M6) : les blocs d'Hospitals quand le pack est là (sinon les blocs
 * d'essai de {@code ward_stations.json}), un coffret tenu alimenté (et coupé par un drapeau), des joueurs qui tiquent
 * leur corps et leurs effets, les réglages d'un essai rendus à la fin du lot.
 */
final class SalleOutils {

    static final BlockPos LIT = new BlockPos(3, 1, 3);
    static final BlockPos COFFRET = new BlockPos(1, 1, 1);
    static final BlockPos MONITEUR = new BlockPos(5, 1, 3);
    static final BlockPos HORS_PORTEE = new BlockPos(6, 1, 3);
    static final BlockPos PERCHE = new BlockPos(3, 1, 1);

    /** Les réglages changés par un essai, à rendre ({@link #ranger}). */
    private static final List<Runnable> RENDRE = new ArrayList<>();

    private SalleOutils() {}

    private static Block ou(String hospitals, Block essai) {
        Block vrai = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hospitals", hospitals));
        return vrai != null && vrai != Blocks.AIR ? vrai : essai;
    }

    static Block lit() {
        return ou("hospital_bed", Blocks.WAXED_WEATHERED_COPPER);
    }

    static Block moniteur() {
        return ou("heart_rate_monitor", Blocks.WAXED_EXPOSED_COPPER);
    }

    static Block tete() {
        return ou("bedside_head_unit", Blocks.WAXED_OXIDIZED_COPPER);
    }

    static Block perche() {
        return ou("iv_stand", Blocks.WAXED_COPPER_BLOCK);
    }

    /** Le kit d'Hospitals quand le pack est là, l'objet d'essai du tag {@code perfusion_kits} sinon. */
    static Item kit() {
        Item vrai = ForgeRegistries.ITEMS.getValue(new ResourceLocation("hospitals", "iv_kit"));
        return vrai != null && vrai != Items.AIR ? vrai : Items.NAUTILUS_SHELL;
    }

    /** Branche les gestes du lit et de la perche (les essais d'autres classes débranchent tout). */
    static void brancher() {
        LyingService.bindTable();
        BedService.bind();
        PerfusionService.bind();
    }

    static <T> void regler(String chemin, T valeur) {
        var reglage = BlesseGameTests.<T>reglage(HospitalConfig.SPEC, "hospital." + chemin);
        T avant = reglage.get();
        reglage.set(valeur);
        RENDRE.add(0, () -> reglage.set(avant));
    }

    static void ranger(ServerLevel level) {
        RENDRE.forEach(Runnable::run);
        RENDRE.clear();
        SoinsGameTests.apres(level);
    }

    /** La salle fermée, le lit, un coffret ; le courant coupé quand {@code coupe} est levé, rendu sinon. */
    static CabinetBlockEntity salle(GameTestHelper helper, AtomicBoolean coupe) {
        brancher();
        helper.setBlock(LIT, lit());
        CabinetBlockEntity coffret = StationsGameTests.poserCoffret(helper, COFFRET, true);
        helper.onEachTick(() -> {
            if (coupe.get()) {
                coffret.drainEnergy(100_000);
            } else {
                coffret.energy().receiveEnergy(200, false);
            }
        });
        return coffret;
    }

    /** Un joueur dont le corps et les effets avancent à chaque tic. */
    static JoueurDeTest joueur(GameTestHelper helper, SoinsGameTests.Scene s, String nom, double x, double z) {
        JoueurDeTest j = BlesseGameTests.joueur(s, nom, x, z);
        vivre(helper, j);
        return j;
    }

    static JoueurDeTest medecin(GameTestHelper helper, SoinsGameTests.Scene s, String nom, double x, double z) {
        JoueurDeTest j = s.joueur(nom, RoleBook.DOCTOR_ROLE_ID, new net.minecraft.world.phys.Vec3(x, 1, z));
        BlesseGameTests.sansProtectionDEntree(j.joueur());
        BlesseGameTests.soigner(j.joueur());
        vivre(helper, j);
        return j;
    }

    static void vivre(GameTestHelper helper, JoueurDeTest j) {
        helper.onEachTick(() -> {
            if (j.connecte()) {
                j.joueur().doTick();
            }
        });
    }

    static InteractionResult cliquer(GameTestHelper helper, JoueurDeTest j, BlockPos ou, ItemStack main,
            boolean accroupi) {
        InteractionResult r = StationsGameTests.clic(helper, j, ou, main, accroupi);
        return r;
    }

    static void coucher(GameTestHelper helper, JoueurDeTest j) {
        cliquer(helper, j, LIT, ItemStack.EMPTY, false);
        helper.assertTrue(LyingService.isLying(j.joueur()), "allongé sur le lit");
    }

    /** Toutes les parties à {@code vie}. */
    static void blesser(ServerPlayer p, float vie) {
        for (PartState partie : FirstAidBody.parts(p)) {
            FirstAidBody.set(p, partie.part(), vie);
        }
    }

    static void toutesLesParties(GameTestHelper helper, ServerPlayer p, float attendu, String cas) {
        for (PartState partie : FirstAidBody.parts(p)) {
            helper.assertTrue(Math.abs(partie.current() - attendu) < 0.01f,
                    cas + " : " + partie.part() + " = " + partie.current() + ", attendu " + attendu);
        }
    }

    static boolean porte(ServerPlayer p, net.minecraft.world.effect.MobEffect effet) {
        return p.hasEffect(effet);
    }

    static boolean surveille(ServerPlayer p) {
        return p.hasEffect(HospitalRegistry.MONITORED.get());
    }

    static boolean perfuse(ServerPlayer p) {
        return p.hasEffect(HospitalRegistry.PERFUSED.get());
    }
}
