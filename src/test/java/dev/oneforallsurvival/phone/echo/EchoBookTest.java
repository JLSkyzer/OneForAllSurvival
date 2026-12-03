package dev.oneforallsurvival.phone.echo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

/** Le livre d'Écho : ordre du fil, plafond, « j'aime », suspensions, mentions, disque, texte jamais dans un toString. */
class EchoBookTest {

    private static final UUID ANA = new UUID(1, 1);
    private static final UUID BEN = new UUID(2, 2);
    private static final UUID CLE = new UUID(3, 3);

    private static EchoPost post(int n, UUID author, String text, UUID photo, List<UUID> mentions) {
        return new EchoPost(new UUID(100, n), author, "Nom" + n, false, text, photo, false, 1_000L * n, mentions,
                false);
    }

    private static EchoPost post(int n) {
        return post(n, ANA, "texte " + n, null, List.of());
    }

    private static EchoBook book(int count) {
        EchoBook book = new EchoBook();
        for (int i = 1; i <= count; i++) {
            book.add(post(i), 1_000);
        }
        return book;
    }

    private static List<Integer> ordre(List<EchoPost> posts) {
        return posts.stream().map(p -> (int) p.id().getLeastSignificantBits()).toList();
    }

    @Test
    void leFilVaDuPlusRecentAuPlusAncienEtSePageParCurseur() {
        EchoBook b = book(7);
        assertEquals(List.of(7, 6, 5), ordre(b.newestFirst(p -> true, null, 3)));
        assertEquals(List.of(4, 3, 2), ordre(b.newestFirst(p -> true, new UUID(100, 5), 3)));
        assertEquals(List.of(1), ordre(b.newestFirst(p -> true, new UUID(100, 2), 3)));
        assertEquals(List.of(), ordre(b.newestFirst(p -> true, new UUID(100, 1), 3)), "après la plus ancienne : rien");
        assertEquals(List.of(), ordre(b.newestFirst(p -> true, new UUID(100, 99), 3)), "un curseur inconnu ne rend rien");
        assertEquals(List.of(), ordre(b.newestFirst(p -> true, null, 0)));
    }

    @Test
    void lOrdreEstCeluiDeNaissanceMemeSiLHorlogeAReculé() {
        EchoBook b = new EchoBook();
        b.add(post(9, ANA, "récent", null, List.of()), 100);
        b.add(new EchoPost(new UUID(100, 1), ANA, "n", false, "né après, daté avant", null, false, 5L, List.of(), false),
                100);
        assertEquals(List.of(1, 9), ordre(b.newestFirst(p -> true, null, 5)));
    }

    @Test
    void lePlafondFaitTomberLesPlusAnciennesEtJamaisLaNouvelle() {
        EchoBook b = new EchoBook();
        for (int i = 1; i <= 3; i++) {
            assertTrue(b.add(post(i), 3).isEmpty());
        }
        b.setLike(new UUID(100, 1), BEN, true);
        List<EchoPost> tombees = b.add(post(4), 3);
        assertEquals(1, tombees.size());
        assertEquals(new UUID(100, 1), tombees.get(0).id());
        assertEquals(List.of(4, 3, 2), ordre(b.newestFirst(p -> true, null, 10)));
        assertEquals(0, b.likeCount(new UUID(100, 1)), "ses « j'aime » tombent avec elle");
        assertEquals(3, b.size());
    }

    @Test
    void unePublicationRetireeNeSeLitNullePart() {
        EchoBook b = book(3);
        UUID id = new UUID(100, 2);
        assertTrue(b.replace(b.get(id).orElseThrow().withRemoved(true)));
        assertEquals(List.of(3, 1), ordre(b.newestFirst(p -> true, null, 10)));
        assertTrue(b.visible(id).isEmpty());
        assertTrue(b.get(id).isPresent(), "gardée pour la modération");
    }

    @Test
    void lesMentionsEtMesPublicationsSeFiltrent() {
        EchoBook b = new EchoBook();
        b.add(post(1, ANA, "a", null, List.of(BEN)), 10);
        b.add(post(2, BEN, "b", null, List.of(ANA, CLE)), 10);
        b.add(post(3, CLE, "c", null, List.of()), 10);
        assertEquals(List.of(2), ordre(b.newestFirst(p -> p.mentions().contains(ANA), null, 10)));
        assertEquals(List.of(2, 1), ordre(b.newestFirst(p -> p.mentions().contains(BEN) || p.author().equals(BEN), null, 10)));
        assertEquals(List.of(1), ordre(b.newestFirst(p -> p.author().equals(ANA), null, 10)));
    }

    @Test
    void unJaimeDeuxFoisNEnFaitQuUnEtSeRetire() {
        EchoBook b = book(1);
        UUID id = new UUID(100, 1);
        assertTrue(b.setLike(id, BEN, true));
        assertFalse(b.setLike(id, BEN, true), "deux fois = un");
        assertEquals(1, b.likeCount(id));
        assertTrue(b.setLike(id, CLE, true));
        assertEquals(2, b.likeCount(id));
        assertTrue(b.liked(id, BEN));
        assertTrue(b.setLike(id, BEN, false));
        assertFalse(b.setLike(id, BEN, false), "retirer deux fois : rien de plus");
        assertEquals(1, b.likeCount(id));
        assertFalse(b.setLike(new UUID(100, 77), BEN, true), "pas sur une publication inconnue");
    }

    @Test
    void lesPhotosCiteesParDesPublicationsVisiblesNeSeBalaientPas() {
        EchoBook b = new EchoBook();
        UUID p1 = new UUID(7, 1);
        UUID p2 = new UUID(7, 2);
        b.add(post(1, ANA, "x", p1, List.of()), 10);
        b.add(post(2, ANA, "y", p2, List.of()), 10);
        assertEquals(java.util.Set.of(p1, p2), b.referencedPhotos());
        b.replace(b.get(new UUID(100, 2)).orElseThrow().withRemoved(true));
        assertEquals(java.util.Set.of(p1), b.referencedPhotos(), "retirée : ne retient plus sa photo");
        b.remove(new UUID(100, 1));
        assertTrue(b.referencedPhotos().isEmpty(), "supprimée : ne retient plus sa photo");
    }

    @Test
    void lesSuspensionsSeLevent() {
        EchoBook b = new EchoBook();
        b.suspend(ANA, 5_000);
        b.suspend(BEN, EchoRules.FOREVER);
        assertTrue(b.suspended(ANA, 4_999));
        assertFalse(b.suspended(ANA, 5_000));
        assertTrue(b.suspended(BEN, Long.MAX_VALUE - 5));
        assertFalse(b.suspended(CLE, 0));
        assertEquals(1, b.forgetEndedSuspensions(6_000), "la finie est oubliée, « toujours » reste");
        assertTrue(b.suspensionOf(ANA).isEmpty());
        assertTrue(b.lift(BEN));
        assertFalse(b.lift(BEN));
    }

    @Test
    void leQuotaOfficielRepartChaqueJour() {
        EchoBook b = new EchoBook();
        assertEquals(0, b.officialToday(20_000));
        b.noteOfficial(20_000);
        b.noteOfficial(20_000);
        assertEquals(2, b.officialToday(20_000));
        assertEquals(0, b.officialToday(20_001), "un autre jour : zéro");
        b.noteOfficial(20_001);
        assertEquals(1, b.officialToday(20_001));
        assertEquals(0, b.officialToday(20_000), "le jour d'avant n'est plus compté");
    }

    @Test
    void lesMentionsNonVuesSeCompteApresLInstantVu() {
        EchoBook b = new EchoBook();
        b.add(post(1, BEN, "a", null, List.of(ANA)), 10);
        b.add(post(2, BEN, "b", null, List.of(ANA)), 10);
        b.add(post(3, BEN, "c", null, List.of(CLE)), 10);
        assertEquals(2, b.mentionsAfter(ANA, b.mentionsSeen(ANA)));
        b.markMentionsSeen(ANA, 1_000L);
        assertEquals(1, b.mentionsAfter(ANA, b.mentionsSeen(ANA)), "celle de 1 000 est vue (strictement après)");
        b.markMentionsSeen(ANA, 500L);
        assertEquals(1_000L, b.mentionsSeen(ANA), "ne recule jamais");
        b.replace(b.get(new UUID(100, 2)).orElseThrow().withRemoved(true));
        assertEquals(0, b.mentionsAfter(ANA, b.mentionsSeen(ANA)), "une retirée ne compte pas");
    }

    @Test
    void leLivreSeRelitIdentique() {
        EchoBook b = new EchoBook();
        UUID photo = new UUID(7, 7);
        b.add(new EchoPost(new UUID(100, 1), ANA, "Ana", true, "Annonce\nde la mairie", photo, true, 12_345L,
                List.of(BEN, CLE), false), 10);
        b.add(post(2, BEN, "deux", null, List.of(ANA)), 10);
        b.add(post(3, CLE, "retirée", null, List.of()).withRemoved(true), 10);
        b.setLike(new UUID(100, 1), BEN, true);
        b.setLike(new UUID(100, 1), CLE, true);
        b.suspend(ANA, 9_999);
        b.suspend(BEN, EchoRules.FOREVER);
        b.markMentionsSeen(ANA, 77);
        b.markMentionsNoticed(ANA, 88);
        b.noteOfficial(5);
        EchoBook c = EchoBook.load(b.save(new CompoundTag()));
        assertEquals(3, c.size());
        EchoPost one = c.get(new UUID(100, 1)).orElseThrow();
        assertEquals("Annonce\nde la mairie", one.text());
        assertTrue(one.official());
        assertTrue(one.hasThumb());
        assertEquals(photo, one.photo());
        assertEquals(12_345L, one.at());
        assertEquals(List.of(BEN, CLE), one.mentions());
        assertEquals(ANA, one.author());
        assertEquals(2, c.likeCount(new UUID(100, 1)));
        assertTrue(c.liked(new UUID(100, 1), CLE));
        assertTrue(c.get(new UUID(100, 3)).orElseThrow().removed());
        assertEquals(List.of(2, 1), ordre(c.newestFirst(p -> true, null, 10)), "ordre de naissance gardé, retirée absente");
        assertTrue(c.suspended(ANA, 9_998));
        assertTrue(c.suspended(BEN, Long.MAX_VALUE - 1));
        assertEquals(77, c.mentionsSeen(ANA));
        assertEquals(88, c.mentionsNoticed(ANA));
        assertEquals(1, c.officialToday(5));
    }

    @Test
    void unDisqueAbimeNeFaitPasPlanter() {
        CompoundTag tag = new CompoundTag();
        ListTag posts = new ListTag();
        posts.add(new CompoundTag()); // sans identifiant
        CompoundTag bonne = new CompoundTag();
        bonne.putUUID("id", new UUID(100, 1));
        bonne.putUUID("author", ANA);
        bonne.putString("text", "x".repeat(5_000));
        ListTag mentions = new ListTag();
        mentions.add(new IntArrayTag(new int[] {1, 2})); // pas un identifiant
        mentions.add(net.minecraft.nbt.NbtUtils.createUUID(BEN));
        bonne.put("mentions", mentions);
        bonne.putLong("at", -50);
        posts.add(bonne);
        tag.put("posts", posts);
        ListTag susp = new ListTag();
        susp.add(new CompoundTag());
        tag.put("suspensions", susp);
        tag.putString("mentionsSeen", "pas une liste");
        EchoBook b = EchoBook.load(tag);
        assertEquals(1, b.size());
        EchoPost p = b.get(new UUID(100, 1)).orElseThrow();
        assertEquals(EchoBook.HARD_MAX_TEXT, p.text().length(), "texte ramené à la borne");
        assertEquals(List.of(BEN), p.mentions(), "l'entrée illisible est sautée");
        assertEquals(0L, p.at(), "jamais négatif");
        assertEquals(0, EchoBook.load(new CompoundTag()).size());
    }

    @Test
    void retirerUnePublicationLaCacheDeTousLesFilsEtLuiPrendSesJaimeEtSaPhoto() {
        EchoBook b = new EchoBook();
        UUID photo = new UUID(7, 7);
        b.add(post(1, ANA, "à retirer @Ben", photo, List.of(BEN)), 100);
        b.add(post(2, CLE, "reste", null, List.of(BEN)), 100);
        b.setLike(new UUID(100, 1), BEN, true);
        assertEquals(2, b.mentionsAfter(BEN, 0));
        EchoPost avant = b.retire(new UUID(100, 1)).orElseThrow();
        assertFalse(avant.removed(), "rendue telle qu'elle était");
        assertEquals(List.of(2), ordre(b.newestFirst(p -> true, null, 5)), "Tout");
        assertEquals(List.of(2), ordre(b.newestFirst(p -> p.mentions().contains(BEN), null, 5)), "Mentions");
        assertEquals(List.of(), ordre(b.newestFirst(p -> p.author().equals(ANA), null, 5)), "Mes publications");
        assertEquals(1, b.mentionsAfter(BEN, 0), "la mention retirée ne compte plus");
        assertTrue(b.visible(new UUID(100, 1)).isEmpty());
        assertTrue(b.get(new UUID(100, 1)).orElseThrow().removed(), "elle reste au livre, marquée");
        assertEquals(0, b.likeCount(new UUID(100, 1)), "ses « j'aime » partent");
        assertFalse(b.referencedPhotos().contains(photo), "elle ne retient plus sa photo");
        assertTrue(b.retire(new UUID(100, 1)).isEmpty(), "deux fois : rien");
        assertTrue(b.retire(new UUID(100, 99)).isEmpty(), "inconnue : rien");
        EchoBook relu = EchoBook.load(b.save(new CompoundTag()));
        assertTrue(relu.get(new UUID(100, 1)).orElseThrow().removed(), "le retrait tient après relance");
        assertEquals(List.of(2), ordre(relu.newestFirst(p -> true, null, 5)));
    }

    @Test
    void lesAvisDeRetraitSeGardentSeRemettentUneFoisEtSeRelisent() {
        EchoBook b = new EchoBook();
        assertEquals(0, b.takeRemovalNotices(ANA));
        b.addRemovalNotice(ANA);
        b.addRemovalNotice(ANA);
        b.addRemovalNotice(BEN);
        assertEquals(2, b.pendingRemovalNotices(ANA));
        EchoBook relu = EchoBook.load(b.save(new CompoundTag()));
        assertEquals(2, relu.pendingRemovalNotices(ANA));
        assertEquals(1, relu.pendingRemovalNotices(BEN));
        assertEquals(2, relu.takeRemovalNotices(ANA));
        assertEquals(0, relu.takeRemovalNotices(ANA), "remis une seule fois");
        assertEquals(1, relu.pendingRemovalNotices(BEN), "l'avis d'un autre reste");
    }

    @Test
    void lesAvisDeRetraitSontBornesEtUnDisqueAbimeNeFaitPasPlanter() {
        EchoBook b = new EchoBook();
        for (int i = 0; i < EchoBook.HARD_MAX_NOTICES + 50; i++) {
            b.addRemovalNotice(ANA);
        }
        assertEquals(EchoBook.HARD_MAX_NOTICES, b.pendingRemovalNotices(ANA), "le compte ne grandit plus");
        CompoundTag tag = new CompoundTag();
        ListTag notices = new ListTag();
        CompoundTag sansJoueur = new CompoundTag();
        sansJoueur.putInt("count", 3);
        notices.add(sansJoueur);
        CompoundTag negatif = new CompoundTag();
        negatif.putUUID("player", BEN);
        negatif.putInt("count", -4);
        notices.add(negatif);
        CompoundTag enorme = new CompoundTag();
        enorme.putUUID("player", CLE);
        enorme.putInt("count", Integer.MAX_VALUE);
        notices.add(enorme);
        tag.put("removalNotices", notices);
        EchoBook relu = EchoBook.load(tag);
        assertEquals(0, relu.pendingRemovalNotices(BEN));
        assertEquals(EchoBook.HARD_MAX_NOTICES, relu.pendingRemovalNotices(CLE));
        tag.putString("removalNotices", "pas une liste");
        assertEquals(0, EchoBook.load(tag).pendingRemovalNotices(CLE));
    }

    @Test
    void niTexteNiNomNiIdentifiantEntierDansUnToString() {
        EchoPost p = new EchoPost(new UUID(0x1234567890abcdefL, 1), ANA, "Secrete", false, "mot de passe: hunter2",
                null, false, 1, List.of(BEN), false);
        EchoBook b = new EchoBook();
        b.add(p, 10);
        for (String s : List.of(p.toString(), b.toString(),
                new EchoView(p.id(), "Secrete", false, "mot de passe: hunter2", null, false, 0, 3, false, true).toString())) {
            assertFalse(s.contains("hunter2"), s);
            assertFalse(s.contains("Secrete"), s);
            assertFalse(s.contains(p.id().toString()), s);
            assertFalse(s.contains(ANA.toString()), s);
        }
        assertTrue(p.toString().contains("12345678"), "huit premiers caractères de l'identifiant");
    }
}
