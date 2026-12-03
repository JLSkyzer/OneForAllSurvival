package dev.oneforallsurvival.dev;

import com.mojang.blaze3d.platform.NativeImage;
import dev.oneforallsurvival.client.title.LostIslandTitleScreen;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Sonde du lot T5 (tache 0, fait F8), cote client, developpement seulement, jamais empaquetee : dessine, avec la police
 * de Minecraft que le repli du telephone utilise ({@code GuiGraphics.drawString(font, ...)}), une ligne par famille de
 * caracteres qu'un joueur peut taper dans la page, releve par code ceux que la police ne sait pas dessiner (glyphe
 * « manquant »), capture l'ecran puis ferme le client. Active par {@code -Doneforallsurvival.sondeT5=repli}
 * (Gradle {@code -PsondeT5=repli}) ; l'image est ecrite dans {@code <dossier du jeu>/sonde-t5/repli.png}.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class SondeT5 {
    private static final Logger LOG = LogManager.getLogger("oneforallsurvival-sonde-t5-client");
    private static final boolean ACTIF = "repli".equals(System.getProperty("oneforallsurvival.sondeT5", ""));
    private static final long DEBUT_NS = System.nanoTime();

    private static boolean ouvert;
    private static boolean termine;
    private static int images;
    private static long t0;

    private SondeT5() {}

    private static String s(int... pointsDeCode) {
        StringBuilder b = new StringBuilder();
        for (int cp : pointsDeCode) {
            b.appendCodePoint(cp);
        }
        return b.toString();
    }

    /** Les familles, dans l'ordre d'affichage : libelle -> texte. */
    private static Map<String, String> familles() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("ASCII (pseudos, canaux)", "Abc XYZ 0123456789 _.-");
        m.put("Accents francais", "é è ê ë à â ù û î ï ô ç œ æ É À Ç Œ ÿ ñ ß");
        m.put("Guillemets", s(0xAB, 0x20, 'b', 'o', 'n', 0x20, 0xBB, 0x20, 0x2039, 'a', 0x203A, 0x20, 0x201C, 'b', 0x201D, 0x20, 0x2018, 'c', 0x2019, 0x20, 0x201E));
        m.put("Ponctuation et signes", s(0x2026, 0x20, 0x2013, 0x20, 0x2014, 0x20, 0xB7, 0x20, 0x2022, 0x20, 0xB0, 0x20, 0x20AC, 0x20, 0xA3, 0x20, 0xA9, 0x20, 0x2122, 0x20, 0x2116, 0x20, 0xB1, 0x20, 0xD7, 0x20, 0xBD, 0x20, 0xBF, 0x20, 0xA1));
        m.put("Espaces speciaux", "a" + s(0xA0) + "b a" + s(0x202F) + "b a" + s(0x2009) + "b a" + s(0x200B) + "b a" + s(0x3000) + "b");
        m.put("Symboles BMP courants", s(0x2665, 0x20, 0x2764, 0x20, 0x2605, 0x20, 0x2606, 0x20, 0x2713, 0x20, 0x2714, 0x20, 0x2705, 0x20, 0x2600, 0x20, 0x263A, 0x20, 0x266A, 0x20, 0x2192, 0x20, 0x2728, 0x20, 0x2B50, 0x20, 0x26A1));
        m.put("Emojis hors BMP", s(0x1F600, 0x20, 0x1F602, 0x20, 0x1F60D, 0x20, 0x1F44D, 0x20, 0x1F525, 0x20, 0x1F389, 0x20, 0x1F622, 0x20, 0x1F64F, 0x20, 0x1F914));
        m.put("Coeur emoji (U+2764 U+FE0F)", s(0x2764, 0xFE0F) + " " + s(0x2764, 0xFE0F, 0x20, 'o', 'k'));
        m.put("Emojis composes", s(0x1F468, 0x200D, 0x1F469, 0x200D, 0x1F467) + " " + s(0x1F44D, 0x1F3FD) + " " + s(0x1F1EB, 0x1F1F7));
        m.put("Cyrillique et grec", s(0x41F, 0x440, 0x438, 0x432, 0x435, 0x442, 0x20, 0x3B1, 0x3B2, 0x3B3, 0x20, 0x3A9, 0x3A3));
        m.put("CJK, kana, hangul", s(0x65E5, 0x672C, 0x8A9E, 0x20, 0x3072, 0x3089, 0x304C, 0x306A, 0x20, 0x30AB, 0x30BF, 0x20, 0xD55C, 0xAD6D));
        m.put("Arabe et hebreu", s(0x645, 0x631, 0x62D, 0x628, 0x627, 0x20, 0x5E9, 0x5DC, 0x5D5, 0x5DD));
        m.put("Diacritiques combinants", "e" + s(0x301) + " a" + s(0x300) + " n" + s(0x303) + " o" + s(0x302));
        m.put("Controle de direction (RLO)", "a" + s(0x202E) + "bc" + s(0x202C) + "d");
        return m;
    }

    private static boolean manquant(Font font, int cp) throws ReflectiveOperationException {
        Field f = Font.class.getDeclaredField("fonts");
        f.setAccessible(true);
        @SuppressWarnings("unchecked")
        Function<ResourceLocation, Object> fonts = (Function<ResourceLocation, Object>) f.get(font);
        Object jeu = fonts.apply(Style.DEFAULT_FONT);
        Method m = jeu.getClass().getMethod("getGlyphInfo", int.class, boolean.class);
        Object info = m.invoke(jeu, cp, false);
        return "MISSING".equals(String.valueOf(info));
    }

    private static final class EcranSonde extends Screen {
        private final Map<String, String> familles = familles();
        private final List<String> manquants = new ArrayList<>();

        EcranSonde() {
            super(Component.literal("sonde T5"));
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float partial) {
            renderBackground(g);
            int y = 4;
            g.drawString(font, "Sonde T5 F8 : police du repli (GuiGraphics.drawString), echelle d'interface "
                    + (int) minecraft.getWindow().getGuiScale(), 4, y, 0xFFFFFF00, false);
            y += 12;
            for (Map.Entry<String, String> e : familles.entrySet()) {
                g.drawString(font, e.getKey(), 4, y, 0xFF9AA0A6, false);
                g.drawString(font, e.getValue(), 150, y, 0xFFFFFFFF, false);
                y += 14;
            }
        }

        /** Relevé par code, a faire une fois ; ecrit au journal. */
        void releve() {
            for (Map.Entry<String, String> e : familles.entrySet()) {
                List<String> manque = new ArrayList<>();
                int[] cps = e.getValue().codePoints().toArray();
                for (int cp : cps) {
                    try {
                        if (manquant(font, cp)) {
                            manque.add(String.format(Locale.ROOT, "U+%04X", cp));
                        }
                    } catch (ReflectiveOperationException ex) {
                        manque.add("?(" + ex + ")");
                    }
                }
                String ligne = String.format(Locale.ROOT, "famille \"%s\" : %d points de code, largeur %d px, glyphes manquants %s",
                        e.getKey(), cps.length, font.width(e.getValue()), manque.isEmpty() ? "aucun" : manque);
                manquants.add(ligne);
                LOG.info("[sonde-t5] {}", ligne);
            }
        }
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (!ACTIF || termine) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        double s = (System.nanoTime() - DEBUT_NS) / 1e9;
        if (event.phase == TickEvent.Phase.START) {
            if (!ouvert && mc.getOverlay() == null) {
                if (mc.screen instanceof AccessibilityOnboardingScreen) {
                    mc.tell(() -> mc.setScreen(new TitleScreen()));
                } else if (mc.screen instanceof LostIslandTitleScreen || mc.screen instanceof TitleScreen) {
                    mc.options.pauseOnLostFocus = false; // en memoire seulement
                    EcranSonde ecran = new EcranSonde();
                    ouvert = true;
                    t0 = System.nanoTime();
                    LOG.info("[sonde-t5] [+{} s] titre atteint, ouverture de l'ecran de la sonde", String.format(Locale.ROOT, "%.1f", s));
                    mc.setScreen(ecran);
                    ecran.releve();
                }
            }
            if (!ouvert && s > 400) {
                LOG.error("[sonde-t5] titre jamais atteint");
                termine = true;
                mc.stop();
            }
            return;
        }
        if (ouvert && mc.screen instanceof EcranSonde) {
            images++;
            if (images >= 30) {
                termine = true;
                try {
                    Path dossier = mc.gameDirectory.toPath().resolve("sonde-t5");
                    Files.createDirectories(dossier);
                    try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                        image.writeToFile(dossier.resolve("repli.png"));
                        LOG.info("[sonde-t5] capture {}x{} ecrite dans {}", image.getWidth(), image.getHeight(), dossier.resolve("repli.png"));
                    }
                } catch (IOException e) {
                    LOG.error("[sonde-t5] capture impossible", e);
                }
                LOG.info("[sonde-t5] fin ({} images)", images);
                mc.stop();
            }
        }
    }
}
