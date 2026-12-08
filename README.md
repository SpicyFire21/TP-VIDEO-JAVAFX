# Générique vidéo — BUT Informatique S5, Projet de Programmation Multimédia

Application Java qui prend une **vidéo** et un **fichier texte** et produit une nouvelle vidéo où le texte défile
verticalement en **générique sur les dernières secondes**, en défilement droit ou **en perspective**,
avec conservation de la bande son (via ffmpeg).

Technologies : Java 17+, JavaFX (IHM), OpenCV 4.x, ffmpeg (audio). **Sans Maven** : compilation avec `javac` et des jars dans `lib/`.

## Compiler et lancer (dans l'IDE, sans Maven ni script)

1. Créer un projet Java 17+ (IntelliJ, Eclipse, NetBeans…) avec `src/main/java` comme dossier de sources.
2. Ajouter comme bibliothèques : le **jar OpenCV** (`opencv-4xx.jar` ; ou le jar `org.openpnp:opencv`, qui embarque les
   natives) et les jars du **SDK JavaFX**.
3. Configuration d'exécution de l'IHM — classe principale `fr.iutbm.generique.ui.App`, options VM :
   `--module-path <dossier lib du SDK JavaFX> --add-modules javafx.controls`
   et, avec une installation OpenCV classique, `-Djava.library.path=<dossier de opencv_java4xx.dll/.so>`.
4. Autres classes exécutables : `fr.iutbm.generique.cli.JeuxEssai` (jeux d'essai, sans argument, répertoire de travail = racine
   du projet) et `fr.iutbm.generique.cli.CliMain` (ligne de commande, options `--in --text --out --mode ...`).

ffmpeg doit être dans le `PATH` (ou défini par la variable `FFMPEG_PATH`). Sans ffmpeg, l'application fonctionne
mais la vidéo produite est muette (l'IHM le signale et désactive la case « conserver la bande son »).

Format du fichier texte : une ligne du générique par ligne ; une ligne commençant par `# ` est un **titre**
(plus grand, en gras) ; une ligne vide = un espace ; les lignes trop longues sont coupées automatiquement.
UTF-8 ou ISO-8859-1 (Bloc-notes Windows) acceptés. Exemples dans `samples/`.

## Compiler en ligne de commande (sans Maven, sans IDE)

Depuis la racine du projet (Windows : remplacer `:` par `;` dans les classpath, et `\` pour continuer les lignes par `^`) :

```
javac -encoding UTF-8 -cp "opencv-4100.jar" \
      --module-path "javafx-sdk-21.0.13/lib" --add-modules javafx.controls \
      -d out/production/TP_Video $(find src/main/java -name "*.java")

java  --module-path "javafx-sdk-21.0.13/lib" --add-modules javafx.controls \
      -Djava.library.path="opencv/build/java/x64" \
      -cp "out/production/TP_Video:opencv-4100.jar" fr.iutbm.generique.ui.App
```

Les paquets Java sont `fr.iutbm.generique...` et le dossier de sources est `src/main/java` (et **non** `src`) : si l'IDE
considère `src` comme racine des sources, il renomme les paquets en `main.java.fr...` et plus rien ne compile.

## Organisation du code (`src/main/java/fr/iutbm/generique/`)

| Classe | Rôle |
|---|---|
| `CreditsConfig` | `record` immuable contenant tous les réglages + `validate()` (fichiers, bornes, couleur…) |
| `VideoProcessor` | **Moteur** : boucle lecture → incrustation → écriture, indépendant de JavaFX |
| `CreditsRenderer` | Lecture du texte, mise en page et rendu **une seule fois** en une grande « bande » de texte (Java 2D → `Mat`) |
| `ScrollTimeline` | Maths du défilement (position en fonction du temps, durée nécessaire) — sans OpenCV, donc testable |
| `PerspectiveEffect` | Homographie 3x3 (rectangle → trapèze) combinée à la translation de défilement |
| `AlphaCompositor` | Mélange de la couche de texte transparente sur l'image |
| `AudioMuxer` | Étape `remux` avec ffmpeg (audio d'origine → vidéo finale) |
| `ProgressListener` | Lien moteur ↔ IHM (progression + annulation) |
| `ui/App`, `ui/RenderTask` | IHM JavaFX ; `RenderTask` est un `javafx.concurrent.Task` (thread d'arrière-plan) |
| `cli/CliMain` | Même moteur en ligne de commande, pour automatiser les essais |

## Principe de traitement

1. `CreditsConfig.validate()` : fichiers présents, sortie ≠ entrée, dossier de sortie accessible, valeurs dans les bornes.
2. `VideoCapture` ouvre la vidéo ; lecture de `CAP_PROP_FPS`, `CAP_PROP_FRAME_COUNT` ; largeur/hauteur lues sur la
   première image (les propriétés `CAP_PROP_FRAME_WIDTH/HEIGHT` peuvent ignorer une rotation).
3. Le texte est rendu une fois dans une `BufferedImage` (anti-crénelage, polices système, accents), copiée dans une
   `Mat` BGRA **pré-multipliée** (`Core.mixChannels`).
4. Durée du générique = durée demandée, ou **automatique** = `(hauteur image + hauteur texte) / vitesse`, plafonnée à la
   durée de la vidéo. Première image du générique = `total − durée × fps`.
5. Pour chaque image du générique, à `t = (i − première) / fps` :
   `yHaut(t) = hauteur − v·t` (v en px/s = vitesse en % de la hauteur × hauteur / 100).
6. Une seule matrice `M = P × T(yHaut)` (T = translation, P = perspective ou identité) est appliquée à la bande avec
   `Imgproc.warpPerspective` (interpolation bilinéaire → défilement **fluide au sous-pixel**, bord transparent).
7. `AlphaCompositor` : `sortie = image × (1 − α) + texte pré-multiplié`, uniquement avec des opérations OpenCV 8 bits
   (`mixChannels`, `bitwise_not`, `multiply` avec échelle 1/255, `add`) — aucune boucle Java sur les pixels.
8. `VideoWriter` écrit une vidéo temporaire muette (codec `mp4v`, généralement disponible dans les builds d'OpenCV).
9. `AudioMuxer` : ffmpeg ré-encode l'image en H.264 et recopie l'audio (`-map 0:v:0 -map 1:a? -c:a copy -shortest`) ;
   le fichier temporaire est supprimé dans le `finally`.

### Choix de l'effet de perspective

Points source = coins de l'image ; points destination :

```
(inset, hautY) ────── (L − inset, hautY)      bord lointain, rétréci
   (0, H) ───────────────── (L, H)            bord proche, pleine largeur
```
`inset = L·(1 − convergence)/2`, `hautY = H·horizon`. `Imgproc.getPerspectiveTransform` calcule l'homographie.
Un rectangle devient un trapèze : le haut du texte est plus étroit que le bas, **et** compressé verticalement, ce qui
donne l'impression de profondeur. Réglages : *convergence* (0,1 à 1) et *horizon* (0 à 0,6), dans l'IHM et dans
`CreditsConfig`. L'effet est stable car la matrice ne dépend que du réglage et de la position de défilement.

### Gestion des erreurs

Toutes les erreurs « métier » sont des `VideoProcessingException` avec un message lisible : vidéo/texte absent ou
illisible, vidéo non ouvrable (codec), fréquence d'images inconnue, aucune image, texte vide, texte trop long,
codec `mp4v` indisponible pour l'écriture, dossier de sortie non accessible, ffmpeg en échec (avec les dernières
lignes de son message). Annulation : `ProcessingCancelledException`.

### IHM sans blocage

`RenderTask` (`Task<RenderResult>`) exécute `VideoProcessor.process` dans un thread dédié ; `updateProgress` /
`updateMessage` sont liés à la `ProgressBar` et au `Label` d'état ; `onSucceeded` / `onFailed` / `onCancelled`
s'exécutent sur le thread JavaFX. Le bouton *Annuler* appelle `Task.cancel()` ; le moteur teste
`ProgressListener.isCancelled()` à chaque image.

## Jeux d'essai (pour l'oral)

Les vidéos sont fournies dans `samples/`. Pour les recréer (commandes de l'annexe ffmpeg) : `test.mp4` (5 s, 640×360, 25 ips,
**sans audio**) et `test-audio.mp4` (**avec audio**, sinus 440 Hz). Deux textes : `generique1.txt`, `generique2.txt`.
`JeuxEssai` exécute :

| # | Essai | Attendu |
|---|---|---|
| 1 | générique droit, vidéo avec audio | audio conservé |
| 2 | générique en perspective, vidéo avec audio | audio conservé |
| 3 | vidéo **sans piste audio**, audio demandé | pas d'erreur (`1:a?`), sortie muette, avertissement |
| 4 | perspective, 2ᵉ texte, audio non demandé | sortie muette |
| 5 | vidéo absente | message d'erreur clair, code retour 1 |

## Limites

- Codec intermédiaire `mp4v` (MPEG-4 partie 2) : qualité correcte mais pas optimale ; sans ffmpeg, la sortie reste en `mp4v`.
- Le nombre d'images vient de `CAP_PROP_FRAME_COUNT`, estimation parfois fausse pour certains conteneurs (VFR).
- Bande de texte limitée à 30 000 px de haut ; texte centré uniquement ; une seule police par rendu.
- Pas de fondu, pas de sauvegarde des réglages (options non réalisées).
- Rendu séquentiel mono-thread : une vidéo longue en haute résolution prend du temps (seule la fin est incrustée, le
  reste est simplement recopié).
- Perspective : trapèze symétrique, sans point de fuite réglable.

## Pistes d'amélioration

Fondu progressif du texte vers l'horizon ; sauvegarde/rechargement des réglages (`Properties`) ; export dans plusieurs
formats ; aperçu d'une image dans l'IHM avant lancement ; alignement gauche/droite et colonnes (rôle / nom) ;
ré-encodage direct par un pipe ffmpeg (sans fichier temporaire) ; traitement parallèle des images du générique.

## Annexe : recréer les vidéos de test

```
ffmpeg -y -f lavfi -i testsrc2=size=640x360:rate=25 -t 5 -c:v libx264 -pix_fmt yuv420p samples/test.mp4
ffmpeg -y -f lavfi -i testsrc2=size=640x360:rate=25 -f lavfi -i sine=frequency=440:sample_rate=44100 -t 5 -c:v libx264 -pix_fmt yuv420p -c:a aac -shortest samples/test-audio.mp4
```
