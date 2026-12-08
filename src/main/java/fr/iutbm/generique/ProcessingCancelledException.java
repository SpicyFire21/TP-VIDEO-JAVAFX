package fr.iutbm.generique;

import fr.iutbm.generique.VideoProcessingException;

/** Levée quand l'utilisateur annule le traitement en cours. */
public class ProcessingCancelledException extends VideoProcessingException {

    private static final long serialVersionUID = 1L;

    public ProcessingCancelledException() {
        super("Traitement annulé par l'utilisateur.");
    }
}
