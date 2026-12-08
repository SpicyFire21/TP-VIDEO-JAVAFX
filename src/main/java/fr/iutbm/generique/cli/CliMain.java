package fr.iutbm.generique.cli;

import java.io.File;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import fr.iutbm.generique.CreditsConfig;
import fr.iutbm.generique.ProgressListener;
import fr.iutbm.generique.RenderResult;
import fr.iutbm.generique.VideoProcessor;
import fr.iutbm.generique.VideoProcessingException;

/**
 * Version en ligne de commande du moteur (sans JavaFX) : pratique pour automatiser les jeux d'essai
 * (voir aussi {@link JeuxEssai}).
 *
 * <pre>
 * java -Djava.library.path=<dossier natives OpenCV> -cp "<classes>:<opencv.jar>" fr.iutbm.generique.cli.CliMain \
 *     --in video.mp4 --text generique.txt --out sortie.mp4 \
 *     [--speed 12] [--font-size 40] [--font SansSerif] [--color #FFE81F] \
 *     [--mode straight|perspective] [--top-width 0.35] [--horizon 0.1] \
 *     [--duration 0] [--audio true|false]
 * </pre>
 */
public final class CliMain {

    private static final Set<String> KNOWN = Set.of("in", "text", "out", "speed", "font-size", "font", "color",
            "mode", "top-width", "horizon", "duration", "audio");

    private CliMain() {
    }

    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true");
        Map<String, String> opts;
        try {
            opts = parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println("Erreur : " + e.getMessage());
            usage();
            System.exit(2);
            return;
        }

        try {
            fr.iutbm.generique.OpenCvLoader.load();
        } catch (Throwable t) {
            System.err.println("Impossible de charger OpenCV : " + t);
            System.exit(3);
            return;
        }

        try {
            CreditsConfig config = buildConfig(opts);
            ProgressListener listener = (done, total, message) -> {
                if (message.startsWith("Image")) {
                    System.out.printf(Locale.ROOT, "\r%s (%d %%)   ", message, total == 0 ? 0 : 100 * done / total);
                } else {
                    System.out.println(message);
                }
            };
            RenderResult result = new VideoProcessor().process(config, listener);
            System.out.printf(Locale.ROOT,
                    "%nOK : %s (%dx%d, %.2f ips, %d images dont %d avec générique, audio conservé : %s)%n",
                    result.output().getPath(), result.width(), result.height(), result.fps(),
                    result.totalFrames(), result.creditsFrames(), result.audioKept() ? "oui" : "non");
            result.warnings().forEach(w -> System.out.println("Attention : " + w));
        } catch (VideoProcessingException e) {
            System.err.println();
            System.err.println("Erreur : " + e.getMessage());
            System.exit(1);
        } catch (IllegalArgumentException e) {
            System.err.println("Erreur : " + e.getMessage());
            usage();
            System.exit(2);
        }
    }

    private static CreditsConfig buildConfig(Map<String, String> o) {
        File in = new File(required(o, "in"));
        File text = new File(required(o, "text"));
        File out = new File(required(o, "out"));
        String mode = o.getOrDefault("mode", "straight").toLowerCase(Locale.ROOT);
        if (!mode.equals("straight") && !mode.equals("perspective")) {
            throw new IllegalArgumentException("--mode doit valoir straight ou perspective");
        }
        return new CreditsConfig(in, text, out,
                number(o, "speed", CreditsConfig.DEFAULT_SPEED),
                (int) number(o, "font-size", CreditsConfig.DEFAULT_FONT_SIZE),
                o.getOrDefault("font", CreditsConfig.DEFAULT_FONT),
                o.getOrDefault("color", CreditsConfig.DEFAULT_COLOR),
                mode.equals("perspective"),
                number(o, "top-width", CreditsConfig.DEFAULT_TOP_WIDTH),
                number(o, "horizon", CreditsConfig.DEFAULT_HORIZON),
                number(o, "duration", 0.0),
                Boolean.parseBoolean(o.getOrDefault("audio", "true")));
    }

    private static Map<String, String> parse(String[] args) {
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i < args.length; i += 2) {
            String key = args[i];
            if (!key.startsWith("--") || !KNOWN.contains(key.substring(2))) {
                throw new IllegalArgumentException("option inconnue : " + key);
            }
            if (i + 1 >= args.length) {
                throw new IllegalArgumentException("valeur manquante pour " + key);
            }
            map.put(key.substring(2), args[i + 1]);
        }
        return map;
    }

    private static String required(Map<String, String> o, String key) {
        String v = o.get(key);
        if (v == null) {
            throw new IllegalArgumentException("--" + key + " est obligatoire");
        }
        return v;
    }

    private static double number(Map<String, String> o, String key, double fallback) {
        String v = o.get(key);
        if (v == null) {
            return fallback;
        }
        try {
            return Double.parseDouble(v.replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("--" + key + " doit être un nombre : " + v);
        }
    }

    private static void usage() {
        System.err.println("Usage : CliMain --in video --text fichier.txt --out sortie.mp4 [--speed 12] "
                + "[--font-size 40] [--font SansSerif] [--color #FFE81F] [--mode straight|perspective] "
                + "[--top-width 0.35] [--horizon 0.1] [--duration 0] [--audio true|false]");
    }
}
