package dev.oneforallsurvival.smoking.hookah;

/**
 * Le contenu d'une chicha : du tabac à chicha, puis un charbon de bois. Les deux en place, elle est chargée et donne ses
 * bouffées ; à la dernière, le foyer s'éteint et elle est vide. Pur, sans Minecraft : éprouvé en JUnit.
 *
 * @param tobacco doses de tabac posées
 * @param charcoal un charbon de bois est posé
 * @param puffs bouffées restantes de la charge allumée, {@code 0} tant qu'elle ne l'est pas
 */
public record HookahCharge(int tobacco, boolean charcoal, int puffs) {

    public static final HookahCharge EMPTY = new HookahCharge(0, false, 0);

    /** Ce qui vient d'un objet ou du disque, ramené dans les bornes du modèle de chicha. */
    public static HookahCharge read(HookahKind kind, int tobacco, boolean charcoal, int puffs) {
        int doses = Math.max(0, Math.min(kind.tobacco(), tobacco));
        boolean full = doses == kind.tobacco() && charcoal;
        int left = full ? Math.max(0, Math.min(kind.puffs(), puffs)) : 0;
        if (full && left == 0) {
            return EMPTY;
        }
        return new HookahCharge(doses, charcoal && doses == kind.tobacco(), left);
    }

    public boolean lit() {
        return puffs > 0;
    }

    public boolean empty() {
        return tobacco == 0 && !charcoal;
    }

    public boolean wantsTobacco(HookahKind kind) {
        return tobacco < kind.tobacco();
    }

    public boolean wantsCharcoal(HookahKind kind) {
        return !wantsTobacco(kind) && !charcoal;
    }

    public HookahCharge addTobacco(HookahKind kind) {
        return wantsTobacco(kind) ? new HookahCharge(tobacco + 1, charcoal, 0) : this;
    }

    public HookahCharge addCharcoal(HookahKind kind) {
        return wantsCharcoal(kind) ? new HookahCharge(tobacco, true, kind.puffs()) : this;
    }

    public HookahCharge smoke() {
        if (!lit()) {
            return this;
        }
        return puffs == 1 ? EMPTY : new HookahCharge(tobacco, charcoal, puffs - 1);
    }

    /** Tant qu'aucune bouffée n'a été prise, la chicha rend ce qu'elle contient. */
    public boolean returnable(HookahKind kind) {
        return !empty() && (puffs == 0 || puffs == kind.puffs());
    }
}
