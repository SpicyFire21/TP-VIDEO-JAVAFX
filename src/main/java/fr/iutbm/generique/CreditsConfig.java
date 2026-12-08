package fr.iutbm.generique;

import fr.iutbm.generique.VideoProcessingException;

import java.awt.Color;
import java.io.File;
import java.nio.file.Files;

/**
 * Ensemble des paramètres de rendu. Objet immuable : l'IHM (ou la ligne de commande)
 * le construit, le moteur ne fait que le lire.
 *
 * @param inputVideo    vidéo d'entrée
 * @param textFile      fichier texte (UTF-8 ou ISO-8859-1), une ligne du générique par ligne ;
 *                      une ligne commençant par "# " est un titre (plus grand, en gras)
 * @param outputFile    vidéo de sortie
 * @param speedPercent  vitesse de défilement en % de la hauteur d'image par seconde
 *                      (indépendant de la résolution de la vidéo)
 * @param fontSize      taille de police en pixels
 * @param fontName      police ("SansSerif", "Serif", "Monospaced", ou toute police installée)
 * @param textColor     couleur du texte au format "#RRGGBB"
 * @param perspective   true = effet de perspective, false = défilement droit
 * @param topWidthRatio largeur du haut du trapèze / largeur du bas (0.1 à 1) ; 1 = pas de convergence
 * @param horizon       position du haut du trapèze, en fraction de la hauteur d'image (0 à 0.6)
 * @param durationSec   durée du générique en secondes (les dernières de la vidéo) ;
 *                      0 = automatique (juste ce qu'il faut pour que tout le texte défile)
 * @param keepAudio     true = recopier la bande son de la vidéo d'origine (nécessite ffmpeg)
 */
public record CreditsConfig(
        File inputVideo,
        File textFile,
        File outputFile,
        double speedPercent,
        int fontSize,
        String fontName,
        String textColor,
        boolean perspective,
        double topWidthRatio,
        double horizon,
        double durationSec,
        boolean keepAudio) {

    public static final double DEFAULT_SPEED = 12.0;
    public static final int DEFAULT_FONT_SIZE = 40;
    public static final String DEFAULT_FONT = "SansSerif";
    public static final String DEFAULT_COLOR = "#FFE81F";
    public static final double DEFAULT_TOP_WIDTH = 0.35;
    public static final double DEFAULT_HORIZON = 0.10;

    /** Configuration avec les valeurs par défaut pour tous les réglages "secondaires". */
    public static CreditsConfig defaults(File input, File text, File output) {
        return new CreditsConfig(input, text, output, DEFAULT_SPEED, DEFAULT_FONT_SIZE, DEFAULT_FONT,
                DEFAULT_COLOR, false, DEFAULT_TOP_WIDTH, DEFAULT_HORIZON, 0.0, true);
    }

    /** Couleur du texte sous forme d'objet AWT. */
    public Color awtColor() {
        return Color.decode(textColor);
    }

    /**
     * Vérifie les paramètres et l'état du disque avant de commencer un traitement long.
     *
     * @throws VideoProcessingException avec un message compréhensible par un non-spécialiste
     */
    public void validate() throws VideoProcessingException {
        if (inputVideo == null || !inputVideo.isFile()) {
            throw new VideoProcessingException("Vidéo d'entrée introuvable : "
                    + (inputVideo == null ? "aucun fichier choisi" : inputVideo.getPath()));
        }
        if (!inputVideo.canRead()) {
            throw new VideoProcessingException("Vidéo d'entrée illisible (droits insuffisants) : " + inputVideo.getPath());
        }
        if (textFile == null || !textFile.isFile()) {
            throw new VideoProcessingException("Fichier texte du générique introuvable : "
                    + (textFile == null ? "aucun fichier choisi" : textFile.getPath()));
        }
        if (outputFile == null) {
            throw new VideoProcessingException("Aucun fichier de sortie choisi.");
        }
        if (sameFile(inputVideo, outputFile)) {
            throw new VideoProcessingException("Le fichier de sortie ne peut pas être la vidéo d'entrée.");
        }
        File parent = outputFile.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new VideoProcessingException("Impossible de créer le dossier de sortie : " + parent.getPath());
        }
        if (parent != null && !Files.isWritable(parent.toPath())) {
            throw new VideoProcessingException("Impossible d'écrire dans le dossier de sortie : " + parent.getPath());
        }
        if (outputFile.exists() && !outputFile.canWrite()) {
            throw new VideoProcessingException("Le fichier de sortie existe déjà et est protégé en écriture : "
                    + outputFile.getPath());
        }
        if (!(speedPercent > 0 && speedPercent <= 200)) {
            throw new VideoProcessingException("La vitesse doit être comprise entre 0 (exclu) et 200 % de la hauteur par seconde.");
        }
        if (fontSize < 8 || fontSize > 300) {
            throw new VideoProcessingException("La taille de police doit être comprise entre 8 et 300 pixels.");
        }
        if (topWidthRatio < 0.1 || topWidthRatio > 1.0) {
            throw new VideoProcessingException("La largeur relative du haut du générique doit être comprise entre 0,1 et 1.");
        }
        if (horizon < 0.0 || horizon > 0.6) {
            throw new VideoProcessingException("L'horizon doit être compris entre 0 et 0,6 (fraction de la hauteur).");
        }
        if (durationSec < 0) {
            throw new VideoProcessingException("La durée du générique ne peut pas être négative.");
        }
        try {
            Color.decode(textColor);
        } catch (NumberFormatException | NullPointerException e) {
            throw new VideoProcessingException("Couleur de texte invalide (attendu : #RRGGBB) : " + textColor);
        }
    }

    private static boolean sameFile(File a, File b) {
        try {
            return a.getCanonicalFile().equals(b.getCanonicalFile());
        } catch (java.io.IOException e) {
            return a.getAbsoluteFile().equals(b.getAbsoluteFile());
        }
    }
}
