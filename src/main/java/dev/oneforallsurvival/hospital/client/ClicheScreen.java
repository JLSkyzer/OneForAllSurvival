package dev.oneforallsurvival.hospital.client;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.xray.ClicheData;
import dev.oneforallsurvival.hospital.xray.ClicheImage;
import dev.oneforallsurvival.hospital.xray.ClicheItem;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Le cliché en grand (lot M5, tâche 5) : un clic droit cliché en main ouvre ce verre éclairé, en lecture seule. Même image
 * que celle du négatoscope, à gauche ; à droite, ce que dit l'infobulle (nom, date, une ligne par fracture). Aucun droit :
 * lire un cliché qu'on tient est libre. Se ferme par Échap ou « Terminé ».
 */
public final class ClicheScreen extends Screen {

    private static final int BORDER = 2;
    private static final int GAP = 12;
    private static final int TEXT_MAX = 200;

    private final ClicheData data;
    private int scale;
    private int imageLeft;
    private int imageTop;

    public ClicheScreen(ClicheData data) {
        super(Component.translatable(HospitalRegistry.CLICHE.get().getDescriptionId()));
        this.data = data;
    }

    @Override
    protected void init() {
        scale = Math.max(1, Math.min(8, (height - 56) / ClicheImage.HEIGHT));
        int imageWidth = ClicheImage.FILM_W * scale;
        int textWidth = Math.min(TEXT_MAX, Math.max(80, width - imageWidth - GAP - 40));
        int total = imageWidth + GAP + textWidth;
        imageLeft = (width - total) / 2;
        imageTop = Math.max(20, (height - ClicheImage.HEIGHT * scale) / 2 - 6);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(width / 2 - 50, Math.min(height - 24, imageTop + ClicheImage.HEIGHT * scale + 8), 100, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        int imageWidth = ClicheImage.FILM_W * scale;
        int imageHeight = ClicheImage.HEIGHT * scale;
        graphics.fill(imageLeft - BORDER, imageTop - BORDER, imageLeft + imageWidth + BORDER, imageTop + imageHeight + BORDER,
                0xFF3A4A52);
        graphics.blit(ClicheTextures.of(data, true), imageLeft, imageTop, imageWidth, imageHeight, ClicheImage.FILM_X, 0,
                ClicheImage.FILM_W, ClicheImage.HEIGHT, ClicheImage.WIDTH, ClicheImage.HEIGHT);
        graphics.drawCenteredString(font, title, width / 2, 6, 0xFFFFFF);
        int textLeft = imageLeft + imageWidth + GAP;
        int textWidth = Math.min(TEXT_MAX, Math.max(80, width - imageWidth - GAP - 40));
        int y = imageTop;
        for (Component line : ClicheItem.lines(data)) {
            List<FormattedCharSequence> wrapped = font.split(line, textWidth);
            for (FormattedCharSequence part : wrapped) {
                graphics.drawString(font, part, textLeft, y, 0xFFFFFF);
                y += font.lineHeight + 1;
            }
            y += 3;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
