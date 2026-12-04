package dev.oneforallsurvival.phone.client;

import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.RED;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.SOFT;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.WHITE;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.centered;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.text;
import static dev.oneforallsurvival.phone.client.PhoneFallbackSheet.title;

import dev.oneforallsurvival.phone.apps.MapService;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Art;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Block;
import dev.oneforallsurvival.phone.client.PhoneFallbackSheet.Btn;
import dev.oneforallsurvival.phone.store.PhoneStoreActionPacket;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;

/**
 * La Carte au repli (lot T5, tâche 13), comme la page : les antennes que ce téléphone a captées dans la dimension du
 * joueur, leur portée, le nord (vers les Z décroissants) en haut, la légende (état, distance et direction), les antennes
 * d'une autre dimension comptées, « Actualiser ». Sans réseau, le serveur ne dit pas leur état.
 */
public final class PhoneFallbackMap extends PhoneFallbackApp {

    private static final Set<String> OWN = Set.of();
    private static final String[] SIDES = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};

    /** La carte reçue en entier : les antennes d'ici, les plus proches d'abord. */
    record Data(boolean network, int range, int x, int z, List<PhoneStoreStatePacket.Antenna> antennas, int total,
            int elsewhere) {}

    /** Le carré montré : son coin nord-ouest et son côté, en blocs. */
    record Square(double x, double z, double side) {

        /** L'abscisse d'un X du monde dans un dessin de {@code pixels} px de côté. */
        int across(double worldX, int pixels) {
            return (int) Math.round(pixels * (worldX - x) / side);
        }

        /** L'ordonnée d'un Z du monde (le nord en haut). */
        int down(double worldZ, int pixels) {
            return (int) Math.round(pixels * (worldZ - z) / side);
        }

        int length(double blocks, int pixels) {
            return (int) Math.round(pixels * blocks / side);
        }
    }

    private final Consumer<PhoneStoreActionPacket> send;
    private final List<PhoneStoreStatePacket.Antenna> parts = new ArrayList<>();
    private int next;
    @Nullable private Data data;
    @Nullable private Component error;

    PhoneFallbackMap(Host host, Consumer<PhoneStoreActionPacket> send) {
        super(host);
        this.send = send;
    }

    @Override
    void enter() {
        error = null;
        data = null; // la position et les états ont pu changer : pas de carte d'avant
        host.top();
        askMap();
    }

    @Override
    void reach() {
        askMap();
    }

    private void askMap() {
        send.accept(PhoneStoreActionPacket.map(host.session()));
        expect("map", WAIT_MS, () -> error = tr("silent"));
    }

    @Nullable
    Data data() {
        return data;
    }

    /** Une partie de la carte, dans l'ordre ; la carte ne se montre qu'entière. */
    void accept(PhoneStoreStatePacket.MapPart m) {
        if (m.part() == 0) {
            parts.clear();
            next = 0;
        }
        if (m.part() != next) {
            parts.clear();
            next = 0;
            return;
        }
        parts.addAll(m.antennas());
        next++;
        if (next < m.parts()) {
            return;
        }
        done("map");
        if (m.issue() == PhoneStoreStatePacket.Issue.OK) {
            List<PhoneStoreStatePacket.Antenna> here = parts.stream()
                    .filter(a -> a.dimension().equals(m.dimension()))
                    .sorted(Comparator.comparingDouble((PhoneStoreStatePacket.Antenna a) -> distance(a, m.x(), m.z())))
                    .toList();
            data = new Data(m.network(), m.range(), m.x(), m.z(),
                    List.copyOf(here.subList(0, Math.min(StoreRefs.MAP_SHOWN, here.size()))), here.size(),
                    parts.size() - here.size());
            error = null;
        } else {
            data = null;
            error = refusal("map", OWN, m.issue());
        }
        parts.clear();
        next = 0;
        host.changed();
    }

    private static double distance(PhoneStoreStatePacket.Antenna a, int x, int z) {
        return Math.hypot((double) a.x() - x, (double) a.z() - z);
    }

    /** Le carré qui tient le joueur, les antennes et leur portée, cent blocs au moins et un peu de marge. */
    static Square square(Data map) {
        double minX = map.x();
        double maxX = map.x();
        double minZ = map.z();
        double maxZ = map.z();
        for (PhoneStoreStatePacket.Antenna a : map.antennas()) {
            minX = Math.min(minX, (double) a.x() - map.range());
            maxX = Math.max(maxX, (double) a.x() + map.range());
            minZ = Math.min(minZ, (double) a.z() - map.range());
            maxZ = Math.max(maxZ, (double) a.z() + map.range());
        }
        double side = Math.max(100.0, Math.max(maxX - minX, maxZ - minZ)) * 1.08;
        return new Square((minX + maxX - side) / 2, (minZ + maxZ - side) / 2, side);
    }

    /** Le côté (0 le nord, puis par huitièmes dans le sens des aiguilles) d'un point vu du joueur. */
    static int side(double dx, double dz) {
        return (int) ((Math.round(Math.atan2(dx, -dz) / (Math.PI / 4)) + 8) % 8);
    }

    /** « 120 blocs au nord-est », ou « ici ». */
    static Component where(Data map, PhoneStoreStatePacket.Antenna a) {
        double dx = (double) a.x() - map.x();
        double dz = (double) a.z() - map.z();
        long far = Math.round(Math.hypot(dx, dz));
        if (far < 1) {
            return tr("map.here");
        }
        return tr(far > 1 ? "map.far" : "map.far_one", far, tr("map.side." + SIDES[side(dx, dz)]));
    }

    static Component state(MapService.State state) {
        return tr("map.state." + state.name().toLowerCase(Locale.ROOT));
    }

    /** La couleur d'une antenne selon son état. */
    static int color(MapService.State state) {
        return switch (state.name()) {
            case "UP" -> 0xFF63E07A;
            case "DOWN" -> 0xFFFF6B6B;
            default -> 0xFFB8BCC6;
        };
    }

    @Override
    PhoneFallbackSheet page() {
        List<Block> head = new ArrayList<>();
        head.add(title(tr("map.title")));
        List<Block> body = new ArrayList<>();
        if (data != null && !data.network()) {
            body.add(centered(tr("map.offline"), RED));
        }
        if (error != null) {
            body.add(centered(error, RED));
        }
        if (data == null && error == null) {
            body.add(centered(tr("loading"), SOFT));
        }
        if (data != null) {
            body.add(new Art("mp-plot", 1f, null));
            body.add(centered(tr("map.span", Math.round(square(data).side())), SOFT));
            if (data.antennas().isEmpty()) {
                body.add(centered(tr("map.none"), SOFT));
            }
            for (PhoneStoreStatePacket.Antenna a : data.antennas()) {
                body.add(text(a.operator().isEmpty() ? tr("map.antenna") : Component.literal(a.operator()), WHITE));
                body.add(text(Component.empty().append(state(a.state())).append(" · ").append(where(data, a)),
                        color(a.state())));
            }
            if (data.total() > data.antennas().size()) {
                body.add(text(tr("map.closest", data.antennas().size()), SOFT));
            }
            if (data.elsewhere() > 0) {
                body.add(text(tr(data.elsewhere() > 1 ? "map.elsewhere" : "map.elsewhere_one", data.elsewhere()),
                        SOFT));
            }
        }
        return new PhoneFallbackSheet(head, body, List.of(List.of(Btn.of("mp-close", tr("home"), host::home),
                Btn.of("mp-refresh", tr("map.refresh"), () -> {
                    error = null;
                    askMap();
                }))));
    }
}
