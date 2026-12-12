package dev.oneforallsurvival.phone;

import dev.oneforallsurvival.phone.social.PacketBounds;
import dev.oneforallsurvival.phone.store.StoreApp;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Ce que l'accueil du téléphone montre en plus (lot T5, tâche 8) : les applis de l'App Store installées sur le
 * téléphone de la session et les pastilles d'Écho et d'Ombre. Dans un écran déverrouillé seulement ; ailleurs,
 * {@link #NONE}.
 *
 * @param apps les applis installées, sans doublon, dans l'ordre du code
 * @param echoUnread les mentions d'Écho que le joueur n'a pas vues
 * @param shadowNew un message d'Ombre est arrivé dans un canal de ce téléphone depuis sa dernière ouverture
 * @param mayorApp l'appli Mairie de la liste est celle du maire sur son téléphone : posée d'office, elle ne se
 *     désinstalle pas (lot Maire M4)
 */
public record PhoneHomeView(List<StoreApp> apps, int echoUnread, boolean shadowNew, boolean mayorApp) {

    public static final PhoneHomeView NONE = new PhoneHomeView(List.of(), 0, false, false);

    public PhoneHomeView {
        apps = apps == null ? List.of() : apps.stream().distinct().sorted().toList();
        echoUnread = Math.max(0, echoUnread);
    }

    void encode(FriendlyByteBuf buf) {
        PacketBounds.writeList(buf, apps, (b, a) -> b.writeByte(a.ordinal()));
        buf.writeVarInt(echoUnread);
        buf.writeBoolean(shadowNew);
        buf.writeBoolean(mayorApp);
    }

    static PhoneHomeView decode(FriendlyByteBuf buf) {
        List<StoreApp> apps = PacketBounds.readList(buf, StoreApp.values().length,
                b -> PacketBounds.pick(StoreApp.values(), b.readUnsignedByte(), "appli"));
        return new PhoneHomeView(apps, buf.readVarInt(), buf.readBoolean(), buf.readBoolean());
    }
}
