package dev.oneforallsurvival.phone.store;

import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.apps.AdsService;
import dev.oneforallsurvival.phone.apps.AppOutcome;
import dev.oneforallsurvival.phone.apps.MapService;
import dev.oneforallsurvival.phone.apps.NotesService;
import dev.oneforallsurvival.phone.social.SocialGate;
import dev.oneforallsurvival.phone.social.SocialSend;
import dev.oneforallsurvival.phone.store.PhoneStoreActionPacket.Action;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket.Issue;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les gestes de l'App Store et de ses applis rejoués par le serveur (lot T5, tâche 8). D'abord les contrôles de {@link
 * PhoneService#held} (vrai joueur, session de ce numéro, même téléphone dans la même main), sinon rien n'est envoyé ;
 * pour les gestes qui écrivent (acheter, désinstaller, publier ou supprimer une annonce, écrire ou supprimer une note),
 * le frein des gestes de l'écran ; puis le verrou. Les services jugent ensuite. Le frein ne vaut pour une note en
 * morceaux qu'à son premier : les suivants ne font que la compléter.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival")
public final class StoreActions {

    private static final NoteAssembly NOTES = new NoteAssembly();

    private StoreActions() {}

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        NOTES.drop(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        NOTES.clear();
    }

    private static boolean writes(PhoneStoreActionPacket packet) {
        return switch (packet.action()) {
            case BUY, UNINSTALL, ADS_POST, ADS_DELETE, NOTES_DELETE -> true;
            case NOTES_SAVE -> packet.part() == 0;
            case CATALOGUE, ADS_LIST, ADS_CONTACT, MAP, NOTES_LIST, NOTES_OPEN -> false;
        };
    }

    public static void act(ServerPlayer player, PhoneStoreActionPacket packet) {
        Optional<PhoneService.Held> found = PhoneService.held(player, packet.session());
        if (found.isEmpty()) {
            return;
        }
        PhoneService.Held held = found.get();
        if (writes(packet) && PhoneService.throttle(player)) {
            // Un envoi neuf freiné jette aussi le précédent : ses morceaux ne s'y ajouteront pas.
            if (packet.action() == Action.NOTES_SAVE) {
                NOTES.drop(player.getUUID());
            }
            return;
        }
        if (!held.unlocked()) {
            return;
        }
        int session = held.session().id();
        Action action = packet.action();
        switch (action) {
            case CATALOGUE -> catalogue(player, session);
            case BUY -> {
                StoreService.Buy done = StoreService.buy(player, session, packet.first(), packet.price());
                outcome(player, action, PhoneStoreStatePacket.issue(done), null, packet.first());
                if (done == StoreService.Buy.INSTALLED) {
                    // L'accueil montre l'appli aussitôt.
                    PhoneService.refresh(player);
                }
            }
            case UNINSTALL -> {
                SocialGate.Checked gate = SocialGate.check(player, session, false);
                boolean done = StoreService.uninstall(player, session, packet.first());
                outcome(player, action, done ? Issue.OK : gate.ok() ? Issue.NOT_FOUND
                        : PhoneStoreStatePacket.issue(gate.gate()), null, packet.first());
                if (done) {
                    PhoneService.refresh(player);
                }
            }
            case ADS_LIST -> {
                AdsService.Listing listing = AdsService.list(player, session, packet.flag(), packet.id());
                SocialSend.send(player, PhoneStoreStatePacket.ads(PhoneStoreStatePacket.issue(listing.outcome()),
                        packet.flag(), packet.id(),
                        listing.ads().stream().map(PhoneStoreStatePacket.Ad::of).toList()));
            }
            case ADS_POST -> {
                AdsService.Posted posted = AdsService.post(player, session, packet.first(), packet.second(),
                        packet.third(), packet.flag());
                outcome(player, action, PhoneStoreStatePacket.issue(posted.outcome()), posted.id(), "");
            }
            case ADS_DELETE -> outcome(player, action,
                    PhoneStoreStatePacket.issue(AdsService.delete(player, session, packet.id())), packet.id(), "");
            case ADS_CONTACT -> {
                AdsService.Contact contact = AdsService.contact(player, session, packet.id());
                SocialSend.send(player, PhoneStoreStatePacket.contact(
                        PhoneStoreStatePacket.issue(contact.outcome()), packet.id(), contact.number()));
            }
            case MAP -> PhoneStoreStatePacket.mapParts(MapService.view(player, session))
                    .forEach(part -> SocialSend.send(player, part));
            case NOTES_LIST -> {
                NotesService.Listing listing = NotesService.list(player, session);
                SocialSend.send(player, PhoneStoreStatePacket.notes(PhoneStoreStatePacket.issue(listing.outcome()),
                        listing.notes().stream().map(PhoneStoreStatePacket.Summary::of).toList()));
            }
            case NOTES_OPEN -> {
                NotesService.Opened opened = NotesService.open(player, session, packet.id());
                Issue issue = PhoneStoreStatePacket.issue(opened.outcome());
                SocialSend.send(player, opened.note() == null
                        ? PhoneStoreStatePacket.note(issue, packet.id(), "", 0L)
                        : PhoneStoreStatePacket.note(issue, opened.note().id(), opened.note().text(),
                                opened.note().at()));
            }
            case NOTES_SAVE -> NOTES.add(player.getUUID(), session, packet.id(), packet.part(), packet.parts(),
                    packet.second()).ifPresent(text -> {
                        NotesService.Saved saved = NotesService.save(player, session, packet.id(), text);
                        outcome(player, action, PhoneStoreStatePacket.issue(saved.outcome()), saved.id(), "");
                    });
            case NOTES_DELETE -> {
                AppOutcome done = NotesService.delete(player, session, packet.id());
                outcome(player, action, PhoneStoreStatePacket.issue(done), packet.id(), "");
            }
        }
    }

    private static void catalogue(ServerPlayer player, int session) {
        SocialGate.Checked gate = SocialGate.check(player, session, true);
        List<PhoneStoreStatePacket.App> apps = gate.ok()
                ? StoreService.catalogue(player, session).stream().map(PhoneStoreStatePacket.App::of).toList()
                : List.of();
        SocialSend.send(player, PhoneStoreStatePacket.catalogue(PhoneStoreStatePacket.issue(gate.gate()), apps));
    }

    private static void outcome(ServerPlayer player, Action action, Issue issue, @Nullable UUID id, String app) {
        // Seule une appli connue du code est renvoyée : jamais une chaîne quelconque du client.
        SocialSend.send(player, PhoneStoreStatePacket.outcome(action, issue, id,
                StoreApp.fromId(app).map(StoreApp::id).orElse("")));
    }
}
