package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.medical.record.MedicalCopyItem;
import dev.oneforallsurvival.medical.record.RecordService;
import java.util.List;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Inscriptions du paquet du médecin : le bandage de fortune, données des objets de soin, réserve des soins médicaux,
 * soin ciblé, blessé au lieu de mort, à terre au lieu de mort par un joueur.
 */
public final class MedicalRegistry {

    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, OneForAllSurvival.MODID);

    /** Le bandage de fortune (38 bis), en piles de 16. */
    public static final RegistryObject<Item> MAKESHIFT_BANDAGE = ITEMS.register("makeshift_bandage",
            () -> new MakeshiftBandageItem(new Item.Properties()));

    /** Le plâtre médical (37), réservé au médecin : il lance la consolidation d'une fracture. */
    public static final RegistryObject<Item> MEDICAL_CAST = ITEMS.register("medical_cast",
            () -> new CastItem(new Item.Properties()));

    /** Le défibrillateur (39) : batterie de l'ingénieur, geste du médecin ; relève un joueur à terre en une seconde. */
    public static final RegistryObject<Item> DEFIBRILLATOR = ITEMS.register("defibrillator",
            () -> new DefibrillatorItem(new Item.Properties().stacksTo(1)));

    /** La copie d'un dossier médical, que le médecin remet au patient (49). */
    public static final RegistryObject<Item> MEDICAL_COPY = ITEMS.register("medical_copy",
            () -> new MedicalCopyItem(new Item.Properties().stacksTo(1)));

    /** Le constat d'une agression, établi par un médecin à la réquisition de la police (lot P4, 57). */
    public static final RegistryObject<Item> ASSAULT_REPORT = ITEMS.register("assault_report",
            () -> new dev.oneforallsurvival.medical.record.AssaultReportItem(new Item.Properties().stacksTo(1)));

    private static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, OneForAllSurvival.MODID);

    /** « Blessé » (38 A) : posé et retiré par le serveur selon le plancher. */
    public static final RegistryObject<MobEffect> WOUNDED = EFFECTS.register("wounded", WoundedEffect::new);

    /** « À terre » (38 B) : la vue de l'état persistant, posée et retirée par {@link DownedService}. */
    public static final RegistryObject<MobEffect> DOWNED = EFFECTS.register("downed", DownedEffect::new);

    /** « Convalescence » (45) : posée par {@link DownedService#revive} après tout relevage. */
    public static final RegistryObject<MobEffect> CONVALESCENT =
            EFFECTS.register("convalescent", ConvalescentEffect::new);

    /** « Saignement » et « Garrot » (36) : vues des blessures durables, posées et retirées par {@link WoundViews}. */
    public static final RegistryObject<MobEffect> BLEEDING = EFFECTS.register("bleeding", BleedingEffect::new);
    public static final RegistryObject<MobEffect> TOURNIQUET = EFFECTS.register("tourniquet", TourniquetEffect::new);

    /** « Fracture » (37) : vue des fractures connues du blessé. */
    public static final RegistryObject<MobEffect> FRACTURE = EFFECTS.register("fracture", FractureEffect::new);
    /** La gêne de minage d'un membre, porteur invisible ({@link LimbStrainEffect}). */
    public static final RegistryObject<MobEffect> LIMB_STRAIN =
            EFFECTS.register("limb_strain", LimbStrainEffect::new);

    /** « Infecté » (43) : vue d'au moins une infection ; « Mains propres » : donnée par un lavabo ou un distributeur. */
    public static final RegistryObject<MobEffect> INFECTED = EFFECTS.register("infected", InfectedEffect::new);
    public static final RegistryObject<MobEffect> CLEAN_HANDS =
            EFFECTS.register("clean_hands", CleanHandsEffect::new);

    /** « Antalgique » (34) : suspend les malus de First Aid et des fractures. */
    public static final RegistryObject<MobEffect> PAINKILLER = EFFECTS.register("painkiller", PainkillerEffect::new);

    private MedicalRegistry() {}

    /** Les objets que l'onglet créatif affiche, dans l'ordre. */
    public static List<RegistryObject<? extends Item>> tabItems() {
        return List.of(MAKESHIFT_BANDAGE, MEDICAL_CAST, DEFIBRILLATOR, MEDICAL_COPY, ASSAULT_REPORT);
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        EFFECTS.register(modEventBus);
        IEventBus forge = MinecraftForge.EVENT_BUS;
        forge.addListener(CareItems::onAddReloadListener);
        forge.addListener(CareItems::onTagsUpdated);
        forge.addListener(CareItems::onDatapackSync);
        forge.addListener(CareGate::onRightClickItem);
        forge.addListener(CareGate::onEntityInteract);
        forge.addListener(CareGate::onAttackEntity);
        forge.addListener(CareGate::onLoggedOut);
        // Lot M3, tâche 5 : le groupe sanguin n'existe pas. LOW : après la réserve du médecin ; LOWEST : après Hospitals.
        forge.addListener(EventPriority.LOW, BloodNeutral::onRightClickItem);
        forge.addListener(EventPriority.LOW, BloodNeutral::onAttackEntity);
        forge.addListener(EventPriority.LOWEST, BloodNeutral::onLoggedIn);
        forge.addListener(EventPriority.LOWEST, BloodNeutral::onClone);
        forge.addListener(EventPriority.LOWEST, BloodNeutral::onRespawn);
        forge.addListener(EventPriority.LOWEST, BloodNeutral::onChangedDimension);
        forge.addListener(BloodNeutral::onCommand);
        modEventBus.addListener(BloodNeutral::onAddPackFinders);
        forge.addListener(TreatmentService::onServerTick);
        // Après tout autre écouteur : un coup annulé ailleurs n'interrompt pas le soin.
        forge.addListener(EventPriority.LOWEST, TreatmentService::onLivingAttack);
        forge.addListener(TreatmentService::onLoggedOut);
        // Un joueur met à terre ; il doit voir le dégât avant le plancher du monde, qui ne traite que le monde.
        forge.addListener(EventPriority.LOWEST, DownedService::onFirstAidDamage);
        // Après tout autre écouteur : le plancher voit le dégât tel que les autres mods l'ont laissé.
        forge.addListener(EventPriority.LOWEST, WoundEvents::onFirstAidDamage);
        // Après le plancher (même priorité, inscrit ensuite) : le saignement lit ce que le coup a vraiment retiré.
        forge.addListener(EventPriority.LOWEST, BleedingService::onFirstAidDamage);
        forge.addListener(EventPriority.LOWEST, FractureService::onFirstAidDamage);
        forge.addListener(EventPriority.LOWEST, LastBlow::onFirstAidDamage);
        forge.addListener(FractureMalus::onAddReloadListener);
        forge.addListener(WoundViews::onBreakSpeed);
        forge.addListener(HandWashing::onRightClickBlock);
        forge.addListener(PillFamilies::onAddReloadListener);
        forge.addListener(PillFamilies::onDatapackSync);
        forge.addListener(PillService::onUseItemFinish);
        forge.addListener(PillService::onUseItemTick);
        forge.addListener(PillService::onApplicable);
        forge.addListener(WoundEvents::onServerTick);
        forge.addListener(WoundEvents::onLoggedIn);
        forge.addListener(WoundedSprint::onPlayerTick);
        forge.addListener(WoundsService::onServerTick);
        // La guérison passive : régénération lente et effets d'une nuit dormie.
        forge.addListener(NaturalHealing::onServerTick);
        forge.addListener(EventPriority.LOWEST, NaturalHealing::onFirstAidDamage);
        forge.addListener(NaturalHealing::onSleepFinished);
        forge.addListener(WoundsService::onLoggedIn);
        forge.addListener(WoundsService::onChangedDimension);
        forge.addListener(WoundsService::onClone);
        forge.addListener(EventPriority.LOWEST, WoundsService::onLivingDeath);
        forge.addListener(DownedService::onServerTick);
        forge.addListener(DownedService::onLoggedIn);
        forge.addListener(DownedService::onLivingDeath);
        forge.addListener(DownedService::onChangeTarget);
        forge.addListener(DownedService::onLivingAttack);
        forge.addListener(DownedService::onRightClickItem);
        forge.addListener(DownedService::onRightClickBlock);
        forge.addListener(DownedService::onEntityInteract);
        forge.addListener(DownedService::onEntityInteractSpecific);
        forge.addListener(DownedService::onLeftClickBlock);
        forge.addListener(DownedService::onAttackEntity);
        forge.addListener(DownedService::onBlockBreak);
        forge.addListener(DownedService::onBlockPlace);
        forge.addListener(DownedService::onUseItemStart);
        forge.addListener(DownedService::onBreakSpeed);
        forge.addListener(DownedService::onLoggedOut);
        // Un monstre qui arrive dans le monde apprend à fuir un joueur à terre.
        forge.addListener(FleeDownedPlayerGoal::onEntityJoin);
        forge.addListener(DoctorAlerts::onServerTick);
        forge.addListener(DoctorAlerts::onLoggedIn);
        forge.addListener(DoctorAlerts::onLoggedOut);
        forge.addListener(DoctorAlerts::onChangedDimension);
        forge.addListener(StethoscopeService::onEntityInteract);
        forge.addListener(StethoscopeService::onRightClickItem);
        forge.addListener(StethoscopeService::onLoggedOut);
        forge.addListener(RecordService::onEntityInteract);
        forge.addListener(RecordService::onRightClickItem);
        forge.addListener(RecordService::onLoggedOut);
        forge.addListener(BrewingGate::onContainerOpen);
        // Après tout autre écouteur : les échanges ajoutés par Hospitals sont déjà là.
        forge.addListener(EventPriority.LOWEST, PharmacyCleanup::onVillagerTrades);
        forge.addListener(MedicalCommands::onRegisterCommands);
        forge.addListener(EventPriority.HIGHEST, MedicalEffects::onEffectRemove);
    }
}
