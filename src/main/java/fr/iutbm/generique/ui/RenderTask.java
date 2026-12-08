package fr.iutbm.generique.ui;

import fr.iutbm.generique.CreditsConfig;
import fr.iutbm.generique.ProgressListener;
import fr.iutbm.generique.RenderResult;
import fr.iutbm.generique.VideoProcessor;
import javafx.concurrent.Task;

/**
 * Exécute le traitement dans un thread d'arrière-plan pour que la fenêtre JavaFX reste réactive.
 * {@link Task} fournit la progression, le message d'état et l'annulation ; l'IHM s'y abonne
 * (propriétés liées, gestionnaires onSucceeded / onFailed / onCancelled) et JavaFX réexécute ces
 * réactions sur le thread graphique.
 */
public final class RenderTask extends Task<RenderResult> {

    private final CreditsConfig config;

    public RenderTask(CreditsConfig config) {
        this.config = config;
    }

    @Override
    protected RenderResult call() throws Exception {
        ProgressListener listener = new ProgressListener() {
            @Override
            public void onProgress(long done, long total, String message) {
                updateMessage(message);
                updateProgress(done, Math.max(total, 1));
            }

            @Override
            public boolean isCancelled() {
                return RenderTask.this.isCancelled();
            }
        };
        return new VideoProcessor().process(config, listener);
    }
}
