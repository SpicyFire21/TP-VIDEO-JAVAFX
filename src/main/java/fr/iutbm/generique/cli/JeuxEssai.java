package fr.iutbm.generique.cli;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import fr.iutbm.generique.AudioMuxer;
import fr.iutbm.generique.CreditsConfig;
import fr.iutbm.generique.OpenCvLoader;
import fr.iutbm.generique.ProgressListener;
import fr.iutbm.generique.RenderResult;
import fr.iutbm.generique.VideoProcessingException;
import fr.iutbm.generique.VideoProcessor;

/**
 * Jeux d'essai du sujet, exécutables depuis l'IDE (classe avec un main, sans argument).
 * Lit les fichiers de {@code samples/} et écrit les résultats dans {@code out/}.
 * Les vidéos de test sont fournies ; pour les recréer, voir les commandes ffmpeg du README.
 */
public final class JeuxEssai {

    private static int failures = 0;

    private JeuxEssai() {
    }

    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true");
        OpenCvLoader.load();
        File samples = new File("samples");
        File out = new File("out");
        out.mkdirs();

        File avecAudio = new File(samples, "test-audio.mp4");
        File sansAudio = new File(samples, "test.mp4");
        File texte1 = new File(samples, "generique1.txt");
        File texte2 = new File(samples, "generique2.txt");

        // vitesse élevée et police réduite : tout le texte défile pendant les 5 s de la vidéo de test
        run("1. Droit + bande son", cfg(avecAudio, texte1, new File(out, "1-droit-audio.mp4"), false, true), true);
        run("2. Perspective + bande son", cfg(avecAudio, texte1, new File(out, "2-perspective-audio.mp4"), true, true), true);
        run("3. Source sans piste audio (audio demandé)", cfg(sansAudio, texte2, new File(out, "3-sans-audio.mp4"), false, true), false);
        run("4. Perspective, 2e texte, audio non demandé", cfg(avecAudio, texte2, new File(out, "4-perspective-muet.mp4"), true, false), false);

        System.out.println("== 5. Vidéo absente (doit échouer proprement)");
        try {
            new VideoProcessor().process(cfg(new File(samples, "absente.mp4"), texte1, new File(out, "5.mp4"), false, true),
                    ProgressListener.NONE);
            fail("aurait dû échouer");
        } catch (VideoProcessingException e) {
            System.out.println("  OK : " + e.getMessage());
        }

        System.out.println(failures == 0 ? "Tous les essais sont passés." : failures + " essai(s) en échec.");
    }

    private static CreditsConfig cfg(File in, File text, File outFile, boolean perspective, boolean audio) {
        return new CreditsConfig(in, text, outFile, 80, 24, CreditsConfig.DEFAULT_FONT, CreditsConfig.DEFAULT_COLOR,
                perspective, CreditsConfig.DEFAULT_TOP_WIDTH, CreditsConfig.DEFAULT_HORIZON, 0, audio);
    }

    private static void run(String name, CreditsConfig config, boolean audioExpected) {
        System.out.println("== " + name);
        try {
            RenderResult r = new VideoProcessor().process(config, ProgressListener.NONE);
            List<String> problems = new ArrayList<>();
            if (!r.output().isFile() || r.output().length() == 0) {
                problems.add("fichier de sortie absent");
            }
            if (AudioMuxer.isFfmpegAvailable() && AudioMuxer.hasAudioTrack(r.output()) != audioExpected) {
                problems.add("audio " + (audioExpected ? "attendu mais absent" : "présent alors qu'il ne devait pas l'être"));
            }
            r.warnings().forEach(w -> System.out.println("  Attention : " + w));
            if (problems.isEmpty()) {
                System.out.println("  OK : " + r.output().getPath() + " (" + r.creditsFrames() + " images avec générique)");
            } else {
                fail(String.join(", ", problems));
            }
        } catch (VideoProcessingException e) {
            fail(e.getMessage());
        }
    }

    private static void fail(String message) {
        failures++;
        System.out.println("  ECHEC : " + message);
    }
}
