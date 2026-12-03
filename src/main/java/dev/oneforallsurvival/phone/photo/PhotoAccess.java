package dev.oneforallsurvival.phone.photo;

import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneSession;
import dev.oneforallsurvival.phone.echo.EchoService;
import dev.oneforallsurvival.phone.message.PhoneMessages;
import dev.oneforallsurvival.phone.net.PhoneSims;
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
 * <p>Une photo reçue ou envoyée dans Messages (tâche 7) se voit aussi : elle est citée par un fil de la carte SIM du
 * téléphone de la session (le droit suit la carte, comme les conversations), pas par un autre fil d'un autre joueur.
 * Une photo citée par une publication d'Écho non retirée se voit par tout joueur dont la session a du réseau (lot T5).
 */
public final class PhotoAccess {

    private PhotoAccess() {}

    /**
     * Ce joueur peut-il voir cette photo par cette session ? Un faux joueur est refusé en première ligne ; la session
     * doit être la session ouverte actuelle de ce joueur ; la photo doit exister (non retirée) et être dans la galerie
     * de son téléphone, ou dans un fil de la carte SIM logée dans ce téléphone.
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
        if (PhoneGallery.get(server).contains(session.phoneId(), photo)) {
            return true;
        }
        boolean inThread = PhoneService.held(player, session.id()).flatMap(held -> PhoneSims.line(server, held.phone()))
                .filter(card -> PhoneMessages.get(server).cites(card.simId(), photo)).isPresent();
        // Une photo d'une publication d'Écho visible se voit par qui a du réseau (lot T5, tâche 2).
        return inThread || EchoService.maySeePublished(player, session, photo);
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
