package dev.oneforallsurvival.casino.client;

import dev.oneforallsurvival.casino.CasinoNpcEntity;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Le PNJ du casino : le modèle du villageois, avec la peau du villageois ou celle du colporteur selon l'apparence. */
public final class CasinoNpcRenderer extends MobRenderer<CasinoNpcEntity, VillagerModel<CasinoNpcEntity>> {

    private static final ResourceLocation VILLAGER = new ResourceLocation("textures/entity/villager/villager.png");
    private static final ResourceLocation TRADER = new ResourceLocation("textures/entity/wandering_trader.png");

    public CasinoNpcRenderer(EntityRendererProvider.Context context) {
        super(context, new VillagerModel<>(context.bakeLayer(ModelLayers.VILLAGER)), 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(CasinoNpcEntity npc) {
        return npc.look() == 1 ? TRADER : VILLAGER;
    }

    @Override
    protected boolean shouldShowName(CasinoNpcEntity npc) {
        return npc.hasCustomName() && npc.isCustomNameVisible()
                && net.minecraft.client.Minecraft.getInstance().player != null
                && npc.distanceToSqr(net.minecraft.client.Minecraft.getInstance().player) < 256.0D;
    }
}
