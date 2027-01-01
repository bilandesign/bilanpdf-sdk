<p align="center">
  <img src="docs/images/logo-sdk.png" alt="Logo BilanPDF" width="140">
</p>

<h1 align="center">BilanPDF SDK</h1>

[![CI](https://github.com/bilandesign/bilanpdf-sdk/actions/workflows/ci.yml/badge.svg)](https://github.com/bilandesign/bilanpdf-sdk/actions/workflows/ci.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
[![Maven Central](https://img.shields.io/badge/maven-io.github.bilandesign-orange.svg)](https://central.sonatype.com/namespace/io.github.bilandesign)
[![minSdk](https://img.shields.io/badge/Android-minSdk%2021%2F23-green.svg)](#exigences)

[English](README.md) | [العربية](README.ar.md) | **Français**

**BilanPDF** est un SDK PDF open source pour Android qui fonctionne entièrement sur l'appareil, écrit en Kotlin avec un traitement du texte arabe prioritaire, et organisé en modules indépendants : rendu, visionneuse, recherche, OCR, édition, stockage, annotations et signatures numériques.

- Les fonctionnalités principales restent sur l'appareil, sans suivi ni service cloud obligatoire. Les téléchargements `RemoteUrl` et les appels réseau TSA/OCSP/CRL optionnels n'interviennent que lorsque l'application hôte fournit une URL ou active ces fonctions.
- 16 modules Maven sur `main` (15 dans la version publiée `0.2.0`) sous `io.github.bilandesign`, pour ne dépendre que de ce dont on a besoin.
- Liaisons Kotlin, Java, Jetpack Compose et Flutter (Android).
- Licence Apache-2.0.

## Fonctionnalités

- **Visionneuse (`bilanpdf-viewer`)**
  - Modes vertical, horizontal et deux pages.
  - Zoom pincement et double-appui, ajustement largeur/hauteur/les deux, rotation, mode nuit.
  - Disposition compatible AndroidPdfViewer : `fitEachPage`, `autoSpacing`, espacement et RTL.
  - Rendu par tuiles pour les très grandes pages, cache LRU et préchargement.
  - Sélection de texte, surlignage, copie, liens et annotations.
  - Aimantation (snap) et fling indépendants dans les deux sens.

- **Recherche (`bilanpdf-search`)**
  - Extraction et indexation page par page avec FTS5 et `bm25()` de SQLite.
  - Normalisation arabe (diacritiques, alif, ya, ta marbouta) et repli des accents latins.
  - Recherche par mot ou préfixe, extraits et recours à l'OCR pour les pages scannées.
  - `ArabicText.toLogical` utilise l'algorithme bidirectionnel Unicode (UAX #9) avec une convention de paragraphe RTL dès qu'un caractère RTL fort est présent ; voir [docs/LANGUAGE_SUPPORT.md](docs/LANGUAGE_SUPPORT.md).

- **OCR (`bilanpdf-ocr`)**
  - Tesseract avec les données arabe et anglais intégrées.
  - Reconnaissance d'images de pages, extraction de texte et création de PDF interrogeables.

- **Outils PDF (`bilanpdf-tools`)**
  - 38 capacités d’outils distinctes sur la `main` actuelle (39 points d’entrée suspendus, car redaction a deux surcharges secure/chirurgical) ; la version publiée `0.2.0` en documente 25. Exemples : fusion, extraction/suppression/réorganisation/insertion/recadrage/rotation de pages, numérotation, filigranes (dont l'arabe avec Amiri), protection par mot de passe, images vers PDF, champs de formulaire et remplissage, aplatissement, extraction/incrustation d'images, compression, métadonnées, pièces jointes, N-up, comparaison de texte, préparation PDF/A, optimisation, caviardage sécurisé et chirurgical.
  - La portée exacte et les approximations sont dans [docs/PDF_TOOLS.md](docs/PDF_TOOLS.md).

- **Annotations (`bilanpdf-annotations`)**
  - Export/import d'annotations Highlight, Underline, StrikeOut, Squiggly et Note texte dans les fichiers PDF.

- **Signatures numériques (`bilanpdf-signatures`)**
  - Signatures CMS détachées de type PAdES (`ETSI.CAdES.detached` avec ESS `signing-certificate-v2`), visibles et invisibles.
  - Champs de signature AcroForm, niveau de certification DocMDP et restrictions FieldMDP (avec `/Data`).
  - Horodatage RFC 3161 (vérifié lorsqu'il est présent), données DSS/VRI, récupération OCSP/CRL bornée et horodatage d'archive ; la conformité Baseline/LTA complète n'est pas validée à l'externe.
  - Vérification CMS, empreintes, chaînes de certificats, fentes ByteRange/Contents et détection de modification.

- **Export (`bilanpdf-export`)**
  - Texte, Markdown, HTML, images de pages (PNG), annotations et DOCX.

- **Stockage (`bilanpdf-storage`)**
  - Base Room (schéma v9) pour la bibliothèque, les étiquettes, les dossiers, la progression, les signets, les notes, les citations, les annotations et l'index de recherche.
  - Gestion des URI/autorisations SAF pour les documents et dossiers (l’application hôte fournit les sélecteurs de fichiers/dossiers), ainsi que sauvegarde/restauration complètes avec rollback.

- **Doublons (`bilanpdf-duplicates`)**
  - Empreintes SHA-256 en flux, détection de changement, vérification octet par octet et fusion des emplacements identiques.

- **Compose (`bilanpdf-compose`)**
  - `BilanPdfViewer`, `BilanPdfViewerState`, `BilanPdfDocumentViewModel` / `BilanPdfDocumentHost`, `BilanPdfComposeKit`, `BilanPdfOperationState` et enveloppes pour outils, stockage, OCR, signature et export.

- **Java (`bilanpdf-java`)**
  - Façades Java bloquantes pour la visionneuse, les outils, la recherche, le stockage, les annotations, les signatures et l'export.

- **Compatibilité AndroidPdfViewer (`bilanpdf-compat-androidpdfviewer`)**
  - Réimplémente l'API publique `com.github.barteksc.pdfviewer` et ses ressources au-dessus de BilanPDF pour remplacer la dépendance sans modifier le code source du sous-ensemble public pris en charge.
  - Voir [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md) pour l'API prise en charge et les différences restantes.

- **Flutter (`flutter/bilanpdf_flutter`)**
  - Platform view Android, les 38 outils PDF, recherche, bibliothèque et données de lecture.
  - Du code iOS Swift/PDFKit existe pour l'affichage de base, le texte et les annotations, mais les API de bibliothèque/lecture et beaucoup d'outils ne sont pas implémentés ; aucun build iOS réussi n'est validé.

- **Web/WASM (`web/`)**
  - Noyau texte Rust compilé en WebAssembly, avec une démo navigateur pdf.js, recherche WASM, OCR tesseract.js et bibliothèque IndexedDB. C'est une démo partielle, pas encore un SDK Web publié.

## Modules

| Module | Rôle |
|---|---|
| `bilanpdf-core` | Cycle de vie du document, contrat de moteur, sources et erreurs |
| `bilanpdf-engine-pdfium` | Moteur PDFium (`PdfiumEngine`) |
| `bilanpdf-engine-androidpdfrenderer` | Moteur optionnel `AndroidPdfRendererEngine` via `PdfRenderer` d'Android + PDFBox |
| `bilanpdf-viewer` | `BilanPdfPageView` : visionneuse, disposition, tuiles, sélection, liens et annotations |
| `bilanpdf-storage` | Base Room, bibliothèque, lecture et sauvegarde/restauration |
| `bilanpdf-search` | Extraction de texte, normalisation arabe/latine, recherche FTS5 et classement |
| `bilanpdf-duplicates` | Empreintes de documents et détection des doublons |
| `bilanpdf-annotations` | Export/import d'annotations PDF |
| `bilanpdf-tools` | Édition, formulaires, pièces jointes, N-up, comparaison, préparation PDF/A, caviardage |
| `bilanpdf-ocr` | OCR Tesseract et PDF interrogeable |
| `bilanpdf-signatures` | Signature et vérification PAdES, horodatage, DSS/VRI et LTA |
| `bilanpdf-export` | Export texte/Markdown/HTML/images/annotations/DOCX |
| `bilanpdf-compose` | Visionneuse Jetpack Compose, état, kit et enveloppes |
| `bilanpdf-java` | Façades Java bloquantes |
| `bilanpdf-native` | Noyau Rust/JNI : normalisation de texte, couche texte PDFium et caviardage chirurgical |
| `bilanpdf-compat-androidpdfviewer` | Remplacement de l'API publique AndroidPdfViewer |

## Exigences

- Sur `main`/la prochaine version `0.3.0`, la chaîne de remplacement d'AndroidPdfViewer (`bilanpdf-core`, `bilanpdf-engine-pdfium`, `bilanpdf-viewer`, `bilanpdf-compat-androidpdfviewer`) prend en charge Android `minSdk 21` (5.0+) ; la version publiée `0.2.0` reste à 23. Les autres modules SDK restent à `minSdk 23` (6.0+).
- Sur `main`/`0.3.0` : `compileSdk 35` ou plus récent pour tous les modules sauf `bilanpdf-compose` ; `bilanpdf-compose` exige `compileSdk 37.1` car Compose UI 1.13.1 le déclare. La chaîne de remplacement `bilanpdf-compat-androidpdfviewer` déclare `minCompileSdk 35` et a été vérifiée avec un consommateur en `compileSdk 37.0`. Les artefacts `0.2.0` publiés ont été construits avec `compileSdk 37.1`.
- Le plugin Flutter Android déclare séparément `minSdk 24` et `compileSdk 37.1` ; ce niveau plugin ne modifie pas la matrice des modules Android SDK.
- JDK 17+ pour compiler ; le dépôt utilise Android Gradle Plugin 9.5.3 et Gradle 9.9.4.
- Générateur d’échantillons de validation externe : `tools/validation/generate-signature-samples.ps1` (nécessite un JDK et le SDK Android, comme le projet).
- Niveau de langage/API Kotlin 2.2 et `kotlin-stdlib:2.2.0` pour les consommateurs.
- Un appareil ou émulateur Android pour les tests instrumentés.

## Installation

Le dernier release publié sur Maven Central est **0.2.0**. La branche `main`
contient les changements du prochain release. Ajoutez uniquement les modules utiles :

```kotlin
dependencies {
    implementation("io.github.bilandesign:bilanpdf-viewer:0.2.0")
    implementation("io.github.bilandesign:bilanpdf-engine-pdfium:0.2.0")
}
```

Toutes les coordonnées se trouvent dans [docs/DEPENDENCIES.md](docs/DEPENDENCIES.md).

## Démarrage rapide

### Ouvrir et rendre une page PDF

```kotlin
val engine = PdfiumEngine(context)
val document = BilanPDF.open(engine, DocumentSource.ContentUri(uri))
try {
    val info = document.pageInfo(0)
    val result = document.renderPage(
        0,
        RenderOptions(width = 1080, height = (1080 * info.heightPoints / info.widthPoints).toInt())
    )
    val bitmap = (result as BitmapRenderResult).bitmap
} finally {
    document.close()
}
```

### Affichage dans la visionneuse

```kotlin
val view = BilanPdfPageView(context)
view.setDocument(document) // l'appelant possède le document
view.setDisplayMode(PageDisplayMode.HORIZONTAL)
view.setFitMode(PageFitMode.WIDTH)
view.goToPage(0)
// À la fin :
view.release()
document.close()
```

### Remplacement d'AndroidPdfViewer

Supprimez complètement la dépendance AndroidPdfViewer d'origine (les deux définissent `com.github.barteksc.pdfviewer`), puis ajoutez :

```kotlin
implementation("io.github.bilandesign:bilanpdf-compat-androidpdfviewer:0.2.0")
```

Conservez vos imports et vos fichiers XML tels quels. Voir [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md).

### Compose

```kotlin
@Composable
fun Reader(document: BilanPdfDocument) {
    BilanPdfViewer(
        document = document,
        modifier = Modifier.fillMaxSize(),
        displayMode = PageDisplayMode.VERTICAL
    )
}
```

## Documentation

- [docs/README.md](docs/README.md) — index de la documentation.
- [docs/API_GUIDE.md](docs/API_GUIDE.md) — guide API module par module.
- [docs/DEPENDENCIES.md](docs/DEPENDENCIES.md) — choisir les modules et les coordonnées Maven.
- [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md) — couche de compatibilité et différences.
- [docs/PDF_TOOLS.md](docs/PDF_TOOLS.md) — chaque outil PDF et ses limites.
- [docs/SUPPORT_MATRIX.md](docs/SUPPORT_MATRIX.md) — plateformes testées et limites connues.
- [TESTING.md](TESTING.md) — commandes de compilation, de test et de vérification.
- [CHANGELOG.md](CHANGELOG.md) — historique des versions et changements à venir.

## Compilation et tests

```powershell
# Tests JVM
.\gradlew.bat testDebugUnitTest

# Tests Android sur appareil/émulateur
.\gradlew.bat connectedDebugAndroidTest

# Noyau Rust
cargo test --manifest-path native\bilanpdf-text\Cargo.toml

# Plugin Flutter (optionnel)
cd flutter\bilanpdf_flutter
flutter analyze
flutter test
```

Voir [TESTING.md](TESTING.md) pour la liste complète et les prérequis.

## Limites connues

- Le code iOS du plugin Flutter a été écrit sans environnement macOS/Xcode et n'a pas été compilé ni testé.
- La cible Web est une démo partielle ; il n'y a pas encore de paquet npm publié ni de signature Web.
- Le caviardage chirurgical est expérimental et approximatif aux limites des objets ; le caviardage sécurisé reste le mode par défaut. Aucun des deux n'a été validé par un outil externe.
- La préparation PDF/A ne constitue pas une certification PDF/A ; utilisez un validateur externe.
- Les résultats LTV et de vérification des signatures n'ont pas encore été contrôlés par Adobe, veraPDF ou DSS.
- Les tests s'exécutent sur émulateur, pas sur un appareil ARM64 réel.
- La chaîne de compatibilité PDF prend en charge `minSdk 21` sur `main`/`0.3.0` (la `0.2.0` publiée reste à 23) ; les autres modules SDK restent à `minSdk 23`. Tous les modules sauf `bilanpdf-compose` sont compilés avec `compileSdk 35` (la chaîne de compatibilité a été vérifiée depuis un consommateur en `compileSdk 37.0`) ; `bilanpdf-compose` exige `compileSdk 37.1` à cause de Compose UI 1.13.1. Le module de compatibilité publié en `0.2.0` expose le sous-ensemble précédent jusqu'au prochain release.

## Contribution, support et licence

- Contribution : [CONTRIBUTING.md](CONTRIBUTING.md)
- Support et versions prises en charge : [SUPPORT.md](SUPPORT.md)
- Signalement de sécurité : [SECURITY.md](SECURITY.md)
- Règles de conduite : [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)
- Licence : [Apache License 2.0](LICENSE). BilanPDF est un projet de **BilanDesign** ; voir [NOTICE](NOTICE) et [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
