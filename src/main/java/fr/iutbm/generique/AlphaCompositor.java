package fr.iutbm.generique;

import java.util.List;

import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.MatOfInt;

/**
 * Incruste une couche BGRA (couleurs pré-multipliées par l'alpha) sur une image BGR.
 *
 * <p>Avec des couleurs pré-multipliées, la formule du mélange est simplement
 * <pre>    sortie = image x (1 - alpha) + couche</pre>
 * Tout se fait en 8 bits avec des opérations OpenCV (pas de boucle Java sur les pixels).
 * Les matrices de travail sont allouées une seule fois et réutilisées à chaque image.
 */
public final class AlphaCompositor implements AutoCloseable {

    // (canal source, canal destination) : B,G,R vers 'bgr' (canaux 0-2) ; A trois fois vers 'alpha3' (canaux 3-5)
    private static final MatOfInt FROM_TO = new MatOfInt(0, 0, 1, 1, 2, 2, 3, 3, 3, 4, 3, 5);

    private final Mat bgr;
    private final Mat alpha3;
    private final Mat tmp;

    public AlphaCompositor(int width, int height) {
        bgr = new Mat(height, width, CvType.CV_8UC3);
        alpha3 = new Mat(height, width, CvType.CV_8UC3);
        tmp = new Mat(height, width, CvType.CV_8UC3);
    }

    /**
     * @param frame image BGR 8 bits, modifiée en place
     * @param layer couche BGRA 8 bits de même taille, couleurs pré-multipliées
     */
    public void blend(Mat frame, Mat layer) {
        Core.mixChannels(List.of(layer), List.of(bgr, alpha3), FROM_TO);
        Core.bitwise_not(alpha3, alpha3);                  // 255 - alpha, sur 3 canaux
        Core.multiply(frame, alpha3, tmp, 1.0 / 255.0);    // image x (1 - alpha)
        Core.add(tmp, bgr, frame);                         // + couleur pré-multipliée du texte
    }

    @Override
    public void close() {
        bgr.release();
        alpha3.release();
        tmp.release();
    }
}
