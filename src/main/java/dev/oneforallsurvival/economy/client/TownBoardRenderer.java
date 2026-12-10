package dev.oneforallsurvival.economy.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.annotation.Nullable;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.oneforallsurvival.economy.town.TownBoardBlock;
import dev.oneforallsurvival.economy.town.TownBoardBlockEntity;
import dev.oneforallsurvival.economy.town.TownFinances;
import dev.oneforallsurvival.economy.town.TownFinances.Parts;
import dev.oneforallsurvival.economy.town.TownFinances.Snapshot;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;

/**
 * Le texte du tableau de la mairie (3 x 2 blocs), dessiné depuis sa partie maîtresse (le bas du milieu) sur tout le
 * parchemin de la face avant. Face « Trésor » : « Trésor de la ville », « Solde : … », « Salaires dus : N (…) » ou
 * « Aucun salaire dû ». Face « Annonce » : le titre et le texte de la dernière annonce de la mairie, puis « Clic droit
 * pour lire ». Les deux alternent toutes les {@value #FACE_MILLIS} millisecondes à l'horloge du client ; sans annonce,
 * la face « Trésor » reste seule. Tout vient de {@link TownFinancesCache} (« … » tant que rien n'est reçu) ;
 * {@link TownBoardLayout} range les lignes. La mise en page est gardée tant que rien de ce qu'elle montre ne change.
 * Dessiné dans les {@value #RANGE} blocs seulement.
 */
public final class TownBoardRenderer implements BlockEntityRenderer<TownBoardBlockEntity> {

    /** Distance de rendu, en blocs. */
    static final int RANGE = 24;

    /** Durée d'une face, en millisecondes. */
    public static final long FACE_MILLIS = 10_000L;

    /** Pixels de texte par bloc : un caractère de 8 px mesure 0,125 bloc. */
    private static final float PIXELS_PER_BLOCK = 64.0F;
    /** Le haut du panneau (30/16 au-dessus du bas de la maîtresse) par rapport au centre de la maîtresse. */
    private static final float TOP_FROM_CENTER = 30.0F / 16.0F - 0.5F;
    /** L'avance de la face (z = 6/16 dans le modèle tourné vers le nord) sur le centre du bloc. */
    private static final float FACE_FROM_CENTER = 0.5F - 6.0F / 16.0F;
    /** Un souffle devant la face, pour ne pas se confondre avec elle. */
    private static final float EPSILON = 0.004F;
    /** Le haut de la zone de texte sous le haut du panneau : 2 px de cadre (8 px de texte) et une marge de 2. */
    private static final float TEXT_TOP = 10.0F;

    private static final int TITLE_COLOR = 0x2B1B0E;
    private static final int BALANCE_COLOR = 0x1E5A1E;
    private static final int OWED_COLOR = 0x8B1A1A;
    private static final int NONE_COLOR = 0x1E5A1E;
    private static final int ANNOUNCEMENT_TITLE_COLOR = 0x7A1F0E;
    private static final int ANNOUNCEMENT_TEXT_COLOR = 0x2B1B0E;
    private static final int FOOTER_COLOR = 0x142E66;

    private final Font font;

    /** La dernière mise en page et ce dont elle dépend (tous les tableaux montrent les mêmes comptes). */
    private Object cachedKey;
    private TownBoardLayout.Result cached;

    public TownBoardRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.getFont();
    }

    @Override
    public int getViewDistance() {
        return RANGE;
    }

    @Override
    public void render(TownBoardBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
            int overlay) {
        if (be.getLevel() == null || !(be.getBlockState().getBlock() instanceof TownBoardBlock)) {
            return;
        }
        Direction facing = be.getBlockState().getValue(TownBoardBlock.FACING);
        Snapshot snapshot = TownFinancesCache.get();
        boolean announcement = snapshot != null && snapshot.hasAnnouncement() && announcementFace(Util.getMillis());
        TownBoardLayout.Result layout = layout(snapshot, announcement);
        pose.pushPose();
        pose.translate(0.5D, 0.5D, 0.5D);
        // Le texte regarde vers +z : le bloc est tourné pour que sa face avant y soit.
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.translate(0.0D, TOP_FROM_CENTER, FACE_FROM_CENTER + EPSILON);
        float scale = 1.0F / PIXELS_PER_BLOCK;
        pose.scale(scale, -scale, scale);
        // Le bloc de lignes est centré dans la zone de texte, chaque ligne sur l'axe du tableau (celui de la maîtresse).
        float top = TEXT_TOP + (TownBoardLayout.HEIGHT - layout.height()) / 2.0F;
        for (int i = 0; i < layout.lines().size(); i++) {
            TownBoardLayout.Line line = layout.lines().get(i);
            line(pose, buffers, light, line.text(), top + i * TownBoardLayout.LINE_HEIGHT * layout.scale(), layout.scale(),
                    line.color());
        }
        pose.popPose();
    }

    /** Vrai pendant les fenêtres de la face « Annonce » : une sur deux, de {@value #FACE_MILLIS} millisecondes. */
    public static boolean announcementFace(long millis) {
        return Math.floorMod(Math.floorDiv(millis, FACE_MILLIS), 2L) == 1L;
    }

    private TownBoardLayout.Result layout(@Nullable Snapshot snapshot, boolean announcement) {
        Object key = List.of(Objects.requireNonNullElse((Object) snapshot, "rien"), announcement,
                Minecraft.getInstance().getLanguageManager().getSelected());
        if (cached != null && key.equals(cachedKey)) {
            return cached;
        }
        cached = announcement
                ? TownBoardLayout.announcement(snapshot.announcementTitle(), snapshot.announcementText(),
                        Component.translatable(TownFinances.KEY + "read_more").getString(), ANNOUNCEMENT_TITLE_COLOR,
                        ANNOUNCEMENT_TEXT_COLOR, FOOTER_COLOR, font::width)
                : treasury(snapshot);
        cachedKey = key;
        return cached;
    }

    private TownBoardLayout.Result treasury(@Nullable Snapshot snapshot) {
        boolean owed = snapshot != null && snapshot.owedCount() > 0;
        Parts balance = TownFinances.balanceParts(snapshot);
        Parts due = TownFinances.owedParts(snapshot);
        List<TownBoardLayout.Section> sections = new ArrayList<>();
        sections.add(new TownBoardLayout.Section(TownFinances.titleLine(), List.of(), TITLE_COLOR, true, false));
        sections.add(new TownBoardLayout.Section(balance.head(), balance.amount(), BALANCE_COLOR, false, false));
        sections.add(new TownBoardLayout.Section(due.head(), due.amount(), owed ? OWED_COLOR : NONE_COLOR, false, true));
        return TownBoardLayout.layout(sections, font::width);
    }

    /** Une ligne centrée, à l'échelle choisie par la mise en page. */
    private void line(PoseStack pose, MultiBufferSource buffers, int light, Component text, float top, float shrink,
            int color) {
        int width = font.width(text);
        pose.pushPose();
        pose.translate(-width * shrink / 2.0F, top, 0.0F);
        pose.scale(shrink, shrink, 1.0F);
        Matrix4f matrix = pose.last().pose();
        font.drawInBatch(text, 0.0F, 0.0F, color, false, matrix, buffers, Font.DisplayMode.NORMAL, 0, light);
        pose.popPose();
    }
}
