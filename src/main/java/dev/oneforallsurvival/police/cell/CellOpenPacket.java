package dev.oneforallsurvival.police.cell;

import dev.oneforallsurvival.phone.social.PacketBounds;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client (lot P2, tâche 7) : l'écran de la porte de cellule. {@code cuffed} : les menottés dans la cellule,
 * à incarcérer ; {@code held} : les détenus de cette porte qui sont connectés. Les personnes sont désignées par leur
 * identifiant d'entité et leur nom visible, jamais par leur UUID.
 */
public record CellOpenPacket(BlockPos door, List<Person> cuffed, List<Person> held, int maxMinutes) {

    public static final int MAX_NAME = 64;
    public static final int MAX_CUFFED = 3;
    public static final int MAX_HELD = 4;

    /** @param minutes le temps restant d'un détenu ; 0 pour un menotté pas encore incarcéré */
    public record Person(int id, String name, int minutes) {

        public Person {
            name = PacketBounds.cut(name, MAX_NAME);
        }
    }

    public CellOpenPacket {
        cuffed = PacketBounds.first(cuffed, MAX_CUFFED);
        held = PacketBounds.first(held, MAX_HELD);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(door);
        write(buf, cuffed);
        write(buf, held);
        buf.writeVarInt(maxMinutes);
    }

    public static CellOpenPacket decode(FriendlyByteBuf buf) {
        return new CellOpenPacket(buf.readBlockPos(), read(buf, MAX_CUFFED), read(buf, MAX_HELD), buf.readVarInt());
    }

    private static void write(FriendlyByteBuf buf, List<Person> people) {
        buf.writeVarInt(people.size());
        for (Person person : people) {
            buf.writeVarInt(person.id());
            buf.writeUtf(person.name(), MAX_NAME);
            buf.writeVarInt(person.minutes());
        }
    }

    private static List<Person> read(FriendlyByteBuf buf, int max) {
        int count = buf.readVarInt();
        if (count < 0 || count > max) {
            throw new DecoderException("personnes hors bornes : " + count);
        }
        List<Person> people = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            people.add(new Person(buf.readVarInt(), buf.readUtf(MAX_NAME), buf.readVarInt()));
        }
        return people;
    }

    public static void handle(CellOpenPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().setPacketHandled(true);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.police.client.CellScreen.open(packet));
    }
}
