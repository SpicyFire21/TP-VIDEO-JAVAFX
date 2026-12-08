package fr.iutbm.generique;

/**
 * Mathématiques du défilement, sans aucune dépendance à OpenCV (donc facile à tester).
 *
 * <p>Repère : y = 0 en haut de l'image, y = frameHeight en bas. Au début du générique, le haut du
 * texte est juste sous l'image (y = frameHeight) ; il monte ensuite à vitesse constante :
 * <pre>    yHaut(t) = frameHeight - v * t</pre>
 * Le générique est terminé quand le bas du texte a quitté l'image par le haut :
 * <pre>    yHaut(t) + hauteurTexte <= 0   soit   t >= (frameHeight + hauteurTexte) / v</pre>
 */
public final class ScrollTimeline {

    private final int frameHeight;
    private final int contentHeight;
    private final double pixelsPerSecond;

    /**
     * @param frameHeight   hauteur d'une image de la vidéo (pixels)
     * @param contentHeight hauteur totale du texte rendu (pixels)
     * @param speedPercent  vitesse en % de la hauteur d'image par seconde
     */
    public ScrollTimeline(int frameHeight, int contentHeight, double speedPercent) {
        if (frameHeight <= 0 || contentHeight <= 0 || speedPercent <= 0) {
            throw new IllegalArgumentException("Hauteurs et vitesse doivent être strictement positives");
        }
        this.frameHeight = frameHeight;
        this.contentHeight = contentHeight;
        this.pixelsPerSecond = speedPercent / 100.0 * frameHeight;
    }

    /** Vitesse en pixels par seconde. */
    public double pixelsPerSecond() {
        return pixelsPerSecond;
    }

    /**
     * Position verticale du haut du texte.
     *
     * @param secondsSinceStart temps écoulé depuis le début du générique
     */
    public double topY(double secondsSinceStart) {
        return frameHeight - pixelsPerSecond * secondsSinceStart;
    }

    /** Durée nécessaire pour que tout le texte traverse l'image. */
    public double requiredDuration() {
        return (frameHeight + contentHeight) / pixelsPerSecond;
    }

    /** true si une partie du texte est visible à cette position. */
    public boolean isVisible(double topY) {
        return topY < frameHeight && topY + contentHeight > 0;
    }

    /**
     * Indice de la première image du générique, pour un générique qui occupe les
     * {@code durationSec} dernières secondes d'une vidéo de {@code totalFrames} images.
     */
    public static long firstCreditsFrame(long totalFrames, double fps, double durationSec) {
        long creditsFrames = Math.round(durationSec * fps);
        return Math.max(0L, totalFrames - creditsFrames);
    }
}
