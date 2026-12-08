package fr.iutbm.generique;

/**
 * Erreur "métier" du traitement vidéo. Le message est écrit pour être affiché tel quel
 * à l'utilisateur (fichier absent, vidéo illisible, codec indisponible, sortie impossible...).
 */
public class VideoProcessingException extends Exception {

    private static final long serialVersionUID = 1L;

    public VideoProcessingException(String message) {
        super(message);
    }

    public VideoProcessingException(String message, Throwable cause) {
        super(message, cause);
    }
}
