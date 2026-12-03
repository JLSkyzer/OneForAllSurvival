package dev.oneforallsurvival.phone.shadow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

/** Le livre d'Ombre : pseudos uniques, canaux, messages bornés et balayés, disque, aucun nom dans un toString. */
class ShadowBookTest {

    private static final UUID TEL_A = new UUID(1, 1);
    private static final UUID TEL_B = new UUID(2, 2);
    private static final UUID JOUEUR_A = new UUID(11, 11);
    private static final String CANAL = "quai-nord";
    private static final long H = ShadowRules.HOUR;

    private static ShadowBook.Pseudo pseudo(String nom, UUID joueur) {
        return new ShadowBook.Pseudo(nom, joueur, "Nom de " + nom, 123L);
    }

    private static ShadowBook.Message msg(int n, UUID tel, long at) {
        return new ShadowBook.Message(new UUID(100, n), tel, JOUEUR_A, "Ana", "texte " + n, at);
    }

    private static ShadowBook avecCanal() {
        ShadowBook b = new ShadowBook();
        b.join(CANAL, "Quai-Nord", TEL_A);
        return b;
    }

    private static List<Integer> ordre(List<ShadowBook.Message> ms) {
        return ms.stream().map(m -> (int) m.id().getLeastSignificantBits()).toList();
    }

    @Test
    void unPseudoEstUniqueSansTenirCompteDeLaCasseEtUnTelephoneEnAUnSeul() {
        ShadowBook b = new ShadowBook();
        assertTrue(b.setPseudo(TEL_A, pseudo("Ana_X", JOUEUR_A)));
        assertFalse(b.setPseudo(TEL_B, pseudo("ana_x", JOUEUR_A)), "même pseudo, autre casse : pris");
        assertFalse(b.setPseudo(TEL_A, pseudo("Autre", JOUEUR_A)), "un téléphone n'en change pas");
        assertEquals("Ana_X", b.pseudoOf(TEL_A).orElseThrow().name());
        assertEquals(TEL_A, b.phoneOf("ANA_x").orElseThrow());
        assertTrue(b.pseudoTaken("ana_X"));
        assertTrue(b.release(TEL_A));
        assertFalse(b.pseudoTaken("ana_x"), "libéré");
        assertTrue(b.setPseudo(TEL_B, pseudo("ana_x", JOUEUR_A)), "reprenable une fois libéré");
        assertFalse(b.release(TEL_A), "rien à libérer");
    }

    @Test
    void rejoindreCreeLeCanalEtOnNeLeRejointQueParSaCle() {
        ShadowBook b = new ShadowBook();
        assertTrue(b.join(CANAL, "Quai-Nord", TEL_A), "créé");
        assertFalse(b.join(CANAL, "QUAI-NORD", TEL_B), "existant : rejoint, nom d'origine gardé");
        assertEquals("Quai-Nord", b.channelName(CANAL).orElseThrow());
        assertTrue(b.isMember(CANAL, TEL_A) && b.isMember(CANAL, TEL_B));
        assertFalse(b.channelExists("quai-nor"), "une lettre de moins : un autre canal");
        assertEquals(1, b.joinedCount(TEL_A));
        assertEquals(List.of("Quai-Nord"), b.joinedNames(TEL_B));
    }

    @Test
    void unCanalSansMembreNiMessageEstOublie() {
        ShadowBook b = avecCanal();
        assertTrue(b.leave(CANAL, TEL_A));
        assertFalse(b.channelExists(CANAL), "sans membre ni message");
        b.join(CANAL, "Quai-Nord", TEL_A);
        b.addMessage(CANAL, msg(1, TEL_A, 0), 10);
        b.leave(CANAL, TEL_A);
        assertTrue(b.channelExists(CANAL), "un message le retient");
        assertEquals(1, b.sweep(24 * H, 24));
        assertFalse(b.channelExists(CANAL), "le balayage l'oublie une fois le message parti");
        assertFalse(b.leave(CANAL, TEL_A));
    }

    @Test
    void lePlusAncienTombeAuDelaDuPlafondParCanal() {
        ShadowBook b = avecCanal();
        for (int i = 1; i <= 15; i++) {
            b.addMessage(CANAL, msg(i, TEL_A, i), 10);
        }
        assertEquals(10, b.messageCount(CANAL));
        assertEquals(List.of(6, 7, 8, 9, 10, 11, 12, 13, 14, 15), ordre(b.latest(CANAL, null, 100, m -> true)));
        assertFalse(b.addMessage("canal-inconnu", msg(99, TEL_A, 1), 10), "un canal inconnu n'en reçoit pas");
    }

    @Test
    void lesDerniersMessagesSeLisentParPageDuPlusAncienAuPlusRecent() {
        ShadowBook b = avecCanal();
        for (int i = 1; i <= 7; i++) {
            b.addMessage(CANAL, msg(i, TEL_A, i), 100);
        }
        assertEquals(List.of(5, 6, 7), ordre(b.latest(CANAL, null, 3, m -> true)));
        assertEquals(List.of(2, 3, 4), ordre(b.latest(CANAL, new UUID(100, 5), 3, m -> true)));
        assertEquals(List.of(1), ordre(b.latest(CANAL, new UUID(100, 2), 3, m -> true)));
        assertEquals(List.of(), ordre(b.latest(CANAL, new UUID(100, 1), 3, m -> true)));
        assertEquals(List.of(), ordre(b.latest(CANAL, new UUID(100, 99), 3, m -> true)), "curseur inconnu");
        assertEquals(List.of(5, 7), ordre(b.latest(CANAL, null, 2, m -> m.id().getLeastSignificantBits() % 2 == 1)));
    }

    @Test
    void leBalayageEffaceA24HeuresPileGardeAvantEtRamenePasseEtFutur() {
        ShadowBook b = avecCanal();
        long now = 100 * H;
        b.addMessage(CANAL, msg(1, TEL_A, now - 24 * H), 100);
        b.addMessage(CANAL, msg(2, TEL_A, now - 24 * H + 1), 100);
        b.addMessage(CANAL, msg(3, TEL_A, now - 25 * H), 100);
        b.addMessage(CANAL, msg(4, TEL_A, now + 7 * H), 100);
        assertEquals(2, b.sweep(now, 24));
        List<ShadowBook.Message> restes = b.latest(CANAL, null, 10, m -> true);
        assertEquals(List.of(2, 4), ordre(restes));
        assertEquals(now, restes.get(1).at(), "né dans le futur : ramené à maintenant");
        assertEquals(0, b.sweep(now, 24), "un second balayage ne trouve rien");
    }

    @Test
    void resetLibereLePseudoEtQuitteLesCanauxMaisLesMessagesRestentPourLEquipe() {
        ShadowBook b = avecCanal();
        b.join("autre-canal", "Autre canal", TEL_A);
        b.join("autre-canal", "Autre canal", TEL_B);
        b.setPseudo(TEL_A, pseudo("Ana", JOUEUR_A));
        b.addMessage(CANAL, msg(1, TEL_A, 5), 100);
        assertTrue(b.release(TEL_A));
        assertFalse(b.isMember(CANAL, TEL_A) || b.isMember("autre-canal", TEL_A));
        assertTrue(b.isMember("autre-canal", TEL_B), "les autres membres restent");
        assertEquals(1, b.messageCount(CANAL), "le message reste jusqu'à sa péremption");
    }

    @Test
    void leDisqueSeRelitIdentiqueEtTolereLesEntreesAbimees() {
        ShadowBook b = avecCanal();
        b.setPseudo(TEL_A, pseudo("Ana", JOUEUR_A));
        b.join(CANAL, "Quai-Nord", TEL_B);
        b.addMessage(CANAL, msg(1, TEL_A, 5_000), 100);
        b.addMessage(CANAL, msg(2, TEL_B, 6_000), 100);
        ShadowBook lu = ShadowBook.load(b.save(new CompoundTag()));
        assertEquals(1, lu.pseudoCount());
        assertEquals(TEL_A, lu.phoneOf("ana").orElseThrow());
        ShadowBook.Pseudo p = lu.pseudoOf(TEL_A).orElseThrow();
        assertEquals(JOUEUR_A, p.owner());
        assertEquals("Nom de Ana", p.ownerName());
        assertEquals(123L, p.at());
        assertEquals(List.of(1, 2), ordre(lu.latest(CANAL, null, 10, m -> true)));
        assertEquals(TEL_B, lu.latest(CANAL, null, 10, m -> true).get(1).phoneId());
        assertEquals("Quai-Nord", lu.channelName(CANAL).orElseThrow());
        assertTrue(lu.isMember(CANAL, TEL_A) && lu.isMember(CANAL, TEL_B));

        // Un NBT abîmé : pseudo hors règle, doublon de clé, canal trop court, message sans auteur, tout sauté.
        CompoundTag tag = b.save(new CompoundTag());
        ListTag ps = tag.getList("pseudos", 10);
        CompoundTag mauvais = new CompoundTag();
        mauvais.putUUID("phone", TEL_B);
        mauvais.putUUID("owner", JOUEUR_A);
        mauvais.putString("name", "a b");
        ps.add(mauvais);
        CompoundTag doublon = new CompoundTag();
        doublon.putUUID("phone", new UUID(9, 9));
        doublon.putUUID("owner", JOUEUR_A);
        doublon.putString("name", "ANA");
        ps.add(doublon);
        ListTag cs = tag.getList("channels", 10);
        CompoundTag court = new CompoundTag();
        court.putString("name", "ab");
        cs.add(court);
        CompoundTag sansAuteur = cs.getCompound(0).getList("messages", 10).getCompound(0).copy();
        sansAuteur.remove("authorMost");
        sansAuteur.remove("author");
        cs.getCompound(0).getList("messages", 10).add(sansAuteur);
        tag.put("pseudos", ps);
        ShadowBook abime = ShadowBook.load(tag);
        assertEquals(1, abime.pseudoCount(), "les deux pseudos fautifs sont sautés");
        assertEquals(1, abime.channelCount(), "le canal trop court est sauté");
        assertEquals(2, abime.messageCount(CANAL), "le message sans auteur est sauté");
        assertEquals(0, ShadowBook.load(new CompoundTag()).channelCount(), "un disque vide");
    }

    @Test
    void unTexteTropLongRelutEstCoupeEtLesBornesDeLectureTiennent() {
        ShadowBook b = avecCanal();
        b.addMessage(CANAL, new ShadowBook.Message(new UUID(100, 1), TEL_A, JOUEUR_A, "Ana", "x".repeat(5_000), 1L), 10);
        ShadowBook lu = ShadowBook.load(b.save(new CompoundTag()));
        assertEquals(ShadowBook.HARD_MAX_TEXT, lu.latest(CANAL, null, 1, m -> true).get(0).text().length());
    }

    @Test
    void aucunPseudoNomDeCanalTexteNiIdentifiantDansUnToString() {
        ShadowBook b = avecCanal();
        b.setPseudo(TEL_A, pseudo("Secrete", JOUEUR_A));
        ShadowBook.Message m = new ShadowBook.Message(new UUID(100, 5), TEL_A, JOUEUR_A, "Secrete",
                "mot de passe: hunter2", 1L);
        b.addMessage(CANAL, m, 10);
        for (String s : List.of(b.toString(), m.toString(), b.pseudoOf(TEL_A).orElseThrow().toString(),
                new ShadowView(m.id(), "Secrete", "mot de passe: hunter2", 0L, true).toString())) {
            assertFalse(s.contains("Secrete"), s);
            assertFalse(s.contains("hunter2"), s);
            assertFalse(s.contains("Quai"), s);
            assertFalse(s.contains(TEL_A.toString()), s);
            assertFalse(s.contains(JOUEUR_A.toString()), s);
            assertFalse(s.contains(m.id().toString()), s);
            assertFalse(s.contains("Nom de"), s);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Tâche 5 : retrait par l'équipe, bannissements
    // ---------------------------------------------------------------------------------------------

    @Test
    void unRetraitEnleveLeMessageEtLeCanalSeVideAvecSesMembres() {
        ShadowBook b = new ShadowBook();
        b.join(CANAL, "Quai-Nord", TEL_A);
        b.addMessage(CANAL, msg(1, TEL_A, 5_000), 100);
        b.addMessage(CANAL, msg(2, TEL_A, 6_000), 100);
        var gone = b.removeMessage(msg(1, TEL_A, 0).id()).orElseThrow();
        assertEquals(CANAL, gone.getKey());
        assertEquals("texte 1", gone.getValue().text());
        assertEquals(List.of(2), ordre(b.latest(CANAL, null, 10, m -> true)));
        assertTrue(b.removeMessage(msg(1, TEL_A, 0).id()).isEmpty(), "deuxième retrait : rien");
        b.removeMessage(msg(2, TEL_A, 0).id());
        assertTrue(b.isMember(CANAL, TEL_A), "le téléphone reste membre : le canal reste");
        b.leave(CANAL, TEL_A);
        assertFalse(b.channelExists(CANAL));
    }

    @Test
    void unBanVisantLeJoueurOuLeTelephoneTientJusqueSaFinEtToujoursNeFinitPas() {
        ShadowBook b = new ShadowBook();
        long now = 1_000 * H;
        b.ban(new ShadowBook.Ban(JOUEUR_A, TEL_A, now + 2 * H));
        assertTrue(b.banned(JOUEUR_A, TEL_B, now), "le joueur, sur un autre téléphone");
        assertTrue(b.banned(new UUID(5, 5), TEL_A, now), "le téléphone, avec un autre joueur");
        assertFalse(b.banned(new UUID(5, 5), TEL_B, now), "ni l'un ni l'autre");
        assertTrue(b.banned(JOUEUR_A, TEL_A, now + 2 * H - 1));
        assertFalse(b.banned(JOUEUR_A, TEL_A, now + 2 * H), "à l'heure dite");
        b.ban(new ShadowBook.Ban(JOUEUR_A, TEL_A, Long.MAX_VALUE));
        assertEquals(1, b.banCount(), "un seul ban par joueur : le dernier remplace");
        assertTrue(b.banned(JOUEUR_A, TEL_A, now + 100_000 * H), "toujours");
        assertTrue(b.lift(JOUEUR_A, null));
        assertFalse(b.banned(JOUEUR_A, TEL_A, now));
        assertFalse(b.lift(JOUEUR_A, TEL_A), "rien à lever");
    }

    @Test
    void lesBansFinisSontOublieEtLeDisqueLesRelitSansLesAbimes() {
        ShadowBook b = new ShadowBook();
        long now = 1_000 * H;
        b.ban(new ShadowBook.Ban(JOUEUR_A, TEL_A, now - 1));
        b.ban(new ShadowBook.Ban(new UUID(7, 7), TEL_B, Long.MAX_VALUE));
        ShadowBook lu = ShadowBook.load(b.save(new CompoundTag()));
        assertEquals(2, lu.banCount());
        assertEquals(1, lu.purgeBans(now), "le ban fini est oublié");
        assertTrue(lu.banned(new UUID(7, 7), new UUID(0, 0), now));
        CompoundTag tag = b.save(new CompoundTag());
        CompoundTag sansFin = new CompoundTag();
        sansFin.putUUID("player", new UUID(8, 8));
        sansFin.putUUID("phone", TEL_B);
        tag.getList("bans", 10).add(sansFin);
        assertEquals(2, ShadowBook.load(tag).banCount(), "un ban sans fin est sauté");
        assertEquals(0, ShadowBook.load(new CompoundTag()).banCount());
        assertFalse(b.toString().contains(JOUEUR_A.toString()));
        assertFalse(new ShadowBook.Ban(JOUEUR_A, TEL_A, 1L).toString().contains(JOUEUR_A.toString()));
    }
}
