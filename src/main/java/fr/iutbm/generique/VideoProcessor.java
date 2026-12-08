package fr.iutbm.generique;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import fr.iutbm.generique.VideoProcessingException;
import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.Scalar;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;
import org.opencv.videoio.VideoCapture;
import org.opencv.videoio.VideoWriter;
import org.opencv.videoio.Videoio;

/**
 * Moteur de traitement : lit la vidéo image par image, incruste le générique sur les dernières
 * secondes et écrit le résultat. Cette classe ne dépend ni de JavaFX ni de la ligne de commande :
 * elle peut donc être appelée depuis une tâche d'arrière-plan (IHM) ou depuis un simple main.
 *
 * <p>Les bibliothèques natives d'OpenCV doivent avoir été chargées avant
 * ({@code nu.pattern.OpenCV.loadLocally()}).
 *
 * <p>Déroulement :
 * <ol>
 *   <li>validation des paramètres, lecture du texte ;</li>
 *   <li>ouverture de la vidéo ({@link VideoCapture}), lecture des propriétés ;</li>
 *   <li>rendu unique de la bande de texte ({@link CreditsRenderer}) ;</li>
 *   <li>boucle sur les images : à partir de la première image du générique, calcul de la position
 *       ({@link ScrollTimeline}), déformation éventuelle ({@link PerspectiveEffect}) et incrustation
 *       ({@link AlphaCompositor}) ; écriture dans une vidéo temporaire ({@link VideoWriter}) ;</li>
 *   <li>assemblage final avec l'audio ({@link AudioMuxer}) et suppression du fichier temporaire.</li>
 * </ol>
 */
public final class VideoProcessor {

    private static final Scalar TRANSPARENT = new Scalar(0, 0, 0, 0);

    public fr.iutbm.generique.RenderResult process(fr.iutbm.generique.CreditsConfig config, fr.iutbm.generique.ProgressListener listener) throws VideoProcessingException {
        config.validate();
        List<String> warnings = new ArrayList<>();
        List<String> lines = fr.iutbm.generique.CreditsRenderer.readLines(config.textFile());

        listener.onProgress(0, 1, "Ouverture de la vidéo…");
        VideoCapture capture = new VideoCapture(config.inputVideo().getAbsolutePath());
        VideoWriter writer = null;
        Path tempVideo = null;
        Mat frame = new Mat();
        Mat strip = null;
        Mat layer = null;
        fr.iutbm.generique.PerspectiveEffect effect = null;
        fr.iutbm.generique.AlphaCompositor compositor = null;

        try {
            if (!capture.isOpened()) {
                throw new VideoProcessingException("Impossible d'ouvrir la vidéo (fichier corrompu ou format/codec "
                        + "non pris en charge) : " + config.inputVideo().getPath());
            }

            // --- Propriétés de la vidéo ---------------------------------------------------------
            double fps = capture.get(Videoio.CAP_PROP_FPS);
            long totalFrames = Math.round(capture.get(Videoio.CAP_PROP_FRAME_COUNT));
            if (Double.isNaN(fps) || fps < 1e-3) {
                throw new VideoProcessingException("Fréquence d'images de la vidéo inconnue ou invalide.");
            }
            if (totalFrames <= 0) {
                throw new VideoProcessingException("Impossible de déterminer le nombre d'images de la vidéo.");
            }
            // La taille réelle est lue sur la première image (les propriétés peuvent ignorer la rotation).
            if (!capture.read(frame) || frame.empty()) {
                throw new VideoProcessingException("La vidéo ne contient aucune image lisible.");
            }
            final int width = frame.cols();
            final int height = frame.rows();
            final Size frameSize = new Size(width, height);

            // --- Texte et chronologie -----------------------------------------------------------
            strip = fr.iutbm.generique.CreditsRenderer.renderStrip(lines, width, config.fontName(), config.fontSize(), config.awtColor());
            fr.iutbm.generique.ScrollTimeline timeline = new fr.iutbm.generique.ScrollTimeline(height, strip.rows(), config.speedPercent());

            double videoDuration = totalFrames / fps;
            double required = timeline.requiredDuration();
            double wanted = config.durationSec() > 0 ? config.durationSec() : required;
            double duration = Math.min(wanted, videoDuration);
            if (duration < required - 0.05) {
                warnings.add(String.format(Locale.ROOT,
                        "Le générique dure %.1f s alors que le texte a besoin de %.1f s à cette vitesse : "
                                + "il ne défilera pas en entier. Augmentez la vitesse, réduisez la police ou le texte.",
                        duration, required));
            }
            long firstCreditsFrame = fr.iutbm.generique.ScrollTimeline.firstCreditsFrame(totalFrames, fps, duration);

            effect = config.perspective()
                    ? fr.iutbm.generique.PerspectiveEffect.trapezoid(width, height, config.topWidthRatio(), config.horizon())
                    : fr.iutbm.generique.PerspectiveEffect.none();
            layer = new Mat(height, width, CvType.CV_8UC4);
            compositor = new fr.iutbm.generique.AlphaCompositor(width, height);

            // --- Vidéo temporaire sans audio ----------------------------------------------------
            try {
                tempVideo = Files.createTempFile("generique-", ".mp4");
            } catch (IOException e) {
                throw new VideoProcessingException("Impossible de créer un fichier temporaire.", e);
            }
            int fourcc = VideoWriter.fourcc('m', 'p', '4', 'v');
            writer = new VideoWriter(tempVideo.toString(), fourcc, fps, frameSize, true);
            if (!writer.isOpened()) {
                throw new VideoProcessingException("Impossible de créer la vidéo de sortie : le codec MPEG-4 (mp4v) "
                        + "n'est pas disponible dans cette installation d'OpenCV.");
            }

            listener.onProgress(0, totalFrames, String.format(Locale.ROOT,
                    "Vidéo %dx%d, %.2f images/s, %d images — générique sur les %.1f dernières secondes",
                    width, height, fps, totalFrames, duration));

            // --- Boucle principale --------------------------------------------------------------
            long index = 0;
            long creditsFrames = 0;
            boolean hasFrame = true; // 'frame' contient déjà l'image 0
            while (hasFrame) {
                if (listener.isCancelled()) {
                    throw new fr.iutbm.generique.ProcessingCancelledException();
                }
                if (frame.cols() != width || frame.rows() != height) {
                    Imgproc.resize(frame, frame, frameSize);   // sécurité : taille constante pour le writer
                }
                if (index >= firstCreditsFrame) {
                    double seconds = (index - firstCreditsFrame) / fps;
                    double top = timeline.topY(seconds);
                    if (timeline.isVisible(top)) {
                        Mat m = effect.matrixFor(top);
                        Imgproc.warpPerspective(strip, layer, m, frameSize, Imgproc.INTER_LINEAR,
                                Core.BORDER_CONSTANT, TRANSPARENT);
                        m.release();
                        compositor.blend(frame, layer);
                    }
                    creditsFrames++;
                }
                writer.write(frame);
                index++;
                if (index % 5 == 0) {
                    listener.onProgress(index, Math.max(totalFrames, index), "Image " + index + " / " + totalFrames);
                }
                hasFrame = capture.read(frame) && !frame.empty();
            }
            writer.release();
            writer = null;
            capture.release();

            // --- Assemblage final avec l'audio --------------------------------------------------
            listener.onProgress(totalFrames, totalFrames, "Assemblage final (ffmpeg)…");
            fr.iutbm.generique.AudioMuxer.MuxResult mux = fr.iutbm.generique.AudioMuxer.finalizeVideo(tempVideo.toFile(), config.inputVideo(),
                    config.outputFile(), config.keepAudio());
            warnings.addAll(mux.warnings());

            listener.onProgress(totalFrames, totalFrames, "Terminé");
            return new fr.iutbm.generique.RenderResult(config.outputFile(), width, height, fps, index, creditsFrames,
                    mux.audioKept(), warnings);
        } finally {
            if (writer != null) {
                writer.release();
            }
            capture.release();
            frame.release();
            if (strip != null) {
                strip.release();
            }
            if (layer != null) {
                layer.release();
            }
            if (effect != null) {
                effect.release();
            }
            if (compositor != null) {
                compositor.close();
            }
            if (tempVideo != null) {
                try {
                    Files.deleteIfExists(tempVideo);
                } catch (IOException ignored) {
                    // fichier temporaire : sera nettoyé par le système
                }
            }
        }
    }
}
