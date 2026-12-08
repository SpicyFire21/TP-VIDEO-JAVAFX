package fr.iutbm.generique;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.File;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import fr.iutbm.generique.VideoProcessingException;
import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.MatOfInt;

/**
 * Transforme le fichier texte en une grande image "bande de texte" (largeur de la vidéo, hauteur
 * suffisante pour tout le texte), rendue une seule fois. Il suffira ensuite de la déplacer à chaque
 * image de la vidéo.
 *
 * <p>Le rendu typographique est fait avec Java 2D (BufferedImage + Graphics2D) : anti-crénelage,
 * polices système, accents... bien plus simple et plus propre que {@code Imgproc.putText}.
 * La BufferedImage (ABGR pré-multiplié) est ensuite copiée dans un {@link Mat} OpenCV BGRA.
 */
public final class CreditsRenderer {

    /** Les lignes commençant par ce préfixe sont des titres. */
    public static final String TITLE_PREFIX = "# ";
    /** Limite de hauteur : warpPerspective travaille avec des coordonnées entières 16 bits. */
    public static final int MAX_STRIP_HEIGHT = 30000;

    private static final double TITLE_SCALE = 1.4;
    private static final double LINE_SPACING = 1.25;
    private static final double MAX_TEXT_WIDTH_RATIO = 0.9;

    private CreditsRenderer() {
    }

    /**
     * Lit le fichier texte. L'encodage UTF-8 est essayé en premier, puis ISO-8859-1 (fichiers
     * créés avec le Bloc-notes de Windows). Les lignes vides finales sont ignorées.
     */
    public static List<String> readLines(File file) throws VideoProcessingException {
        List<String> lines;
        try {
            lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        } catch (CharacterCodingException e) {
            try {
                lines = Files.readAllLines(file.toPath(), StandardCharsets.ISO_8859_1);
            } catch (IOException e2) {
                throw new VideoProcessingException("Impossible de lire le fichier texte : " + file.getPath(), e2);
            }
        } catch (IOException e) {
            throw new VideoProcessingException("Impossible de lire le fichier texte : " + file.getPath(), e);
        }

        lines = new ArrayList<>(lines);
        if (!lines.isEmpty() && lines.get(0).startsWith("﻿")) {   // BOM UTF-8
            lines.set(0, lines.get(0).substring(1));
        }
        while (!lines.isEmpty() && lines.get(lines.size() - 1).isBlank()) {
            lines.remove(lines.size() - 1);
        }
        if (lines.isEmpty()) {
            throw new VideoProcessingException("Le fichier texte est vide : " + file.getPath());
        }
        return lines;
    }

    /**
     * Rend le texte dans une image BGRA (couleurs pré-multipliées par l'alpha).
     *
     * @param lines    lignes du générique
     * @param width    largeur de la bande (= largeur de la vidéo)
     * @param fontName nom de police
     * @param fontSize taille en pixels
     * @param color    couleur du texte
     * @return une matrice CV_8UC4 que l'appelant doit libérer
     */
    public static Mat renderStrip(List<String> lines, int width, String fontName, int fontSize, Color color)
            throws VideoProcessingException {
        Font body = new Font(fontName, Font.PLAIN, fontSize);
        Font title = body.deriveFont(Font.BOLD, (float) (fontSize * TITLE_SCALE));
        int maxTextWidth = (int) (width * MAX_TEXT_WIDTH_RATIO);

        // 1) Mise en page : on mesure tout pour connaître la hauteur totale
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pg = probe.createGraphics();
        applyHints(pg);

        List<PlacedLine> layout = new ArrayList<>();
        int y = fontSize; // marge en haut
        for (String raw : lines) {
            boolean isTitle = raw.startsWith(TITLE_PREFIX);
            String text = (isTitle ? raw.substring(TITLE_PREFIX.length()) : raw).strip();
            Font font = isTitle ? title : body;
            FontMetrics fm = pg.getFontMetrics(font);
            int lineHeight = (int) Math.ceil(fm.getHeight() * LINE_SPACING);
            if (text.isEmpty()) {
                y += lineHeight; // ligne vide = espace
                continue;
            }
            for (String part : wrap(text, fm, maxTextWidth)) {
                layout.add(new PlacedLine(part, font, y + fm.getAscent()));
                y += lineHeight;
            }
        }
        pg.dispose();

        int height = y + fontSize; // marge en bas
        if (height > MAX_STRIP_HEIGHT) {
            throw new VideoProcessingException("Le texte est trop long pour cette taille de police ("
                    + height + " px de haut, maximum " + MAX_STRIP_HEIGHT + "). Réduisez la police ou le texte.");
        }

        // 2) Dessin
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_4BYTE_ABGR_PRE);
        Graphics2D g = img.createGraphics();
        applyHints(g);
        g.setColor(color);
        for (PlacedLine line : layout) {
            g.setFont(line.font());
            int x = (width - g.getFontMetrics().stringWidth(line.text())) / 2; // centré
            g.drawString(line.text(), x, line.baseline());
        }
        g.dispose();

        return toBgraMat(img);
    }

    /** Copie une BufferedImage ABGR dans une Mat BGRA (ordre des canaux d'OpenCV). */
    private static Mat toBgraMat(BufferedImage img) {
        byte[] data = ((DataBufferByte) img.getRaster().getDataBuffer()).getData();
        Mat abgr = new Mat(img.getHeight(), img.getWidth(), CvType.CV_8UC4);
        abgr.put(0, 0, data);

        Mat bgra = new Mat(abgr.rows(), abgr.cols(), CvType.CV_8UC4);
        // ABGR -> BGRA : B(1)->0, G(2)->1, R(3)->2, A(0)->3
        Core.mixChannels(List.of(abgr), List.of(bgra), new MatOfInt(1, 0, 2, 1, 3, 2, 0, 3));
        abgr.release();
        return bgra;
    }

    private static void applyHints(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }

    /** Retour à la ligne automatique aux espaces pour que le texte tienne dans l'image. */
    static List<String> wrap(String text, FontMetrics fm, int maxWidth) {
        List<String> out = new ArrayList<>();
        String current = "";
        for (String word : text.split("\\s+")) {
            String candidate = current.isEmpty() ? word : current + " " + word;
            if (!current.isEmpty() && fm.stringWidth(candidate) > maxWidth) {
                out.add(current);
                current = word;
            } else {
                current = candidate;
            }
        }
        if (!current.isEmpty()) {
            out.add(current);
        }
        return out;
    }

    private record PlacedLine(String text, Font font, int baseline) {
    }
}
