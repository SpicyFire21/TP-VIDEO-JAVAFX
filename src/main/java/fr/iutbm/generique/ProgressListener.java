package fr.iutbm.generique;

/**
 * Lien entre le moteur (indépendant de l'IHM) et l'interface : le moteur signale sa
 * progression et demande régulièrement s'il doit s'arrêter.
 */
public interface ProgressListener {

    /** Écouteur qui ne fait rien (utile pour la ligne de commande et les tests). */
    ProgressListener NONE = (done, total, message) -> { };

    /**
     * @param done    nombre d'images déjà traitées
     * @param total   nombre total d'images
     * @param message état lisible par l'utilisateur
     */
    void onProgress(long done, long total, String message);

    /** @return true si l'utilisateur a demandé l'annulation. */
    default boolean isCancelled() {
        return false;
    }
}
