package dev.oneforallsurvival.phone.echo;

import dev.oneforallsurvival.phone.photo.PhotoStore;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * Les vignettes des photos d'Écho (lot T5, tâche 2) : une image réduite (480 pixels de large au plus, 48 Kio au plus,
 * réglables) faite par le serveur à la publication, que le fil montre à la place de l'image entière. Tout le travail
 * d'image (lecture du fichier, réduction, écriture) passe par le fil des entrées-sorties des photos
 * ({@link PhotoStore.Engine#async}), jamais par le fil du serveur : au-delà de 1920 pixels de large, décoder entière
 * une photo prend de 55 à 120 ms (mesure de la tâche 0, F6), le décodage sous-échantillonné de 36 à 58 ms.
 *
 * <p>Les vignettes vivent dans {@code <dossier des photos>/echo-thumbs/<identifiant de la photo>.jpg} : nommées d'après
 * l'identifiant de la photo (jamais d'un nom venu d'un client), écrites par fichier temporaire puis renommage, hors de la
 * liste que le balayage des photos regarde. Aucune image dans un journal.
 */
public final class EchoThumbs {

    static final String FOLDER = "echo-thumbs";
    static final String EXTENSION = ".jpg";
    static final String TEMPORARY = ".tmp";
    /** La qualité JPEG de départ, puis descendue par pas jusqu'à tenir sous le plafond d'octets. */
    static final float QUALITY_START = 0.8f;
    static final float QUALITY_FLOOR = 0.3f;
    static final float QUALITY_STEP = 0.1f;
    /** Réductions de taille de dernier recours quand même la qualité plancher dépasse le plafond. */
    static final int MAX_SHRINKS = 4;

    private EchoThumbs() {}

    // ---------------------------------------------------------------------------------------------
    // L'image : pur, sans serveur
    // ---------------------------------------------------------------------------------------------

    /**
     * La vignette de cette photo JPEG : {@code width} pixels de large au plus (jamais agrandie), {@code maxBytes} octets
     * au plus. Le décodage est sous-échantillonné quand la photo fait au moins deux fois la largeur voulue.
     *
     * @throws IOException si l'image est illisible ou ne tient pas sous le plafond même réduite
     */
    public static byte[] make(byte[] jpeg, int width, int maxBytes) throws IOException {
        int target = Math.max(16, width);
        BufferedImage source = decode(jpeg, target);
        BufferedImage current = toRgb(source);
        while (current.getWidth() >= 2 * target) {
            current = scale(current, current.getWidth() / 2);
        }
        if (current.getWidth() > target) {
            current = scale(current, target);
        }
        for (int shrink = 0; shrink <= MAX_SHRINKS; shrink++) {
            for (float quality = QUALITY_START; quality >= QUALITY_FLOOR - 0.001f; quality -= QUALITY_STEP) {
                byte[] out = encode(current, quality);
                if (out.length <= maxBytes) {
                    return out;
                }
            }
            if (current.getWidth() <= 16) {
                break;
            }
            current = scale(current, Math.max(16, current.getWidth() * 3 / 4));
        }
        throw new IOException("vignette trop lourde");
    }

    private static BufferedImage decode(byte[] jpeg, int target) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(jpeg))) {
            Iterator<ImageReader> readers = in == null ? null : ImageIO.getImageReaders(in);
            if (readers == null || !readers.hasNext()) {
                throw new IOException("format inconnu");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int sub = Math.max(1, reader.getWidth(0) / (2 * target));
                ImageReadParam param = reader.getDefaultReadParam();
                if (sub > 1) {
                    param.setSourceSubsampling(sub, sub, 0, 0);
                }
                BufferedImage image = reader.read(0, param);
                if (image == null) {
                    throw new IOException("image vide");
                }
                return image;
            } finally {
                reader.dispose();
            }
        }
    }

    private static BufferedImage toRgb(BufferedImage image) {
        if (image.getType() == BufferedImage.TYPE_INT_RGB) {
            return image;
        }
        BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        try {
            g.drawImage(image, 0, 0, null);
        } finally {
            g.dispose();
        }
        return rgb;
    }

    private static BufferedImage scale(BufferedImage image, int newWidth) {
        int w = Math.max(1, newWidth);
        int h = Math.max(1, Math.round(image.getHeight() * (w / (float) image.getWidth())));
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(image, 0, 0, w, h, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    private static byte[] encode(BufferedImage image, float quality) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
                writer.setOutput(out);
                writer.write(null, new IIOImage(image, null, null), param);
            }
            return bytes.toByteArray();
        } finally {
            writer.dispose();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Les fichiers : sur le fil des entrées-sorties seulement
    // ---------------------------------------------------------------------------------------------

    /** Le dossier des vignettes, à côté des photos. */
    static Path directory(PhotoStore.Engine engine) {
        return engine.files().directory().resolve(FOLDER);
    }

    private static Path pathOf(Path directory, UUID photo) {
        return directory.resolve(photo + EXTENSION);
    }

    /**
     * Fait la vignette de cette photo et la range ; {@code done} reçoit vrai au tic suivant si elle est écrite, faux si
     * la photo est absente, illisible ou trop lourde, et rien n'est alors laissé sur le disque.
     */
    static void create(PhotoStore.Engine engine, UUID photo, int width, int maxBytes, Consumer<Boolean> done) {
        Path dir = directory(engine);
        int maxPhoto = engine.limits().maxBytes();
        boolean started = engine.async(() -> {
            Optional<byte[]> source = engine.files().read(photo, maxPhoto);
            if (source.isEmpty()) {
                return Boolean.FALSE;
            }
            try {
                write(dir, photo, make(source.get(), width, maxBytes));
                return Boolean.TRUE;
            } catch (IOException e) {
                return Boolean.FALSE;
            }
        }, ok -> done.accept(Boolean.TRUE.equals(ok)));
        if (!started) {
            done.accept(Boolean.FALSE);
        }
    }

    /** Lit la vignette ; {@code done} reçoit les octets au tic suivant, vides si elle n'existe pas. */
    static void read(PhotoStore.Engine engine, UUID photo, int maxBytes, Consumer<Optional<byte[]>> done) {
        Path path = pathOf(directory(engine), photo);
        boolean started = engine.async(() -> {
            try {
                if (!Files.isRegularFile(path) || Files.size(path) > maxBytes) {
                    return Optional.<byte[]>empty();
                }
                return Optional.of(Files.readAllBytes(path));
            } catch (IOException e) {
                return Optional.<byte[]>empty();
            }
        }, found -> done.accept(found == null ? Optional.empty() : found));
        if (!started) {
            done.accept(Optional.empty());
        }
    }

    /** Efface la vignette de cette photo (sur le fil des entrées-sorties, derrière ce qui est déjà lancé). */
    static void delete(PhotoStore.Engine engine, UUID photo) {
        Path path = pathOf(directory(engine), photo);
        engine.async(() -> {
            try {
                return Files.deleteIfExists(path);
            } catch (IOException e) {
                return Boolean.FALSE;
            }
        }, ignored -> { });
    }

    /**
     * Efface toute vignette que {@code keep} ne cite pas (fichiers restés d'un arrêt brutal ou d'une publication
     * tombée) ainsi que les temporaires ; {@code done} reçoit le nombre d'effacements, ou {@code null} s'il n'y a rien à faire.
     */
    static void sweep(PhotoStore.Engine engine, Set<UUID> keep, @Nullable Consumer<Integer> done) {
        Path dir = directory(engine);
        Set<UUID> kept = Set.copyOf(keep);
        boolean started = engine.async(() -> {
            int n = 0;
            if (!Files.isDirectory(dir)) {
                return 0;
            }
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
                for (Path p : stream) {
                    String name = p.getFileName().toString();
                    boolean stray = name.endsWith(TEMPORARY);
                    if (!stray && name.endsWith(EXTENSION)) {
                        try {
                            UUID id = UUID.fromString(name.substring(0, name.length() - EXTENSION.length()));
                            stray = !kept.contains(id) || !id.toString().equals(name.substring(0, name.length()
                                    - EXTENSION.length()));
                        } catch (IllegalArgumentException e) {
                            stray = true;
                        }
                    }
                    if (stray && Files.deleteIfExists(p)) {
                        n++;
                    }
                }
            } catch (IOException e) {
                return n;
            }
            return n;
        }, count -> {
            if (done != null) {
                done.accept(count == null ? 0 : count);
            }
        });
        if (!started && done != null) {
            done.accept(0);
        }
    }

    /** Les identifiants dont une vignette existe (essais : lecture directe, hors fil de jeu). */
    static Set<UUID> present(PhotoStore.Engine engine) {
        Set<UUID> out = new HashSet<>();
        Path dir = directory(engine);
        if (!Files.isDirectory(dir)) {
            return out;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*" + EXTENSION)) {
            for (Path p : stream) {
                String name = p.getFileName().toString();
                try {
                    out.add(UUID.fromString(name.substring(0, name.length() - EXTENSION.length())));
                } catch (IllegalArgumentException ignored) {
                    // Pas une vignette.
                }
            }
        } catch (IOException e) {
            return out;
        }
        return out;
    }

    private static void write(Path dir, UUID photo, byte[] jpeg) throws IOException {
        Files.createDirectories(dir);
        Path target = pathOf(dir, photo);
        Path temporary = dir.resolve(photo + EXTENSION + TEMPORARY);
        try {
            Files.write(temporary, jpeg);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
