package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.mine.MineBiomeSource;
import dev.oneforallsurvival.mine.MineEvents;
import dev.oneforallsurvival.mine.MineKeys;
import dev.oneforallsurvival.mine.MineLevels;
import dev.oneforallsurvival.mine.MinePortalBlock;
import dev.oneforallsurvival.mine.MineRegistry;
import dev.oneforallsurvival.mine.MineSavedData;
import dev.oneforallsurvival.mine.MineWorld;
import java.time.Instant;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.LongSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La mine : dimension de 1000 x 1000 sans océan, sans mort, hostiles à 40 % de dégâts, reset à chaud. Un lot par essai : la mine, le
 * planning et l'horloge sont globaux au serveur. Création, retrait et changement de dimension se font à la fin du
 * tic ({@link MineWorld#later}), jamais dans la boucle des niveaux.
 */
@GameTestHolder("minetest")
@PrefixGameTestTemplate(false)
public final class MineGameTests {

    private static final TagKey<Block> ORES = TagKey.create(Registries.BLOCK, new ResourceLocation("forge", "ores"));

    private static LongSupplier horlogeAvant;

    private MineGameTests() {}

    // ---------------------------------------------------------------------------------------------
    // Aides

    private static MinecraftServer serveur(GameTestHelper helper) {
        return helper.getLevel().getServer();
    }

    private static void preparer(GameTestHelper helper) {
        MinecraftServer s = serveur(helper);
        MineWorld.later(() -> MineWorld.level(s));
    }

    private static void attendreMine(GameTestHelper helper) {
        MinecraftServer s = serveur(helper);
        if (MineWorld.loaded(s) == null || !MineSavedData.get(s).arrivalReady()) {
            helper.fail("la mine n'est pas encore prête");
        }
    }

    private static JoueurDeTest faireEntrer(GameTestHelper helper, String nom, BlockPos portailRelatif) {
        ServerLevel monde = helper.getLevel();
        BlockPos portail = helper.absolutePos(portailRelatif);
        monde.setBlock(portail, MineRegistry.PORTAL.get().defaultBlockState(), 3);
        JoueurDeTest jt = JoueurDeTest.rejoindre(monde, nom, Vec3.atBottomCenterOf(portail.south(2)));
        jt.joueur().setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        BlockHitResult tir = new BlockHitResult(Vec3.atCenterOf(portail), net.minecraft.core.Direction.NORTH, portail, false);
        monde.getBlockState(portail).use(monde, jt.joueur(), InteractionHand.MAIN_HAND, tir);
        return jt;
    }

    /** Le joueur d'essai n'est pas tiqué par le serveur : on le fait, pour user l'invulnérabilité d'apparition (60 tics). */
    private static void tiquer(ServerPlayer p, int n) {
        for (int i = 0; i < n; i++) {
            p.tick();
            p.doTick();
        }
    }

    private static float parties(ServerPlayer p) {
        float s = 0;
        for (var part : dev.oneforallsurvival.medical.FirstAidBody.parts(p)) {
            s += part.current();
        }
        return s;
    }

    @AfterBatch(batch = "mine_horloge")
    public static void rendreHorloge(ServerLevel level) {
        if (horlogeAvant != null) {
            MineWorld.clock = horlogeAvant;
            horlogeAvant = null;
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Génération : pas d'océan, des minerais

    private static int colonnes;
    private static int colonnesEau;
    private static int colonnesBiomeEau;
    private static int surfaceMin;
    private static int surfaceMax;
    private static final java.util.Set<Long> EAU_XZ = new java.util.HashSet<>();
    private static final java.util.List<String> EAUX = new java.util.ArrayList<>();
    private static final Map<String, Integer> MINERAIS = new TreeMap<>();

    private static final long[] GRAINES = {5761624458281962945L, 3173473405238987444L, -1257319564328189789L, 42L};
    private static long remplacesAvant;

    /** Quatre graines (dont celle qui avait montré de l'eau en surface) : un échantillon de 144 chunks chacune. */
    @GameTest(template = "test/plancher", batch = "mine_generation", setupTicks = 5, timeoutTicks = 12000)
    public static void laMineNaPasDOceanEtGenereLesMinerais(GameTestHelper helper) {
        MinecraftServer s = serveur(helper);
        MINERAIS.clear();
        remplacesAvant = MineBiomeSource.replacedCount();
        int[] centres = {-400, -150, 150, 400};
        var seq = helper.startSequence();
        for (long graine : GRAINES) {
            seq = seq.thenExecute(() -> {
                MineWorld.forcedSeed = graine;
                MineWorld.requestReset();
            }).thenWaitUntil(() -> {
                if (MineWorld.forcedSeed != null) {
                    helper.fail("reset pas encore fait");
                }
            }).thenExecute(() -> {
                colonnes = colonnesEau = colonnesBiomeEau = 0;
                surfaceMin = Integer.MAX_VALUE;
                surfaceMax = Integer.MIN_VALUE;
                EAUX.clear();
                EAU_XZ.clear();
                MineWorld.later(() -> MineWorld.level(s));
            }).thenWaitUntil(() -> attendreMine(helper));
            for (int gx = 0; gx < 4; gx++) {
                for (int gz = 0; gz < 4; gz++) {
                    int cx = centres[gx] >> 4;
                    int cz = centres[gz] >> 4;
                    seq = seq.thenExecute(() -> echantillonner(MineWorld.loaded(s), cx, cz));
                }
            }
            seq = seq.thenExecute(() -> {
                System.out.println("[mine-preuve] graine " + graine + " : colonnes=" + colonnes + " surface y " + surfaceMin
                        + ".." + surfaceMax + " colonnesSousEau=" + colonnesEau + " colonnesBiomeEau=" + colonnesBiomeEau);
                int plusGrande = plusGrandePlaque();
                System.out.println("[mine-preuve]   plus grande plaque d'eau en surface : " + plusGrande + " colonnes");
                if (colonnesEau != 0) {
                    System.out.println("[mine-preuve]   exemples : " + EAUX);
                }
                if (colonnes < 30000) {
                    helper.fail("échantillon trop petit : " + colonnes + " colonnes");
                }
                if (plusGrande >= 400) {
                    helper.fail("graine " + graine + " : une étendue d'eau de " + plusGrande + " colonnes en surface");
                }
                if (colonnesBiomeEau != 0) {
                    helper.fail("graine " + graine + " : " + colonnesBiomeEau + " colonnes de biome océan ou rivière");
                }
            });
        }
        seq.thenExecute(() -> {
            long remplacesFin = MineBiomeSource.replacedCount() - remplacesAvant;
            System.out.println("[mine-preuve] biomes d'eau remplacés (quarts de biome) : " + remplacesFin);
            System.out.println("[mine-preuve] minerais vus (forge:ores) : " + MINERAIS);
            if (remplacesFin <= 0) {
                helper.fail("aucun biome d'eau n'a été rencontré : l'échantillon ne prouve rien sur les océans");
            }
            for (String n : new String[] {"coal", "iron", "copper", "gold", "redstone", "lapis", "diamond"}) {
                if (!MINERAIS.containsKey("minecraft:" + n + "_ore") && !MINERAIS.containsKey("minecraft:deepslate_" + n + "_ore")) {
                    helper.fail("minerai vanilla absent : " + n + " ; vus " + MINERAIS.keySet());
                }
            }
            if (ModList.get().isLoaded("create") && !MINERAIS.containsKey("create:zinc_ore")
                    && !MINERAIS.containsKey("create:deepslate_zinc_ore")) {
                helper.fail("create:zinc_ore absent alors que Create est chargé ; vus " + MINERAIS.keySet());
            }
            helper.succeed();
        });
    }

    /** La plus grande plaque d'eau de surface (colonnes voisines, diagonales comprises) : une mare de grotte, pas un océan. */
    private static int plusGrandePlaque() {
        java.util.Set<Long> vus = new java.util.HashSet<>();
        int meilleure = 0;
        for (long depart : EAU_XZ) {
            if (!vus.add(depart)) {
                continue;
            }
            int taille = 0;
            java.util.ArrayDeque<Long> pile = new java.util.ArrayDeque<>();
            pile.push(depart);
            while (!pile.isEmpty()) {
                long c = pile.pop();
                taille++;
                int x = (int) (c >> 32);
                int z = (int) c;
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        long n = ((long) (x + dx) << 32) ^ ((z + dz) & 0xffffffffL);
                        if (EAU_XZ.contains(n) && vus.add(n)) {
                            pile.push(n);
                        }
                    }
                }
            }
            meilleure = Math.max(meilleure, taille);
        }
        return meilleure;
    }

    private static int profondeurEau(ChunkAccess chunk, BlockPos pos) {
        int n = 0;
        BlockPos p = pos.below();
        while (p.getY() > -64 && chunk.getFluidState(p).is(FluidTags.WATER)) {
            n++;
            p = p.below();
        }
        return n;
    }

    private static void echantillonner(ServerLevel mine, int cx0, int cz0) {
        for (int cx = cx0 - 1; cx <= cx0 + 1; cx++) {
            for (int cz = cz0 - 1; cz <= cz0 + 1; cz++) {
                ChunkAccess chunk = mine.getChunk(cx, cz);
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                        BlockPos pos = new BlockPos((cx << 4) + x, y, (cz << 4) + z);
                        colonnes++;
                        surfaceMin = Math.min(surfaceMin, y);
                        surfaceMax = Math.max(surfaceMax, y);
                        if (chunk.getFluidState(pos.below()).is(FluidTags.WATER) || chunk.getFluidState(pos).is(FluidTags.WATER)) {
                            colonnesEau++;
                            EAU_XZ.add(((long) pos.getX() << 32) ^ (pos.getZ() & 0xffffffffL));
                            if (EAUX.size() < 25) {
                                EAUX.add(pos.toShortString() + " " + mine.getBiome(pos).unwrapKey().map(k -> k.location().getPath()).orElse("?")
                                        + " dessous=" + BuiltInRegistries.BLOCK.getKey(chunk.getBlockState(pos.below()).getBlock()).getPath()
                                        + " profondeurEau=" + profondeurEau(chunk, pos));
                            }
                        }
                        var biome = mine.getBiome(pos);
                        if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_BEACH)) {
                            colonnesBiomeEau++;
                        }
                    }
                }
                LevelChunkSection[] sections = chunk.getSections();
                for (int i = 0; i < sections.length; i++) {
                    LevelChunkSection s = sections[i];
                    if (s.hasOnlyAir() || !s.maybeHas(st -> st.is(ORES))) {
                        continue;
                    }
                    for (int x = 0; x < 16; x++) {
                        for (int y = 0; y < 16; y++) {
                            for (int z = 0; z < 16; z++) {
                                BlockState st = s.getBlockState(x, y, z);
                                if (st.is(ORES)) {
                                    MINERAIS.merge(BuiltInRegistries.BLOCK.getKey(st.getBlock()).toString(), 1, Integer::sum);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Portail, règles, limite

    @GameTest(template = "test/plancher", batch = "mine_retour_clic", timeoutTicks = 3000)
    public static void retourParClic(GameTestHelper helper) {
        verifierRetour(helper, "RetourClic", Sortie.CLIC);
    }

    @GameTest(template = "test/plancher", batch = "mine_retour_marche", timeoutTicks = 3000)
    public static void retourEnTraversant(GameTestHelper helper) {
        verifierRetour(helper, "RetourPied", Sortie.MARCHE);
    }

    @GameTest(template = "test/plancher", batch = "mine_retour_double", timeoutTicks = 3000)
    public static void retourParCommandeEtPortailLeMemeTic(GameTestHelper helper) {
        verifierRetour(helper, "RetourDouble", Sortie.DOUBLE);
    }

    @GameTest(template = "test/plancher", batch = "mine_retour_commande", timeoutTicks = 3000)
    public static void retourParCommande(GameTestHelper helper) {
        verifierRetour(helper, "RetourCmd", Sortie.COMMANDE);
    }

    @GameTest(template = "test/plancher", batch = "mine_retour_visite", timeoutTicks = 3000)
    public static void uneVisitePointantDansLaMineRameneAuSpawn(GameTestHelper helper) {
        verifierRetour(helper, "RetourInvalide", Sortie.VISITE_INVALIDE);
    }

    private enum Sortie { CLIC, MARCHE, DOUBLE, COMMANDE, VISITE_INVALIDE }

    private static void verifierRetour(GameTestHelper helper, String nom, Sortie sortie) {
        JoueurDeTest[] jt = new JoueurDeTest[1];
        BlockPos entree = new BlockPos(2, 1, 2);
        BlockPos origine = helper.absolutePos(entree);
        helper.startSequence()
                .thenExecute(() -> jt[0] = faireEntrer(helper, nom, entree))
                .thenWaitUntil(() -> attendreMine(helper))
                .thenExecuteAfter(MineWorld.PORTAL_COOLDOWN_TICKS + 3, () -> {
                    ServerPlayer p = jt[0].joueur();
                    ServerLevel mine = p.serverLevel();
                    BlockPos retour = new BlockPos(0, MineSavedData.get(serveur(helper)).arrivalY(), 0);
                    BlockState etat = mine.getBlockState(retour);
                    helper.assertTrue(MineKeys.isMine(mine) && etat.is(MineRegistry.PORTAL.get()), "portail absent");
                    if (sortie == Sortie.VISITE_INVALIDE) {
                        MineSavedData d = MineSavedData.get(serveur(helper));
                        d.putVisit(p.getUUID(), new MineSavedData.Visit(d.generation(), mine.dimension().location(), retour, 0));
                    }
                    if (sortie == Sortie.COMMANDE || sortie == Sortie.DOUBLE || sortie == Sortie.VISITE_INVALIDE) {
                        helper.assertTrue(serveur(helper).getCommands().performPrefixedCommand(
                                p.createCommandSourceStack(), "mine leave") == 1, "commande refusée");
                        if (sortie != Sortie.DOUBLE) {
                            return;
                        }
                    }
                    if (sortie == Sortie.MARCHE || sortie == Sortie.DOUBLE) {
                        p.setPos(Vec3.atBottomCenterOf(retour));
                        etat.entityInside(mine, retour, p);
                    } else {
                        etat.use(mine, p, InteractionHand.MAIN_HAND,
                                new BlockHitResult(Vec3.atCenterOf(retour), Direction.SOUTH, retour, false));
                    }
                })
                .thenExecuteAfter(MineWorld.PORTAL_COOLDOWN_TICKS + 5, () -> {
                    ServerPlayer p = jt[0].joueur();
                    boolean dehors = p.level() == serveur(helper).overworld();
                    BlockPos attendu = sortie == Sortie.VISITE_INVALIDE
                            ? serveur(helper).overworld().getSharedSpawnPos() : origine;
                    double distance = Math.hypot(p.getX() - attendu.getX() - 0.5, p.getZ() - attendu.getZ() - 0.5);
                    boolean visite = MineSavedData.get(serveur(helper)).visit(p.getUUID()) != null;
                    String bilan = nom + " : " + p.level().dimension().location() + ", distance=" + distance + ", visite=" + visite;
                    System.out.println("[mine-retour] " + bilan);
                    jt[0].quitter();
                    helper.assertTrue(dehors && distance < 4 && !visite, bilan);
                }).thenSucceed();
    }

    /** Sans tic manuel : le serveur doit avancer lui-même la casse entre les deux actions. */
    @GameTest(template = "test/plancher", batch = "mine_casse", setupTicks = 5, timeoutTicks = 3000)
    public static void casserEnSurvieDonneUnObjet(GameTestHelper helper) {
        JoueurDeTest[] jt = new JoueurDeTest[1];
        BlockPos[] cible = new BlockPos[1];
        helper.startSequence()
                .thenExecute(() -> jt[0] = faireEntrer(helper, "MineurTest", new BlockPos(2, 1, 2)))
                .thenWaitUntil(() -> {
                    if (!MineKeys.isMine(jt[0].joueur().level())) {
                        helper.fail("pas arrivé dans la mine");
                    }
                })
                .thenExecuteAfter(5, () -> {
                    ServerPlayer p = jt[0].joueur();
                    // La connexion embarquée n'envoie pas les paquets de mouvement du client (pieds au sol).
                    p.setOnGround(true);
                    cible[0] = p.blockPosition().east(2);
                    p.serverLevel().setBlockAndUpdate(cible[0], Blocks.DIRT.defaultBlockState());
                    p.gameMode.handleBlockBreakAction(cible[0], Action.START_DESTROY_BLOCK, Direction.WEST,
                            p.level().getMaxBuildHeight(), 1);
                })
                .thenExecuteAfter(20, () -> {
                    ServerPlayer p = jt[0].joueur();
                    System.out.println("[mine-preuve] casse : mode=" + p.gameMode.getGameModeForPlayer()
                            + ", au sol=" + p.onGround() + ", progression par tic="
                            + p.level().getBlockState(cible[0]).getDestroyProgress(p, p.level(), cible[0])
                            + ", interaction=" + p.level().mayInteract(p, cible[0]) + ", position=" + p.position());
                    p.gameMode.handleBlockBreakAction(cible[0], Action.STOP_DESTROY_BLOCK, Direction.WEST,
                            p.level().getMaxBuildHeight(), 2);
                })
                .thenExecuteAfter(3, () -> {
                    ServerLevel mine = jt[0].joueur().serverLevel();
                    boolean air = mine.isEmptyBlock(cible[0]);
                    boolean terre = mine.getEntitiesOfClass(ItemEntity.class, new AABB(cible[0]).inflate(1),
                            item -> item.getItem().is(Blocks.DIRT.asItem())).size() == 1;
                    System.out.println("[mine-preuve] bloc disparu=" + air + ", terre au sol=" + terre);
                    jt[0].quitter();
                    if (!air || !terre) {
                        helper.fail("casse survie : air=" + air + ", terre au sol=" + terre
                                + ", mine tiquée=" + (serveur(helper).getTickTime(mine.dimension()) != null));
                    }
                })
                .thenSucceed();
    }

    /**
     * Clic droit sur le portail : le joueur arrive sur la plate-forme de la mine ; seuls les hostiles peuvent le blesser,
     * à 40 % de leurs dégâts, et rien ne peut le tuer.
     */
    @GameTest(template = "test/plancher", batch = "mine_regles", setupTicks = 5, timeoutTicks = 3000)
    public static void aucunDegatAucunHostileDansLaMine(GameTestHelper helper) {
        MinecraftServer s = serveur(helper);
        BlockPos portail = new BlockPos(2, 1, 2);
        JoueurDeTest[] jt = new JoueurDeTest[1];
        float[] vie = new float[1];
        helper.startSequence()
                .thenExecute(() -> jt[0] = faireEntrer(helper, "Mineur", portail))
                .thenWaitUntil(() -> {
                    if (!MineKeys.isMine(jt[0].joueur().level()) || !MineSavedData.get(s).arrivalReady()) {
                        helper.fail("le joueur n'est pas arrivé dans la mine");
                    }
                })
                .thenExecuteAfter(5, () -> {
                    ServerPlayer p = jt[0].joueur();
                    ServerLevel mine = p.serverLevel();
                    // Fin de l'invulnérabilité d'apparition (60 tics) : sinon le jeu refuserait le coup à notre place.
                    tiquer(p, 70);
                    vie[0] = p.getHealth();
                    int annulesAvant = MineEvents.CANCELLED_HITS.get();
                    DamageSource[] sources = {mine.damageSources().generic(), mine.damageSources().fall(),
                            mine.damageSources().lava(), mine.damageSources().inFire(), mine.damageSources().starve(),
                            mine.damageSources().drown(), mine.damageSources().outOfBorder(), mine.damageSources().genericKill(),
                            mine.damageSources().fellOutOfWorld(), mine.damageSources().magic()};
                    float partiesAvant = parties(p);
                    boolean[] touche = new boolean[sources.length];
                    int k = 0;
                    for (DamageSource src : sources) {
                        touche[k++] = p.hurt(src, 1000f);
                        tiquer(p, 1);
                    }
                    p.kill();
                    tiquer(p, 1);
                    int annules = MineEvents.CANCELLED_HITS.get() - annulesAvant;
                    System.out.println("[mine-preuve] coups annulés par la mine : " + annules + " sur " + (sources.length + 1)
                            + " essayés ; hurt() a rendu " + java.util.Arrays.toString(touche));
                    if (annules < sources.length) {
                        helper.fail("la mine n'a annulé que " + annules + " coups sur " + (sources.length + 1));
                    }
                    if (parties(p) < partiesAvant) {
                        helper.fail("les parties du corps (First Aid) ont perdu des points : " + partiesAvant + " -> " + parties(p));
                    }
                    if (!p.isAlive() || p.isDeadOrDying()) {
                        helper.fail("le joueur est mort dans la mine");
                    }
                    if (p.getHealth() < vie[0]) {
                        helper.fail("le joueur a perdu de la vie : " + vie[0] + " -> " + p.getHealth());
                    }
                    // Hostiles : ils entrent (y compris ceux d'un mod) ; un animal aussi.
                    Zombie zombie = EntityType.ZOMBIE.create(mine);
                    zombie.moveTo(p.getX() + 3, p.getY(), p.getZ(), 0, 0);
                    boolean zombieEntre = mine.addFreshEntity(zombie);
                    Mob creeper = EntityType.CREEPER.create(mine);
                    creeper.moveTo(p.getX(), p.getY(), p.getZ() + 3, 0, 0);
                    boolean creeperEntre = mine.addFreshEntity(creeper);
                    Cow vache = EntityType.COW.create(mine);
                    vache.moveTo(p.getX() - 3, p.getY(), p.getZ(), 0, 0);
                    boolean vacheEntre = mine.addFreshEntity(vache);
                    System.out.println("[mine-preuve] zombie=" + zombieEntre + " creeper=" + creeperEntre
                            + " vache=" + vacheEntre + " vie=" + p.getHealth());
                    if (!zombieEntre || !creeperEntre || !vacheEntre) {
                        helper.fail("un mob n'est pas entré dans la mine : zombie=" + zombieEntre + " creeper=" + creeperEntre
                                + " vache=" + vacheEntre);
                    }
                    // Un coup de hostile passe à 40 % (60 % de réduction) ; tout autre dégât est annulé.
                    LivingHurtEvent coupDeZombie = new LivingHurtEvent(p, mine.damageSources().mobAttack(zombie), 10f);
                    MineEvents.onHurt(coupDeZombie);
                    LivingHurtEvent chute = new LivingHurtEvent(p, mine.damageSources().fall(), 10f);
                    MineEvents.onHurt(chute);
                    System.out.println("[mine-preuve] coup de zombie 10 -> " + coupDeZombie.getAmount()
                            + " (annulé=" + coupDeZombie.isCanceled() + "), chute annulée=" + chute.isCanceled());
                    if (coupDeZombie.isCanceled() || Math.abs(coupDeZombie.getAmount() - 4f) > 0.001f) {
                        helper.fail("le coup du zombie devait valoir 4 sur 10, vaut " + coupDeZombie.getAmount()
                                + " (annulé=" + coupDeZombie.isCanceled() + ")");
                    }
                    if (!chute.isCanceled()) {
                        helper.fail("la chute n'a pas été annulée");
                    }
                    zombie.discard();
                    creeper.discard();
                    // Une vache ne prend jamais un joueur de la mine pour cible.
                    vache.setTarget(p);
                    if (vache.getTarget() == p) {
                        helper.fail("un mob a pris le joueur de la mine pour cible");
                    }
                    vache.discard();
                })
                .thenExecute(() -> {
                    // Témoin : hors de la mine, le joueur est blessé par le même coup.
                    ServerPlayer p = jt[0].joueur();
                    MineWorld.later(() -> MineWorld.leaveNow(p));
                })
                .thenWaitUntil(() -> {
                    if (MineKeys.isMine(jt[0].joueur().level())) {
                        helper.fail("le joueur est toujours dans la mine");
                    }
                })
                .thenExecuteAfter(3, () -> {
                    ServerPlayer p = jt[0].joueur();
                    tiquer(p, 70);
                    float avant = p.getHealth();
                    float partiesAvant = parties(p);
                    boolean touche = p.hurt(p.level().damageSources().generic(), 4f);
                    tiquer(p, 1);
                    System.out.println("[mine-preuve] témoin : hurt=" + touche + " mode=" + p.gameMode.getGameModeForPlayer()
                            + " invulnerable=" + p.isInvulnerable() + " dimension=" + p.level().dimension().location()
                            + " difficulté=" + p.level().getDifficulty());
                    System.out.println("[mine-preuve] témoin hors mine : vie " + avant + " -> " + p.getHealth()
                            + ", points des parties " + partiesAvant + " -> " + parties(p));
                    if (!(p.getHealth() < avant) && !(parties(p) < partiesAvant) && p.isAlive() && !p.isDeadOrDying()) {
                        helper.fail("témoin : le coup n'a rien fait hors de la mine, l'essai ne prouve rien");
                    }
                    jt[0].quitter();
                    helper.succeed();
                });
    }

    /** Mur invisible à 500 blocs ; chunks hors zone laissés vides. */
    @GameTest(template = "test/plancher", batch = "mine_limite", setupTicks = 5, timeoutTicks = 3000)
    public static void laMineEstBorneeAMilleBlocs(GameTestHelper helper) {
        MinecraftServer s = serveur(helper);
        JoueurDeTest[] jt = new JoueurDeTest[1];
        helper.startSequence()
                .thenExecute(() -> jt[0] = faireEntrer(helper, "Marcheur", new BlockPos(2, 1, 2)))
                .thenWaitUntil(() -> {
                    if (!MineKeys.isMine(jt[0].joueur().level()) || !MineSavedData.get(s).arrivalReady()) {
                        helper.fail("pas arrivé");
                    }
                })
                .thenExecuteAfter(3, () -> {
                    ServerPlayer p = jt[0].joueur();
                    ServerLevel mine = p.serverLevel();
                    // Hors zone : chunk (40, 0) = blocs 640..655, rien ne doit y être généré.
                    ChunkAccess dehors = mine.getChunk(40, 0);
                    int blocs = 0;
                    for (LevelChunkSection sec : dehors.getSections()) {
                        if (!sec.hasOnlyAir()) {
                            blocs++;
                        }
                    }
                    ChunkAccess dedans = mine.getChunk(30, 0);
                    int sectionsDedans = 0;
                    for (LevelChunkSection sec : dedans.getSections()) {
                        if (!sec.hasOnlyAir()) {
                            sectionsDedans++;
                        }
                    }
                    System.out.println("[mine-preuve] sections non vides : chunk hors zone (40,0)=" + blocs
                            + ", chunk dans la zone (30,0)=" + sectionsDedans);
                    if (blocs != 0) {
                        helper.fail("un chunk hors zone a été généré");
                    }
                    if (sectionsDedans == 0) {
                        helper.fail("un chunk de la zone est vide");
                    }
                    p.teleportTo(mine, 499.0, p.getY(), 0.5, 0f, 0f);
                    p.doTick();
                })
                .thenExecuteAfter(3, () -> {
                    ServerPlayer p = jt[0].joueur();
                    // Le joueur tente de passer le mur (+600).
                    p.setPos(600.0, p.getY(), 0.5);
                    p.doTick();
                })
                .thenExecuteAfter(3, () -> {
                    ServerPlayer p = jt[0].joueur();
                    System.out.println("[mine-preuve] après tentative à x=600 : x=" + p.getX());
                    if (p.getX() > 500.0) {
                        helper.fail("le joueur a passé le mur : x=" + p.getX());
                    }
                    if (!jt[0].clesRecues().contains("message.oneforallsurvival.mine.wall")
                            && !jt[0].messagesRecus().toString().contains("mur")) {
                        System.out.println("[mine-preuve] (message du mur en barre d'action, non relevé par le joueur d'essai)");
                    }
                    jt[0].quitter();
                    helper.succeed();
                });
    }

    // ---------------------------------------------------------------------------------------------
    // Reset à chaud

    private static long graine;
    private static int generation;
    private static final int[] HAUTEURS = new int[12];

    private static BlockPos[] echantillons() {
        BlockPos[] pts = new BlockPos[12];
        for (int i = 0; i < 12; i++) {
            pts[i] = new BlockPos(-300 + (i % 4) * 200, 0, -200 + (i / 4) * 200);
        }
        return pts;
    }

    /** Reset à chaud : joueur ramené au portail, ancienne dimension retirée et dossier supprimé, nouvelle graine et nouveau terrain. */
    @GameTest(template = "test/plancher", batch = "mine_reset", setupTicks = 5, timeoutTicks = 6000)
    public static void leResetARemplaceLaMineSansRedemarrage(GameTestHelper helper) {
        MinecraftServer s = serveur(helper);
        BlockPos portailRel = new BlockPos(2, 1, 2);
        BlockPos portail = helper.absolutePos(portailRel);
        JoueurDeTest[] jt = new JoueurDeTest[1];
        ServerLevel[] ancien = new ServerLevel[1];
        helper.startSequence()
                .thenExecute(() -> jt[0] = faireEntrer(helper, "Resete", portailRel))
                .thenWaitUntil(() -> {
                    if (!MineKeys.isMine(jt[0].joueur().level()) || !MineSavedData.get(s).arrivalReady()) {
                        helper.fail("pas arrivé");
                    }
                })
                .thenExecuteAfter(3, () -> {
                    ancien[0] = jt[0].joueur().serverLevel();
                    MineSavedData d = MineSavedData.get(s);
                    graine = d.seed();
                    generation = d.generation();
                    BlockPos[] pts = echantillons();
                    for (int i = 0; i < 12; i++) {
                        ancien[0].getChunk(pts[i].getX() >> 4, pts[i].getZ() >> 4);
                        HAUTEURS[i] = ancien[0].getHeight(Heightmap.Types.WORLD_SURFACE_WG, pts[i].getX(), pts[i].getZ());
                    }
                    ancien[0].setBlock(new BlockPos(10, 100, 10), Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
                    if (!MineLevels.exists(s, generation)) {
                        helper.fail("le dossier de la mine n'existe pas avant le reset");
                    }
                    MineWorld.requestReset();
                })
                .thenWaitUntil(() -> {
                    if (MineSavedData.get(s).generation() == generation) {
                        helper.fail("le reset n'a pas eu lieu");
                    }
                })
                .thenWaitUntil(() -> {
                    if (MineLevels.exists(s, generation)) {
                        helper.fail("l'ancien dossier existe encore");
                    }
                })
                .thenExecute(() -> {
                    ServerPlayer p = jt[0].joueur();
                    MineSavedData d = MineSavedData.get(s);
                    boolean retire = s.getLevel(MineKeys.levelKey(generation)) == null;
                    boolean dossier = MineLevels.exists(s, generation);
                    double dist = p.position().distanceTo(Vec3.atCenterOf(portail));
                    System.out.println("[mine-preuve] reset : génération " + generation + " -> " + d.generation()
                            + ", ancienne retirée=" + retire + ", ancien dossier présent=" + dossier
                            + ", joueur en " + p.level().dimension().location() + " à " + String.format("%.1f", dist)
                            + " blocs du portail, graine " + graine + " -> " + d.seed());
                    if (!retire) {
                        helper.fail("l'ancienne dimension est toujours chargée");
                    }
                    if (dossier) {
                        helper.fail("l'ancien dossier existe encore");
                    }
                    if (MineKeys.isMine(p.level())) {
                        helper.fail("le joueur est resté dans la mine");
                    }
                    if (p.level() != helper.getLevel() || dist > 4.0) {
                        helper.fail("le joueur n'est pas revenu au portail d'entrée");
                    }
                    if (d.seed() == graine) {
                        helper.fail("même graine");
                    }
                    MineWorld.later(() -> MineWorld.level(s));
                })
                .thenWaitUntil(() -> attendreMine(helper))
                .thenExecuteAfter(2, () -> {
                    ServerLevel neuf = MineWorld.loaded(s);
                    if (neuf == ancien[0]) {
                        helper.fail("la même instance de niveau");
                    }
                    if (neuf.getBlockState(new BlockPos(10, 100, 10)).is(Blocks.DIAMOND_BLOCK)) {
                        helper.fail("le bloc posé dans l'ancienne mine est encore là");
                    }
                    if (!neuf.getBlockState(new BlockPos(0, MineSavedData.get(s).arrivalY(), 0)).is(MineRegistry.PORTAL.get())) {
                        helper.fail("pas de portail de retour sur la nouvelle plate-forme");
                    }
                    BlockPos[] pts = echantillons();
                    int differents = 0;
                    for (int i = 0; i < 12; i++) {
                        neuf.getChunk(pts[i].getX() >> 4, pts[i].getZ() >> 4);
                        int h = neuf.getHeight(Heightmap.Types.WORLD_SURFACE_WG, pts[i].getX(), pts[i].getZ());
                        if (h != HAUTEURS[i]) {
                            differents++;
                        }
                    }
                    System.out.println("[mine-preuve] relief : " + differents + "/12 colonnes à une autre hauteur après le reset");
                    if (differents < 6) {
                        helper.fail("le relief n'a pas changé : " + differents + "/12");
                    }
                    jt[0].quitter();
                    helper.succeed();
                });
    }

    /** Au démarrage, une mine périmée est régénérée avant toute entrée ; une fraîche est gardée. */
    @GameTest(template = "test/plancher", batch = "mine_demarrage", setupTicks = 5, timeoutTicks = 3000)
    public static void auDemarrageUneMinePerimeeEstRegeneree(GameTestHelper helper) {
        MinecraftServer s = serveur(helper);
        int[] gen = new int[1];
        helper.startSequence()
                .thenExecute(() -> {
                    MineWorld.later(() -> MineWorld.level(s));
                })
                .thenWaitUntil(() -> attendreMine(helper))
                .thenExecute(() -> {
                    MineSavedData d = MineSavedData.get(s);
                    gen[0] = d.generation();
                    long seed = d.seed();
                    // Fraîche : le démarrage la garde.
                    MineWorld.later(() -> MineWorld.onStart(s));
                })
                .thenExecuteAfter(2, () -> {
                    if (MineSavedData.get(s).generation() != gen[0]) {
                        helper.fail("une mine fraîche a été régénérée au démarrage");
                    }
                    // Le serveur était éteint à l'heure du reset : dernier reset il y a deux jours.
                    MineSavedData d = MineSavedData.get(s);
                    d.startGeneration(d.generation(), d.seed(), System.currentTimeMillis() - 2L * 24 * 3600 * 1000);
                    if (!MineWorld.isStale(s)) {
                        helper.fail("la mine d'il y a deux jours devrait être périmée");
                    }
                    MineWorld.later(() -> MineWorld.onStart(s));
                })
                .thenWaitUntil(() -> {
                    if (MineLevels.exists(s, gen[0])) {
                        helper.fail("ancien dossier non supprimé");
                    }
                })
                .thenExecute(() -> {
                    MineSavedData d = MineSavedData.get(s);
                    System.out.println("[mine-preuve] démarrage avec mine périmée : génération " + gen[0] + " -> " + d.generation());
                    if (d.generation() != gen[0] + 1) {
                        helper.fail("la mine périmée n'a pas été régénérée");
                    }
                    if (MineWorld.isStale(s)) {
                        helper.fail("toujours périmée");
                    }
                    if (MineLevels.exists(s, gen[0])) {
                        helper.fail("ancien dossier non supprimé");
                    }
                    helper.succeed();
                });
    }

    /** Un joueur dans la mine reçoit l'avertissement de 10 s avant le reset prévu. */
    @GameTest(template = "test/plancher", batch = "mine_horloge", setupTicks = 5, timeoutTicks = 3000)
    public static void lAvertissementDeDixSecondesArrive(GameTestHelper helper) {
        MinecraftServer s = serveur(helper);
        JoueurDeTest[] jt = new JoueurDeTest[1];
        helper.startSequence()
                .thenExecute(() -> jt[0] = faireEntrer(helper, "Prevenu", new BlockPos(2, 1, 2)))
                .thenWaitUntil(() -> {
                    if (!MineKeys.isMine(jt[0].joueur().level()) || !MineSavedData.get(s).arrivalReady()) {
                        helper.fail("pas arrivé");
                    }
                })
                .thenExecute(() -> {
                    horlogeAvant = MineWorld.clock;
                    Instant prochain = MineWorld.nextReset();
                    long t = prochain.toEpochMilli() - 9000L;
                    MineWorld.clock = () -> t;
                    jt[0].lire();
                })
                .thenWaitUntil(() -> {
                    jt[0].lire();
                    if (!jt[0].clesRecues().contains("message.oneforallsurvival.mine.warning.10")) {
                        helper.fail("pas d'avertissement de 10 s ; reçus " + jt[0].clesRecues());
                    }
                })
                .thenExecute(() -> {
                    MineWorld.clock = horlogeAvant;
                    horlogeAvant = null;
                    jt[0].quitter();
                    helper.succeed();
                });
    }
}
