package dev.oneforallsurvival.phone.client.facetime;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.authlib.properties.Property;
import dev.oneforallsurvival.client.web.WebScreen.Rect;
import dev.oneforallsurvival.phone.call.PhoneFaceTimePacket;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * Dessine le personnage de l'autre bout, et sa propre vignette (lot T4, tâche 9), dans un rectangle d'interface, avec
 * ciseaux, par-dessus la page ou le repli : le jeu dessine, jamais une image reçue. Le modèle est celui du jeu (large
 * ou fin selon la skin, armure comprise) sur un personnage factice jamais ajouté au monde ; la tête suit la pose
 * lissée de {@link FaceTimeView}. Un anneau vert pulse quand sa voix passe. Fil du rendu seulement.
 */
public final class FaceTimeRenderer {

    private static final int BACKGROUND_TOP = 0xFF1F2733;
    private static final int BACKGROUND_BOTTOM = 0xFF10141C;
    private static final int RING = 0x34C759;
    private static final int RING_THICKNESS = 3;

    /** Le personnage factice : sa skin et son modèle sont ceux qu'on lui donne. */
    private static final class Actor extends RemotePlayer {
        private ResourceLocation skin;
        private boolean slim;

        Actor(ClientLevel level, GameProfile profile, ResourceLocation skin, boolean slim) {
            super(level, profile);
            this.skin = skin;
            this.slim = slim;
        }

        @Override
        public ResourceLocation getSkinTextureLocation() {
            return skin;
        }

        @Override
        public String getModelName() {
            return slim ? "slim" : "default";
        }

        @Override
        public boolean isSkinLoaded() {
            return true;
        }

        /** Pas de nom au-dessus de la tête (le jeu ne le dessine qu'à qui peut voir le joueur). */
        @Override
        public boolean isInvisibleTo(Player player) {
            return true;
        }
    }

    @Nullable private static Actor actor;
    @Nullable private static ClientLevel actorLevel;
    private static String actorName = "";
    /** La skin téléchargée du profil reçu, ou nulle tant qu'elle n'est pas prête. */
    @Nullable private static volatile ResourceLocation profileSkin;
    private static volatile boolean profileSlim;
    private static String requestedFor = "";

    private FaceTimeRenderer() {}

    /** Oublie le personnage et la skin demandée (déconnexion, fin d'appel). */
    public static void forget() {
        actor = null;
        actorLevel = null;
        actorName = "";
        profileSkin = null;
        profileSlim = false;
        requestedFor = "";
    }

    /** Le personnage de l'autre bout dans {@code r}, tête et voix de {@code view}. */
    public static void drawOther(GuiGraphics g, Rect r, FaceTimeView view) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || r.width() < 8 || r.height() < 8) {
            return;
        }
        // L'autre bout montre le monde autour de lui (« Caméra : voir le monde ») : son image remplace l'avatar.
        dev.oneforallsurvival.phone.photo.client.PhotoTexture world = FaceTimeClient.worldFrame();
        if (world != null) {
            g.enableScissor(r.x(), r.y(), r.x() + r.width(), r.y() + r.height());
            g.fill(r.x(), r.y(), r.x() + r.width(), r.y() + r.height(), BACKGROUND_BOTTOM);
            world.drawCover(g, r.x(), r.y(), r.width(), r.height());
            g.disableScissor();
            return;
        }
        FaceTimeView.Sample s = view.sample(Util.getMillis());
        Actor a = actorFor(mc, view);
        g.enableScissor(r.x(), r.y(), r.x() + r.width(), r.y() + r.height());
        g.fillGradient(r.x(), r.y(), r.x() + r.width(), r.y() + r.height(), BACKGROUND_TOP, BACKGROUND_BOTTOM);
        // Buste : la tête en haut, les épaules en bas, les jambes hors du cadre (vue de téléphone).
        int scale = bustScale(r);
        int feet = r.y() + Math.round(scale * (1.8f + 0.12f));
        InventoryScreen.renderEntityInInventoryFollowsAngle(g, r.x() + r.width() / 2, feet, scale,
                Mth.clamp(s.yaw() / 20f, -4f, 4f), Mth.clamp(-s.pitch() / 20f, -4f, 4f), a);
        if (s.talking()) {
            ring(g, r);
        }
        g.disableScissor();
    }

    /** Sa propre vignette : le joueur local, la tête comme il la tient. */
    public static void drawSelf(GuiGraphics g, Rect r) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || r.width() < 8 || r.height() < 8) {
            return;
        }
        float yaw = Mth.wrapDegrees(mc.player.yHeadRot - mc.player.yBodyRot);
        g.enableScissor(r.x(), r.y(), r.x() + r.width(), r.y() + r.height());
        g.fillGradient(r.x(), r.y(), r.x() + r.width(), r.y() + r.height(), BACKGROUND_TOP, BACKGROUND_BOTTOM);
        int scale = bustScale(r);
        int feet = r.y() + Math.round(scale * (1.8f + 0.12f));
        InventoryScreen.renderEntityInInventoryFollowsAngle(g, r.x() + r.width() / 2, feet, scale,
                Mth.clamp(yaw / 20f, -4f, 4f), Mth.clamp(-mc.player.getXRot() / 20f, -4f, 4f), mc.player);
        g.disableScissor();
        // Un liseré clair : la vignette se distingue du fond.
        border(g, r, 0xFFFFFFFF, 1);
    }

    /** L'échelle (pixels d'interface par bloc) qui montre environ un bloc et quart de haut, de la tête à la poitrine, dans {@code r}. */
    static int bustScale(Rect r) {
        float byHeight = r.height() / 1.25f;
        float byWidth = r.width() / 1.05f;
        return Math.max(4, Math.round(Math.min(byHeight, byWidth)));
    }

    private static void ring(GuiGraphics g, Rect r) {
        double pulse = 0.65 + 0.35 * Math.sin(Util.getMillis() / 120.0);
        int alpha = (int) Math.round(255 * pulse);
        border(g, r, (alpha << 24) | RING, RING_THICKNESS);
    }

    private static void border(GuiGraphics g, Rect r, int color, int t) {
        int x0 = r.x();
        int y0 = r.y();
        int x1 = r.x() + r.width();
        int y1 = r.y() + r.height();
        g.fill(x0, y0, x1, y0 + t, color);
        g.fill(x0, y1 - t, x1, y1, color);
        g.fill(x0, y0 + t, x0 + t, y1 - t, color);
        g.fill(x1 - t, y0 + t, x1, y1 - t, color);
    }

    /** Le personnage factice de cet appel, avec la skin que {@link FaceTimeSkins} choisit. */
    private static Actor actorFor(Minecraft mc, FaceTimeView view) {
        String name = view.name();
        UUID id = UUIDUtil.createOfflinePlayerUUID(name.isEmpty() ? "?" : name);
        var info = name.isEmpty() || mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(name);
        if (!name.equals(requestedFor)) {
            requestedFor = name;
            profileSkin = null;
            profileSlim = false;
            if (view.profiled() && !view.textures().isEmpty()) {
                GameProfile profile = new GameProfile(id, name);
                for (PhoneFaceTimePacket.Property p : view.textures()) {
                    profile.getProperties().put(p.name(), new Property(p.name(), p.value(), p.signature()));
                }
                String asked = name;
                mc.getSkinManager().registerSkins(profile, (type, location, texture) -> {
                    if (type == MinecraftProfileTexture.Type.SKIN && asked.equals(requestedFor)) {
                        profileSlim = "slim".equals(texture.getMetadata("model"));
                        profileSkin = location;
                    }
                }, true);
            }
        }
        FaceTimeSkins.Source source = FaceTimeSkins.choose(info != null, profileSkin != null);
        ResourceLocation skin;
        boolean slim;
        switch (source) {
            case FOLLOWED -> {
                skin = info.getSkinLocation();
                slim = "slim".equals(info.getModelName());
            }
            case PROFILE -> {
                skin = profileSkin;
                slim = profileSlim;
            }
            default -> {
                skin = DefaultPlayerSkin.getDefaultSkin(id);
                slim = "slim".equals(DefaultPlayerSkin.getSkinModelName(id));
            }
        }
        if (actor == null || actorLevel != mc.level || !actorName.equals(name)) {
            actor = new Actor(mc.level, new GameProfile(id, name.isEmpty() ? "?" : name), skin, slim);
            actorLevel = mc.level;
            actorName = name;
        }
        actor.skin = skin;
        actor.slim = slim;
        return actor;
    }
}
