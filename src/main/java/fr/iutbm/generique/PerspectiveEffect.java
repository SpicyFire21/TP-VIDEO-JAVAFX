package fr.iutbm.generique;

import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.MatOfPoint2f;
import org.opencv.core.Point;
import org.opencv.imgproc.Imgproc;

/**
 * Effet de perspective "Star Wars" : le rectangle de l'image est transformé en trapèze dont le
 * haut est plus étroit que le bas, ce qui simule un texte qui s'éloigne vers l'horizon.
 *
 * <p>Les quatre points source sont les coins de l'image ; les quatre points destination sont
 * <pre>
 *   (inset, hautY)  (largeur - inset, hautY)        ← bord "lointain", rétréci
 *   (0, hauteur)    (largeur, hauteur)               ← bord "proche", pleine largeur
 * </pre>
 * avec {@code inset = largeur * (1 - topWidthRatio) / 2} et {@code hautY = hauteur * horizon}.
 * {@link Imgproc#getPerspectiveTransform} calcule l'homographie 3x3 correspondante, que
 * {@link Imgproc#warpPerspective} applique à chaque image du générique.
 *
 * <p>Pour un défilement fluide (au sous-pixel), la translation de défilement est intégrée dans la
 * même matrice : M = P x T(y), où T translate le texte et P est la perspective. Le texte est ainsi
 * rééchantillonné une seule fois par image.
 */
public final class PerspectiveEffect {

    private final Mat base; // matrice 3x3 de type CV_64F

    private PerspectiveEffect(Mat base) {
        this.base = base;
    }

    /** Défilement droit : la perspective est la matrice identité. */
    public static PerspectiveEffect none() {
        return new PerspectiveEffect(Mat.eye(3, 3, CvType.CV_64F));
    }

    /**
     * @param width         largeur de l'image de la vidéo
     * @param height        hauteur de l'image de la vidéo
     * @param topWidthRatio largeur du haut / largeur du bas du trapèze (0.1 à 1)
     * @param horizon       position du haut du trapèze, en fraction de la hauteur (0 à 0.6)
     */
    public static PerspectiveEffect trapezoid(int width, int height, double topWidthRatio, double horizon) {
        double inset = width * (1.0 - topWidthRatio) / 2.0;
        double topY = height * horizon;

        MatOfPoint2f src = new MatOfPoint2f(
                new Point(0, 0), new Point(width, 0),
                new Point(width, height), new Point(0, height));
        MatOfPoint2f dst = new MatOfPoint2f(
                new Point(inset, topY), new Point(width - inset, topY),
                new Point(width, height), new Point(0, height));

        Mat transform = Imgproc.getPerspectiveTransform(src, dst);
        src.release();
        dst.release();
        return new PerspectiveEffect(transform);
    }

    /**
     * Matrice complète pour une position de défilement donnée : M = P x T(yTop).
     * L'appelant doit libérer la matrice retournée.
     *
     * @param yTop position verticale du haut du texte dans l'image (pixels, peut être fractionnaire)
     */
    public Mat matrixFor(double yTop) {
        Mat translation = Mat.eye(3, 3, CvType.CV_64F);
        translation.put(1, 2, yTop);
        Mat result = new Mat();
        Core.gemm(base, translation, 1.0, new Mat(), 0.0, result);
        translation.release();
        return result;
    }

    public void release() {
        base.release();
    }
}
