# JIM Praise — 2 applications Android (Utilisateur + Admin)

Dépôt : `JimPraise-apps-` (code + workflow GitHub Actions). Les données sont dans `JimPraise-data`.

## Structure
- `core/`  : modèles, thème, art animé, client réseau (partagé)
- `user/`  : appli **JIM Praise** (mg.jimpraise.app) — lecture/téléchargement
- `admin/` : appli **JIM Praise Admin** (mg.jimpraise.admin) — ajout / modification / suppression
- `.github/workflows/build.yml` : compile les 2 APK (onglet Actions → Artifacts)

## Fonctionnement
Le dépôt `JimPraise-data` sert de serveur :
```
data/catalog.json        (albums, audios, clips, témoignages, paroles, photos, à la une)
media/audio|clip|temoignage|photos|covers/...
```
- L'appli **Admin** écrit dans ce dépôt via l'API GitHub avec un **token** (stocké chiffré).
- L'appli **Utilisateur** lit `https://raw.githubusercontent.com/nambsdev62-lgtm/JimPraise-data/main/...` (dépôt **public** obligatoire).

## Configuration (core/src/main/java/mg/jimpraise/core/Config.kt)
`OWNER`, `REPO`, `BRANCH` (main par défaut), `APP_LINK` (lien partagé par « Partager l'application »).

## Token admin
GitHub → Settings → Developer settings → Fine-grained tokens → Generate :
- Repository access : seulement `JimPraise-data`
- Permissions : **Contents = Read and write**
Collez-le dans l'appli Admin au premier lancement.

## Photos de fond du lecteur audio
Par défaut, des scènes animées sont générées dans l'appli (différentes pour chaque audio).
Pour utiliser de vraies photos : déposez `bg_1.jpg`, `bg_2.jpg`, … (jusqu'à `bg_30`) dans
`user/src/main/res/drawable-nodpi/` — elles alternent automatiquement avec effet de zoom lent.
Chaque audio peut aussi avoir sa propre image (champ « Image de fond » dans l'admin ; sinon la pochette du MP3 est utilisée si elle existe).

## Limites
GitHub refuse les fichiers > 100 Mo : l'admin bloque au-delà de ~95 Mo (compressez les vidéos en 720p).

## Nouveautés v2
- Fond d'appli = `user/src/main/res/drawable-nodpi/bg_1.jpg` (photo) ; logo = `ic_launcher.png` (user et admin).
- Paroles : albums, auteur, info, strophes/refrains mis en forme.
- Témoignages en « reels » (vidéo, audio, texte) + bannière LIVE (lien Facebook/YouTube/TikTok saisi dans l'admin).
- Baiboly MG 65 audio (liste dans `user/src/main/assets/baiboly_mg65.csv`) avec téléchargement hors ligne par livre.

## Liens de téléchargement directs (après chaque build)
- Utilisateur : https://github.com/nambsdev62-lgtm/JimPraise-apps-/releases/download/apk/JimPraise.apk
- Admin : https://github.com/nambsdev62-lgtm/JimPraise-apps-/releases/download/apk/JimPraise-Admin.apk
(le dépôt JimPraise-apps- doit être public pour que n'importe qui puisse télécharger)

## Firebase (plan Spark gratuit)
- Projet : jim-praise-a99a1 (un seul google-services.json contient les deux applis).
- Auth : Anonymous (utilisateurs) + Email/Password (admin). Firestore : collection `inbox` (+ sous-collection `chunks`) et document `meta/catalog` (ping de mise à jour immédiate).
- Flux : utilisateur → inbox (Firestore) → admin approuve → catalogue GitHub → ping → applis ouvertes se rechargent aussitôt ; notification barre d'état sinon (≈15 min en arrière-plan).
