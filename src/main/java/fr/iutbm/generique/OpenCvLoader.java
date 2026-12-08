package fr.iutbm.generique;

import org.opencv.core.Core;

/**
 * Charge la bibliothèque native d'OpenCV, quelle que soit l'installation :
 * <ol>
 *   <li>jar "openpnp" (natives embarquées), s'il est présent dans lib/ ;</li>
 *   <li>sinon installation classique : {@code System.loadLibrary("opencv_java4xx")}, la bibliothèque
 *       devant se trouver dans {@code -Djava.library.path=...} (option VM de la configuration d'exécution, voir README).</li>
 * </ol>
 */
public final class OpenCvLoader {

    private OpenCvLoader() {
    }

    public static void load() {
        try {
            Class.forName("nu.pattern.OpenCV").getMethod("loadLocally").invoke(null);
            return;
        } catch (ReflectiveOperationException | LinkageError e) {
            // pas de jar openpnp : on essaie le chargement classique
        }
        try {
            System.loadLibrary(Core.NATIVE_LIBRARY_NAME);
        } catch (UnsatisfiedLinkError e) {
            throw new IllegalStateException("Bibliothèque native OpenCV introuvable (" + Core.NATIVE_LIBRARY_NAME
                    + "). Indiquez son dossier dans OPENCV_NATIVE_DIR (voir README).", e);
        }
    }
}
