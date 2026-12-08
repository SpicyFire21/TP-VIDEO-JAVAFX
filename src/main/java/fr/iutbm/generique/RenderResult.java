package fr.iutbm.generique;

import java.io.File;
import java.util.List;

/**
 * Résultat d'un traitement réussi.
 *
 * @param output        vidéo produite
 * @param width         largeur des images
 * @param height        hauteur des images
 * @param fps           images par seconde
 * @param totalFrames   nombre d'images écrites
 * @param creditsFrames nombre d'images contenant le générique
 * @param audioKept     true si la bande son d'origine a été conservée
 * @param warnings      remarques pour l'utilisateur (générique tronqué, ffmpeg absent, pas d'audio...)
 */
public record RenderResult(File output, int width, int height, double fps, long totalFrames,
                           long creditsFrames, boolean audioKept, List<String> warnings) {
}
