package dev.oneforallsurvival.phone.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

/**
 * La part pure de la liaison montante (lot T5, tâche 1) : un trajet {@code Route(a, a)} ne compte, ne paie et ne ferme
 * qu'une seule antenne. Les refus de {@code uplink} (avion, opérateur supprimé, carte suspendue, sans signal) dépendent
 * du monde : ils sont dans {@code LiaisonMontanteGameTests}.
 */
class PhoneNetworkUplinkTest {

    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);

    private static RelayPlanner.AntennaPoint point(UUID id) {
        return new RelayPlanner.AntennaPoint(id, "op", TestDimensions.OVERWORLD, BlockPos.ZERO, true);
    }

    @Test
    void uneLiaisonMontanteNePayeQuUneAntenne() {
        assertEquals(List.of(A), PhoneNetwork.antennasOf(new RelayPlanner.Route(point(A), point(A))));
    }

    @Test
    void unTrajetEntreDeuxAntennesLesPayeToutesLesDeux() {
        List<UUID> paid = PhoneNetwork.antennasOf(new RelayPlanner.Route(point(A), point(B)));
        assertEquals(List.of(A, B), paid);
        assertFalse(paid.get(0).equals(paid.get(1)));
    }

    @Test
    void uneLiaisonMontanteOuvreUneSeulePoigneeDeTrafic() {
        PhoneOperators registry = new PhoneOperators();
        TrafficHandle h = PhoneNetwork.openTraffic(registry, new RelayPlanner.Route(point(A), point(A)),
                TrafficKind.MESSAGE);
        assertEquals(1, registry.traffic(A, TrafficKind.MESSAGE));
        h.close();
        assertEquals(0, registry.traffic(A, TrafficKind.MESSAGE));
    }
}
