package dev.oneforallsurvival.phone.photo;

import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;

/**
 * Le droit de voir une photo (lot T4, tâche 4). Une image ne se donne qu'à qui la tient par le téléphone qu'il a en
 * main : elle est dans la galerie <b>du téléphone de sa session ouverte</b> (le téléphone de la session, jamais « le
 * premier téléphone porté » : leçon du 2026-11-28). Un refus est sans nuance : il se répond exactement comme pour une
 * photo inconnue (voir {@link PhoneMediaStatePacket.Kind#MISSING}), rien ne dit si elle existe.
 *
 * <p>Le lot des messages (tâche 7) y ajoutera les fils de la carte de la session.
 */
public final class PhotoAccess {

    private PhotoAccess() {}

    /**
     * Ce joueur peut-il voir cette photo par cette session ? Un faux joueur est refusé en première ligne ; la session
     * doit être la session ouverte actuelle de ce joueur ; la photo doit exister (non retirée) et être dans la galerie
     * de son téléphone.
     */
    public static boolean maySee(ServerPlayer player, PhoneSession session, UUID photo) {
        if (player == null || player instanceof FakePlayer || session == null || photo == null) {
            return false;
        }
        Optional<PhoneSession> current = PhoneService.session(player.getUUID());
        if (current.isEmpty() || current.get().id() != session.id()) {
            return false;
        }
        MinecraftServer server = player.server;
        if (PhotoStore.engine(server).index().get(photo).filter(PhotoIndex.Entry::live).isEmpty()) {
            return false;
        }
        return PhoneGallery.get(server).contains(session.phoneId(), photo);
    }

    /** L'équipe peut voir toute photo gardée (jamais une retirée). */
    public static boolean staffMaySee(MinecraftServer server, UUID photo) {
        return PhotoStore.engine(server).index().get(photo).filter(PhotoIndex.Entry::live).isPresent();
    }

    /** La galerie à montrer : celle du téléphone, sans les photos retirées ou disparues de l'index. */
    public static List<PhotoRef> gallery(MinecraftServer server, UUID phoneId) {
        PhotoIndex index = PhotoStore.engine(server).index();
        List<PhotoRef> out = new ArrayList<>();
        for (PhotoRef ref : PhoneGallery.get(server).photos(phoneId)) {
            if (index.get(ref.id()).filter(PhotoIndex.Entry::live).isPresent()) {
                out.add(ref);
            }
        }
        return out;
    }
}
