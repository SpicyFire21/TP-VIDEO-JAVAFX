package fr.iutbm.generique;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Étape de <em>remux</em> avec ffmpeg : OpenCV ne gère pas l'audio, il produit donc une vidéo
 * temporaire muette ; ffmpeg recopie ensuite la piste audio de la vidéo originale (et ré-encode
 * l'image en H.264, plus portable que le MPEG-4 produit par OpenCV).
 *
 * <p>Commande de principe (voir l'annexe du sujet) :
 * <pre>
 * ffmpeg -y -i muette.mp4 -i originale.mp4 -map 0:v:0 -map 1:a? -c:v ... -c:a copy -shortest finale.mp4
 * </pre>
 * Le "?" de {@code 1:a?} évite l'échec quand la vidéo d'origine n'a pas de piste audio.
 *
 * <p>ffmpeg est cherché dans le PATH, ou via la propriété système {@code ffmpeg.path}, ou via la
 * variable d'environnement {@code FFMPEG_PATH}.
 */
public final class AudioMuxer {

    /**
     * @param ffmpegUsed true si ffmpeg a produit le fichier final
     * @param audioKept  true si la bande son a été recopiée
     * @param warnings   remarques à montrer à l'utilisateur (peut être vide)
     */
    public record MuxResult(boolean ffmpegUsed, boolean audioKept, List<String> warnings) {
    }

    private record Capture(int exitCode, String output) {
    }

    private AudioMuxer() {
    }

    static String ffmpegExecutable() {
        String fromProperty = System.getProperty("ffmpeg.path");
        if (fromProperty != null && !fromProperty.isBlank()) {
            return fromProperty;
        }
        String fromEnv = System.getenv("FFMPEG_PATH");
        if (fromEnv != null && !fromEnv.isBlank()) {
            return fromEnv;
        }
        return "ffmpeg";
    }

    /** true si ffmpeg est utilisable sur cette machine. */
    public static boolean isFfmpegAvailable() {
        try {
            return run(List.of(ffmpegExecutable(), "-hide_banner", "-version")).exitCode() == 0;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** true si le fichier contient au moins une piste audio (lecture des informations de ffmpeg). */
    public static boolean hasAudioTrack(File video) {
        try {
            // "ffmpeg -i fichier" sans sortie se termine en erreur mais décrit les flux : c'est voulu.
            Capture c = run(List.of(ffmpegExecutable(), "-hide_banner", "-nostdin", "-i", video.getAbsolutePath()));
            return c.output().contains("Audio:");
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /**
     * Produit le fichier final à partir de la vidéo muette temporaire.
     *
     * @param silentVideo vidéo traitée par OpenCV (sans audio)
     * @param original    vidéo d'origine (source de la bande son)
     * @param output      fichier final
     * @param keepAudio   true pour recopier la bande son
     */
    public static MuxResult finalizeVideo(File silentVideo, File original, File output, boolean keepAudio)
            throws VideoProcessingException {
        List<String> warnings = new ArrayList<>();

        if (!isFfmpegAvailable()) {
            copy(silentVideo, output);
            if (keepAudio) {
                warnings.add("ffmpeg est introuvable : la vidéo a été produite SANS bande son. "
                        + "Installez ffmpeg (ou définissez la variable FFMPEG_PATH) pour conserver l'audio.");
            }
            return new MuxResult(false, false, warnings);
        }

        boolean withAudio = keepAudio;
        if (keepAudio && !hasAudioTrack(original)) {
            withAudio = false;
            warnings.add("La vidéo d'origine n'a pas de piste audio : la vidéo produite est muette.");
        }

        // Plusieurs jeux de codecs, du plus qualitatif au plus tolérant.
        List<String[]> attempts = new ArrayList<>();
        if (withAudio) {
            attempts.add(new String[] {"libx264", "copy"});
            attempts.add(new String[] {"libx264", "aac"});   // audio d'origine incompatible avec le conteneur
            attempts.add(new String[] {"copy", "aac"});      // ffmpeg sans libx264
        } else {
            attempts.add(new String[] {"libx264", null});
            attempts.add(new String[] {"copy", null});
        }

        String lastError = "";
        for (String[] attempt : attempts) {
            List<String> cmd = buildCommand(silentVideo, original, output, withAudio, attempt[0], attempt[1]);
            try {
                Capture c = run(cmd);
                if (c.exitCode() == 0 && output.isFile() && output.length() > 0) {
                    return new MuxResult(true, withAudio, warnings);
                }
                lastError = tail(c.output());
            } catch (IOException e) {
                throw new VideoProcessingException("Impossible de lancer ffmpeg : " + e.getMessage(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ProcessingCancelledException();
            }
        }
        throw new VideoProcessingException("ffmpeg a échoué lors de l'assemblage final :\n" + lastError);
    }

    /** Construit la ligne de commande ffmpeg (visible pour les tests). */
    static List<String> buildCommand(File silent, File original, File output, boolean withAudio,
                                     String videoCodec, String audioCodec) {
        List<String> c = new ArrayList<>();
        c.add(ffmpegExecutable());
        c.addAll(List.of("-y", "-nostdin", "-hide_banner", "-loglevel", "error"));
        c.addAll(List.of("-i", silent.getAbsolutePath()));
        if (withAudio) {
            c.addAll(List.of("-i", original.getAbsolutePath()));
        }
        c.addAll(List.of("-map", "0:v:0"));
        if (withAudio) {
            c.addAll(List.of("-map", "1:a?"));
        }
        c.addAll(List.of("-c:v", videoCodec));
        if (videoCodec.equals("libx264")) {
            c.addAll(List.of("-preset", "veryfast", "-crf", "20", "-pix_fmt", "yuv420p"));
        }
        if (withAudio) {
            c.addAll(List.of("-c:a", audioCodec));
            if (audioCodec.equals("aac")) {
                c.addAll(List.of("-b:a", "192k"));
            }
            c.add("-shortest");
        } else {
            c.add("-an");
        }
        String name = output.getName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".mp4") || name.endsWith(".mov")) {
            c.addAll(List.of("-movflags", "+faststart"));
        }
        c.add(output.getAbsolutePath());
        return c;
    }

    private static void copy(File from, File to) throws VideoProcessingException {
        try {
            Files.copy(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new VideoProcessingException("Impossible d'écrire le fichier de sortie : " + to.getPath(), e);
        }
    }

    private static Capture run(List<String> command) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output;
        try (var in = process.getInputStream()) {
            output = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        return new Capture(process.waitFor(), output);
    }

    private static String tail(String text) {
        String[] lines = text.strip().split("\\R");
        int from = Math.max(0, lines.length - 8);
        return String.join("\n", java.util.Arrays.copyOfRange(lines, from, lines.length));
    }
}
