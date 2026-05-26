# Universal Media Widget

App Android légère qui ajoute un widget 4×1 sur l'écran d'accueil. Le widget affiche et contrôle la musique en cours quelle que soit la source (Chrome, Brave, Spotify, YouTube Music, Deezer, podcasts, etc.) en lisant les sessions média Android (`MediaSessionManager`).

## Fonctionnalités

- Widget 4×1 redimensionnable
- Affichage : pochette + titre + artiste + boutons précédent / play-pause / suivant
- Tap sur la pochette/texte → ouvre l'app source
- Tap sur les boutons → contrôles média natifs
- Pas de comptes, pas de pubs, pas de tracking
- Pas de permissions inutiles : seul l'accès aux notifications est requis (c'est la seule façon sur Android d'accéder aux sessions média des autres apps)

## Comment l'utiliser

1. Installer l'APK (voir Build ci-dessous)
2. Ouvrir l'app une fois → tape "Autoriser l'accès" → coche `Universal Media Widget` dans la liste
3. Long-press sur l'écran d'accueil → Widgets → chercher "Universal Media Widget" → glisser le 4×1

## Build (3 options)

### Option A — GitHub Actions (recommandé, zéro install)

1. Crée un repo GitHub vide (privé OK)
2. Depuis ce dossier :
   ```bash
   git init
   git add .
   git commit -m "Initial commit"
   git branch -M main
   git remote add origin https://github.com/TON_USERNAME/universal-media-widget.git
   git push -u origin main
   ```
3. Sur GitHub → onglet **Actions** → attends que le workflow "Build APK" finisse (~5 min)
4. Ouvre le run → section **Artifacts** en bas → télécharge `UniversalMediaWidget-APKs.zip`
5. Décompresse, transfère l'APK sur ton téléphone, installe (autoriser "Sources inconnues" si demandé)

### Option B — Android Studio (local, ~3 GB d'install)

1. Installer [Android Studio](https://developer.android.com/studio)
2. File → Open → sélectionne ce dossier
3. Attendre la synchro Gradle (~5 min la première fois)
4. Build → Build APK(s)
5. APK généré dans `app/build/outputs/apk/debug/`

### Option C — Ligne de commande (si JDK 17 + Android SDK déjà installés)

```bash
gradle wrapper --gradle-version 8.5   # bootstrap wrapper une seule fois
./gradlew assembleDebug
```

## Signature

Le workflow CI utilise la clé de debug par défaut (l'APK release est `debug-signed`). C'est OK pour du sideload personnel. Si tu veux publier sur le Play Store plus tard, il faudra générer ta propre clé de signature et la stocker en secret GitHub (`signing.keystore.base64`, `signing.key.alias`, `signing.key.password`, `signing.store.password`) puis adapter `app/build.gradle.kts`.

## Architecture (overview)

| Fichier | Rôle |
|---|---|
| `MainActivity.kt` | Écran d'accueil de l'app : affiche le statut de permission et bouton vers les paramètres système |
| `MediaListenerService.kt` | `NotificationListenerService` — son seul rôle est de débloquer `MediaSessionManager.getActiveSessions()` |
| `MediaWidgetProvider.kt` | `AppWidgetProvider` — construit la `RemoteViews` du widget, interroge la session active, dispatche les `KeyEvent` aux contrôles |
| `widget_media_4x1.xml` | Layout du widget |
| `widget_info_4x1.xml` | Métadonnées widget (taille 4×1, redimensionnable, etc) |

## Pourquoi l'accès aux notifications ?

Sur Android, accéder aux sessions média d'autres apps demande l'autorisation `BIND_NOTIFICATION_LISTENER_SERVICE`. Ce n'est pas Google qui ferait ça pour t'embêter — c'est la seule entitlement publique qui permet à une app tierce de lire/contrôler ce que joue Spotify, Chrome ou n'importe quoi d'autre. L'écran de verrouillage Android, les écouteurs Bluetooth, Android Auto utilisent tous le même mécanisme.

L'app ne lit jamais le contenu des notifications, ne stocke rien, n'envoie rien sur internet.

## Comment la pochette fonctionne (Brave/Chrome inclus)

Les apps natives (Spotify, YouTube Music app, Deezer) mettent le bitmap de la pochette directement dans `MediaMetadata` — le widget le récupère via `controller.metadata.getBitmap()`.

Les navigateurs (Brave, Chrome) ne le font PAS — ils ne mettent qu'une URL dans la metadata, que les apps tierces ne peuvent pas résoudre facilement. **MAIS** ils affichent bien la pochette dans leur notification média.

C'est ce que `MediaListenerService` exploite : à chaque notif media-style postée (par n'importe quelle app y compris les navigateurs), on extrait son `largeIcon` (qui EST le bitmap de la pochette) et on le met en cache par package. Quand le widget se rafraîchit, si `MediaMetadata` n'a pas de bitmap, il pioche dans ce cache.

Résultat : pochette OK pour Brave/Chrome aussi, sans connexion internet supplémentaire (la pochette a déjà été téléchargée par le navigateur pour sa propre notif).

## Limitations connues

- Si une notif média ne contient aucune pochette (rare — tous les players modernes en mettent une), l'icône par défaut s'affiche
- Si plusieurs apps ont une session active simultanée, l'app priorise celle en lecture (`STATE_PLAYING`), sinon prend la première
- Pas de support des sessions sur Wear OS / Android Auto

## Licence

Code libre, fais-en ce que tu veux. Pas de garantie.
