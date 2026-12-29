<p align="center">
  <img src="docs/images/logo-sdk.png" alt="BilanPDF logo" width="140">
</p>

<h1 align="center">BilanPDF</h1>

[![CI](https://github.com/bilandesign/bilanpdf-sdk/actions/workflows/ci.yml/badge.svg)](https://github.com/bilandesign/bilanpdf-sdk/actions/workflows/ci.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
[![Maven Central](https://img.shields.io/badge/maven-io.github.bilandesign-orange.svg)](https://central.sonatype.com/namespace/io.github.bilandesign)
[![minSdk](https://img.shields.io/badge/Android-minSdk%2023-green.svg)](#requirements)

[English](README.md) | [العربية](README.ar.md) | **Français**

🌐 [Sélection automatique de la langue sur GitHub Pages](https://bilandesign.github.io/bilanpdf-sdk/)

Une bibliothèque PDF open source et locale pour Android, écrite en Kotlin pour les documents arabes et latins. Elle fournit le rendu, une visionneuse paginée, une bibliothèque locale, la recherche textuelle, les annotations, l'OCR, des outils d'édition et la signature numérique, avec des liaisons Java, Jetpack Compose et Flutter.

- Aucun suivi et aucun service cloud : tout s'exécute sur l'appareil.
- 15 modules Maven, pour que les applications ne dépendent que de ce dont elles ont besoin.
- Licence Apache-2.0.

## BilanPDF SDK — quand le traitement PDF devient une expérience intégrée qui commence par l'arabe

À l'ère d'une transformation numérique accélérée, le format PDF reste l'un des formats les plus présents dans notre vie quotidienne. Des livres et programmes éducatifs aux contrats, rapports et documents administratifs, les institutions et les particuliers s'appuient sur le PDF pour conserver, échanger et documenter l'information.

Avec l'évolution des applications mobiles et sur tablette, l'utilisateur ne se contente plus d'ouvrir un document et de tourner ses pages. Il attend une expérience de lecture intelligente, une recherche rapide, la possibilité de prendre des notes, de modifier et de convertir des fichiers, et de traiter des documents numérisés — tout en préservant la confidentialité de ses données.

Mais construire cette expérience place les développeurs devant de nombreux défis. L'application a besoin d'un moteur de rendu des pages, d'outils d'extraction de texte, d'un système de recherche, d'une gestion des documents, de composants de reconnaissance optique de caractères, et d'outils d'édition et d'export. Ces défis s'accentuent avec la langue arabe, avec son sens d'écriture, ses formes de lettres et l'ordre de son texte.

C'est de là que naît l'idée de **BilanPDF SDK**, un ensemble logiciel open source de BilanDesign, conçu pour fournir une base complète afin de construire des applications PDF sur Android, avec une attention particulière à l'arabe, au traitement local et à la souplesse d'intégration.

La bibliothèque réunit un large éventail de capacités dans une architecture modulaire de 15 modules, permettant au développeur de créer une expérience de lecture simple ou une application avancée de gestion et de traitement de documents, selon les besoins de son projet.

---

## Une vision qui dépasse la simple lecture de fichiers PDF

La plupart des applications PDF partent d'une tâche claire : afficher les pages d'un document. Mais l'utilisateur qui lit un livre de plusieurs centaines de pages a besoin d'outils différents de l'employé qui remplit un formulaire administratif, de l'étudiant qui cherche un terme dans une fiche de cours, ou du développeur qui construit une plateforme de bibliothèque numérique.

BilanPDF aborde cette diversité à travers un ensemble de modules couvrant plusieurs étapes du traitement d'un document.

L'application peut ouvrir et afficher le fichier, puis extraire et indexer son texte, le rendre interrogeable, ajouter des annotations liées à des pages précises, enregistrer la progression de lecture, exécuter des opérations d'édition et produire de nouvelles versions dans plusieurs formats.

Cette architecture donne au développeur une grande latitude pour concevoir une expérience adaptée à son public. Une équipe peut n'utiliser que le module d'affichage pour construire un lecteur léger, tandis qu'une autre réunit les modules de stockage, de recherche, d'OCR et d'édition pour construire une application de gestion documentaire.

La valeur de cette approche apparaît lorsque le produit se développe avec le temps. Le développeur peut commencer avec un ensemble limité de fonctionnalités, puis ajouter d'autres modules au fur et à mesure de l'évolution des besoins des utilisateurs.

**BilanPDF SDK fournit une base logicielle capable d'évoluer avec le produit construit au-dessus d'elle.**

---

## L'arabe au cœur de la conception

La langue arabe occupe une place essentielle dans la philosophie de BilanPDF. Traiter des documents arabes exige de tenir compte du sens d'écriture de droite à gauche, de la liaison des lettres, des diacritiques (tashkeel), des variations de certaines formes orthographiques, et de la présence de textes mêlant arabe et latin sur une même page.

Un utilisateur peut écrire un mot sans diacritiques alors qu'il apparaît entièrement vocalisé dans le document. Il peut rechercher un mot avec un alif simple alors que le document utilise différentes formes d'alif et de hamza. Un mot peut apparaître dans un ordre visuel nécessitant un traitement pour devenir adapté à la recherche et à l'extraction.

BilanPDF traite ces aspects par des mécanismes de normalisation du texte arabe et d'amélioration de sa prise en charge lors de la recherche.

Ce traitement comprend la suppression des diacritiques et du tatweel lors de la préparation du texte à la recherche, l'unification de certaines formes de lettres, le traitement de certains caractères directionnels, ainsi que la prise en charge de certaines formes de réorganisation du texte arabe extrait.

Par exemple, le système de recherche peut gérer des différences telles que :

- `أمل` et `امل` après unification des formes d'alif et de hamza.
- `العِلْم` et `العلم` après suppression des diacritiques.
- `مدرسة` et `مدرسه` après unification du taa marbuta et du haa.
- `على` et `علي` après unification de l'alif maqsura et du yaa.

Ce traitement améliore les chances de trouver des résultats lorsque l'orthographe de l'utilisateur diffère du texte du document.

Le texte original reste disponible pour l'affichage, tandis que la version normalisée est utilisée pour la recherche et l'indexation.

Ces détails sont importants pour construire des applications destinées aux bibliothèques arabes, aux universités, aux centres de recherche, aux plateformes éducatives et aux institutions d'archivage qui traitent de grands volumes de documents.

### Prise en charge des langues latines également

L'attention portée au traitement du texte s'étend à l'anglais, au français, à l'espagnol, au portugais et à l'allemand.

Les mécanismes de normalisation traitent un certain nombre de signes diacritiques et de lettres composées des langues latines, ce qui aide l'utilisateur à rechercher avec une orthographe simplifiée.

Par exemple, des mots comme `École`, `niño`, `ação` et `Größe` peuvent être normalisés en formes adaptées à la recherche sans les marques d'origine (`ecole`, `nino`, `acao`, `grosse`).

L'application de lecture de référence propose également des interfaces traduites en six langues, avec l'arabe comme langue par défaut dans l'interface de l'application mentionnée dans la documentation du projet.

La bibliothèque combine ainsi un intérêt approfondi pour l'arabe et des capacités utiles aux applications multilingues.

---

## Une visionneuse PDF conçue pour une expérience de lecture flexible

Le module `bilanpdf-viewer` fournit un composant d'affichage de documents nommé `BilanPdfPageView`.

La visionneuse s'appuie sur PDFium pour dessiner les pages et propose des API permettant de contrôler le mode d'affichage, la navigation, le zoom et l'interaction avec le contenu du document.

Le développeur peut construire une expérience de lecture verticale proche des livres numériques, choisir un affichage horizontal adapté aux documents dont les pages se tournent successivement, ou activer l'affichage de deux pages côte à côte.

### Plusieurs modes d'affichage

La visionneuse prend en charge des options qui adaptent le document à l'appareil et au mode de lecture.

Parmi elles : le défilement vertical continu, l'affichage horizontal, le mode deux pages, l'ajustement de la page à la largeur ou à la hauteur, le contrôle du zoom, le mode nuit et l'alignement optionnel sur les limites des pages.

Le développeur peut utiliser ces capacités pour construire un lecteur adapté aux petits téléphones, puis étendre l'expérience d'affichage pour profiter de l'espace des tablettes.

### Naviguer dans le document

La bibliothèque propose des moyens d'aller à des pages précises, de suivre la page courante et de connaître le nombre de pages.

Elle prend également en charge l'interaction avec les liens internes et externes du document, afin que l'application puisse diriger l'utilisateur vers une autre page ou gérer un lien externe selon sa propre logique.

Ces capacités sont utiles dans les documents comportant de longues tables des matières ou des renvois entre chapitres et sections.

### Rotation de l'affichage

Les pages peuvent être tournées visuellement de 90, 180 et 270 degrés.

Ces angles s'appliquent à l'affichage, le document original restant inchangé. Les couches d'interaction tiennent compte de la nouvelle géométrie de la page pour les annotations, les liens et la sélection de texte.

Cette fonction est utile lorsqu'un utilisateur reçoit un document numérisé dans une orientation inadaptée, ou lorsqu'un fichier contient des pages à lire sous un angle différent.

---

## Des performances qui tiennent compte de la mémoire et de la taille du document

Les fichiers PDF diffèrent fortement par leur structure et leur taille. Un fichier peut contenir quelques pages de texte, tandis qu'un autre contient des centaines de pages d'images ou des graphiques haute résolution.

Lors de l'affichage d'un document sur un téléphone ou une tablette, la gestion de la mémoire devient un facteur essentiel de la stabilité de l'expérience de lecture.

L'architecture de la visionneuse intègre donc des mécanismes de gestion des images dessinées, de mise en cache des pages utilisées, de chargement des pages voisines et de traitement des pages de grande dimension.

### Mise en cache des pages

La visionneuse utilise un cache de type LRU pour conserver les pages récemment dessinées.

Lorsqu'un utilisateur revient sur une page déjà affichée dont l'image se trouve encore dans le cache, la visionneuse peut la réutiliser et réduire le besoin de la redessiner.

Le budget du cache est déterminé en fonction de la mémoire disponible pour l'application, ce qui aide à maîtriser la consommation des ressources.

### Dessin des grandes pages par tuiles

Lorsqu'il s'agit d'une page de très grande dimension ou d'un niveau de zoom élevé, dessiner la page entière en une seule image peut coûter cher en mémoire.

BilanPDF utilise pour ces cas un mécanisme de dessin par tuiles (`Tiles`).

Les parties nécessaires de la page sont dessinées selon la zone visible, tout en conservant la géométrie complète de la page. Ce mécanisme aide à traiter les documents de grandes dimensions et les niveaux de zoom élevés.

Les couches de sélection, d'annotations et de liens restent liées aux coordonnées de la page.

### Préchargement

La visionneuse tente de préparer les pages voisines pendant la lecture, dans des limites définies.

Lorsque l'utilisateur passe à la page suivante, certaines données d'affichage peuvent déjà être prêtes, ce qui aide à réduire le temps d'attente.

Ces mécanismes combinent l'utilisation de la mémoire disponible et la recherche d'une navigation fluide dans les documents.

---

## Une recherche textuelle conçue pour les documents arabes et multilingues

La recherche dans les documents est l'une des fonctions les plus importantes dont l'utilisateur a besoin lorsqu'il travaille avec des livres, des rapports et des documents longs.

Le module `bilanpdf-search` fournit des outils pour extraire, normaliser, indexer et rechercher le texte.

L'architecture du projet sépare le rendu des pages de l'extraction du texte.

Le rendu utilise PDFium, tandis que l'extraction du texte s'appuie sur PDFBox-Android dans l'architecture documentée du projet.

Cette séparation permet de faire évoluer chaque partie selon ses besoins et offre au développeur une interface dédiée à l'extraction du texte, utilisable de manière indépendante.

### Indexation du texte au niveau des pages

La bibliothèque stocke le texte extrait de manière à relier chaque page au document auquel elle appartient.

Le texte original est conservé à côté du texte normalisé utilisé pour la recherche, puis la structure d'indexation est mise à jour pour faciliter la récupération des pages correspondantes.

La version documentée actuelle s'appuie sur FTS5 avec SQLite intégré, et classe les résultats avec `bm25()`.

Cette structure aide à fournir des résultats classés selon leur pertinence par rapport à la requête, ce qui est important lorsque le mot recherché apparaît sur un grand nombre de pages.

### Recherche par mots et par préfixes

Le mécanisme de recherche prend en charge la correspondance directe et peut essayer la recherche par préfixe lorsqu'aucune correspondance exacte n'est trouvée, conformément au comportement documenté.

Cela améliore l'expérience de l'utilisateur lorsqu'il saisit une partie d'un mot ou lorsque le mot apparaît dans une forme plus longue.

Les extraits de résultats aident l'utilisateur à se faire une idée du contexte avant d'aller à la page concernée.

### Recherche dans les documents numérisés

La recherche prend encore plus d'importance avec les documents qui ne disposent pas de couche de texte extractible.

La recherche peut être combinée avec le module OCR afin que les pages numérisées deviennent indexables.

Cette intégration permet de construire une expérience qui traite les documents textuels et les documents image dans un même flux de travail, en utilisant la reconnaissance optique lorsque c'est nécessaire.

---

## Reconnaissance optique de caractères (OCR)

BilanPDF comprend un module OCR optionnel nommé `bilanpdf-ocr`.

Ce module repose sur Tesseract et inclut les données linguistiques arabe et anglaise conformément à la documentation du projet.

Il permet de convertir des images et des pages numérisées en texte utilisable pour la recherche, l'extraction et les traitements ultérieurs.

### Traitement des pages numérisées

De nombreux documents anciens contiennent des images de pages plutôt que du texte numérique.

Il peut s'agir de livres imprimés numérisés, de formulaires papier ou de rapports conservés sous forme d'images dans un PDF.

Le module OCR analyse l'image de la page et extrait le texte reconnaissable.

Il fournit des résultats comprenant le texte complet, des informations sur les lignes et les mots, leurs rectangles de position et les indicateurs de confiance disponibles dans le moteur de reconnaissance.

L'application peut utiliser ces données pour construire des fonctions telles que l'extraction de contenu, l'indexation ou le lien des résultats à des positions approximatives dans la page.

### Création de PDF interrogeables

La bibliothèque permet de créer des versions interrogeables de documents numérisés.

Le mécanisme de création traite les pages qui contiennent déjà du texte et ajoute une couche de texte invisible aux pages nécessitant une reconnaissance optique, conformément au flux de travail documenté.

Cette fonction aide à transformer les archives d'images en documents dont le contenu peut être recherché.

La création de la couche de texte prend également en charge l'utilisation de la police Amiri intégrée pour les textes arabes et latins.

### Ajout d'autres langues

L'architecture permet d'ajouter d'autres fichiers de données linguistiques pour Tesseract.

Le développeur peut préparer les données du français, de l'espagnol, du portugais ou de l'allemand lorsque son projet en a besoin.

Cela permet de maîtriser la taille de l'application et les langues intégrées selon le public cible.

### Limites de la qualité de reconnaissance

La précision de l'OCR dépend de la qualité de l'image, de la netteté du texte et de la nature du document.

Une résolution de numérisation faible, une mise en page complexe ou une impression ancienne de mauvaise qualité peuvent affecter les résultats. Il convient donc d'évaluer le moteur de reconnaissance à l'aide d'échantillons réels des documents que l'application traitera.

---

## Des outils d'édition PDF dans un même écosystème

Le module `bilanpdf-tools` fournit un large éventail d'opérations de traitement et d'édition de documents.

La documentation du projet mentionne **32 opérations** couvrant les pages, les formulaires, les images, les métadonnées, les pièces jointes, le caviardage sécurisé et chirurgical, le N-up, la comparaison de texte, la préparation PDF/A, l'optimisation, ainsi que plusieurs opérations de création et de modification de copies.

Le module s'appuie sur PDFBox-Android pour la plupart des opérations de traitement des fichiers, tandis que le caviardage chirurgical repose sur PDFium via Rust.

Les outils lisent la source et écrivent les résultats vers une nouvelle destination conformément à leurs interfaces documentées, ce qui aide l'application à gérer clairement l'original et les copies produites.

### Fusion de documents

L'application peut réunir plusieurs fichiers PDF en un seul fichier tout en conservant l'ordre des sources défini par l'appelant.

Cette fonction est utile pour regrouper des rapports séparés, réunir les chapitres d'un livre ou préparer un fichier unique à partir de plusieurs documents.

### Extraction et réorganisation des pages

La bibliothèque propose des opérations pour extraire des pages précises, supprimer des pages, les réorganiser et insérer des pages provenant d'un autre fichier.

Le développeur peut construire une interface permettant à l'utilisateur de choisir les pages souhaitées, puis de créer un nouveau document correspondant à ses choix.

L'extraction de pages prend en charge un ordre défini par l'appelant, ce qui offre à l'application une certaine souplesse pour créer des copies personnalisées.

### Rotation et recadrage des pages

Les outils d'édition permettent de faire pivoter des pages précises par multiples de 90 degrés.

Une opération de recadrage basée sur des marges relatives est également disponible pour ajuster la zone visible de la page selon les paramètres souhaités.

Ces outils sont utiles pour traiter des documents dont les orientations sont variées ou dont les marges ne conviennent pas à l'affichage.

### Ajout de numéros de page et de filigranes

Il est possible de créer des copies comportant des numéros de page selon des paramètres définis.

La bibliothèque permet également d'ajouter des filigranes textuels avec la police prise en charge dans l'implémentation actuelle.

Ces fonctions répondent à des besoins tels que la préparation de rapports pour révision ou la distribution de copies portant des mentions d'identification.

Le filigrane utilise Helvetica pour le texte Latin-1 et intègre la police Amiri fournie avec une mise en forme contextuelle limitée pour l'arabe ; la mise en forme OpenType complète reste une limite documentée.

### Traitement des images

Il est possible de créer un PDF à partir d'un ensemble d'images, chaque image étant placée sur une page distincte.

Une fonction permet également d'extraire les images d'un document PDF, en laissant l'application définir une destination pour chaque image ou l'ignorer.

Les outils prennent aussi en charge le placement d'une image à une position précise de la page, ce qui peut servir à ajouter un cachet visible ou un élément graphique.

### Compression de documents

La bibliothèque propose une fonction de compression PDF qui repose sur le retraitement et le réencodage des images lorsqu'ils permettent de réduire la taille.

Cette opération peut être utile pour les documents contenant de grandes images ou des pages numérisées.

Le gain dépend de la nature du fichier d'origine : les documents composés d'images en profitent davantage que les fichiers constitués principalement de texte et d'éléments vectoriels.

### Métadonnées

Les outils permettent de mettre à jour un certain nombre de propriétés du document, comme le titre, l'auteur, le sujet, les mots-clés et d'autres métadonnées prises en charge.

Cette fonction est utile pour préparer des fichiers à l'archivage ou pour organiser des documents dans des systèmes de gestion documentaire.

### Caviardage sécurisé et chirurgical

Le module d'outils propose deux opérations de caviardage (Redaction) pour les zones sensibles d'un document :

- **`RedactionMode.SECURE` (par défaut) :** redessine les pages concernées à un `DPI` défini et remplace leur contenu par une image après avoir tracé les rectangles en noir ; le texte et les images sous les zones caviardées ne peuvent plus être récupérés, tandis que les autres pages restent textuelles.
- **`RedactionMode.SURGICAL` (expérimental) :** supprime les objets PDFium et les annotations qui croisent les rectangles et trace des rectangles noirs par-dessus, tout en conservant le reste du texte et des éléments vectoriels. Il nécessite la bibliothèque native Rust/PDFium (`libbilanpdf_text.so`).

Les deux modes assainissent aussi les données sensibles au niveau du document avant d'écrire le résultat : entrées `/Info`, métadonnées XMP accessibles depuis le catalogue (catalogue, pages, ressources, Form XObjects et annotations), `/AcroForm` et annotations widget ou pièce jointe, fichiers intégrés, JavaScript (`OpenAction`, `/AA`, arbre de noms et actions d'annotation), signets, arbre de structure et mark info ; les annotations restantes des pages non concernées perdent leurs actions JavaScript. Il s'agit d'un nettoyage structurel, pas d'une garantie formelle contre toute construction cachée. Le mode chirurgical est expérimental, approximatif aux limites des objets et n'a pas été validé par un auditeur externe ; `SECURE` reste le mode par défaut et le plus sûr pour le contenu des pages.

---

## Création et remplissage de formulaires

Les formulaires PDF sont utilisés dans de nombreux secteurs, de l'éducation et de l'administration aux services professionnels et aux entreprises.

BilanPDF fournit des fonctions pour lire les champs d'un document, mettre à jour leurs valeurs et créer des types de champs interactifs.

Les types documentés comprennent les champs texte, les cases à cocher, les champs de liste de choix et les groupes de boutons radio.

Le développeur peut construire une interface qui présente les champs à l'utilisateur et lui permet de les remplir, puis enregistrer une nouvelle version du document avec les valeurs mises à jour.

Une opération permet d'intégrer l'apparence des champs de formulaire dans le contenu de la page via `flattenForm`.

Cette opération produit une copie qui affiche les valeurs dans le contenu de la page conformément au comportement de l'implémentation, ce qui est utile lorsque l'application doit produire un document complété.

---

## Annotations, surlignage et lecture interactive

Une lecture numérique efficace a besoin d'outils qui aident l'utilisateur à conserver ce qui compte pour lui dans le document.

BilanPDF fournit des modèles pour gérer les annotations et les surlignages, avec la possibilité de les afficher dans la visionneuse et d'exporter les types pris en charge vers des fichiers PDF.

### Sélection de texte

La visionneuse peut gérer des plages de texte liées aux coordonnées de la page.

Lorsque l'application fournit à la visionneuse les données textuelles appropriées, l'utilisateur peut sélectionner des mots, étendre la sélection et interagir avec le texte sélectionné.

Cette fonction aide à construire des outils de copie, de surlignage ou d'ajout de notes liées à une partie précise du document.

### Outils de surlignage

La visionneuse prend en charge le mode `MARKER`, avec le choix de la couleur et la gestion des événements d'ajout ou de suppression de surlignage.

L'interface fournit également une fonction pour annuler le dernier surlignage conformément aux capacités documentées.

L'application peut utiliser ces outils pour créer une expérience proche de celle de l'étudiant qui souligne un paragraphe important pendant ses études.

### Coordonnées stables selon la taille d'affichage

Les modèles d'annotations reposent sur des coordonnées relatives liées à la page.

Cette approche permet de garder les positions des annotations liées au contenu lorsque la taille d'affichage ou le niveau de zoom change.

Les couches d'affichage tiennent également compte des transformations utilisées pour le rendu de la page, y compris les cas de rotation pris en charge.

### Export des annotations

Le module `bilanpdf-annotations` fournit des fonctions de traitement des annotations lors de l'import ou de l'export.

L'application peut produire une copie PDF contenant les annotations prises en charge, tout en conservant le fichier original inchangé dans le chemin d'export documenté.

Cette capacité permet de créer une expérience de lecture personnalisée, puis de partager une copie du document avec des notes visibles lorsque c'est nécessaire.

---

## Une bibliothèque locale de documents intégrée

L'expérience de l'utilisateur ne s'arrête pas à l'ouverture d'un seul fichier. Les applications qui gèrent des livres, des rapports et des documents ont besoin d'un moyen d'organiser une grande collection de documents.

Le module `bilanpdf-storage` fournit une structure de stockage locale basée sur Room et prend en charge un certain nombre de fonctions de gestion de bibliothèque numérique et de données de lecture.

Ce module peut être utilisé pour construire une application qui conserve la liste des documents ajoutés par l'utilisateur, les emplacements depuis lesquels ils sont accessibles et les données de lecture qui leur sont associées.

### Gestion des documents

La structure permet d'organiser les documents et leurs emplacements en s'appuyant sur les mécanismes de stockage et d'accès aux fichiers d'Android.

L'application peut utiliser le Storage Access Framework pour traiter les documents choisis par l'utilisateur.

Cette approche aide à construire une application capable de traiter les fichiers sélectionnés par l'utilisateur via les interfaces appropriées du système.

### Favoris, étiquettes et organisation

La structure de la bibliothèque prend en charge des données qui aident à organiser les documents, comme les favoris, les étiquettes, les dossiers, l'historique de lecture et les statistiques.

Le développeur peut construire des interfaces pour afficher les livres favoris ou classer les documents selon des étiquettes définies par l'utilisateur.

Ces données peuvent aussi être utilisées dans des écrans qui présentent l'activité de lecture ou aident à retrouver les documents utilisés précédemment.

### Enregistrement de la progression de lecture

L'application peut stocker des informations qui aident à restaurer la position de lecture.

Lorsque l'utilisateur revient sur un document déjà ouvert, l'application peut utiliser les données enregistrées pour revenir à sa position précédente.

Cette capacité est particulièrement importante pour la lecture de livres longs ou de supports pédagogiques consultés sur plusieurs jours ou semaines.

### Notes et signets

La structure de stockage comprend des modèles pour les données de lecture personnelles, notamment les notes, les signets, les citations et les annotations.

Cela aide à construire une expérience dans laquelle la lecture conserve son contexte même après la fermeture du document ou le redémarrage de l'application.

Le développeur peut créer des écrans qui rassemblent les notes de l'utilisateur sur plusieurs documents ou affichent les signets associés à un livre précis.

### Sauvegarde et restauration

Le module comprend des capacités de sauvegarde et de restauration des données de la base de données conformément aux interfaces du projet.

Ces fonctions aident à protéger le travail de l'utilisateur dans l'organisation de sa bibliothèque et l'enregistrement de ses notes.

La décision de créer, gérer et stocker la sauvegarde reste de la responsabilité de l'application hôte.

---

## Comprendre l'identité d'un document et gérer les doublons

À mesure que les fichiers PDF s'accumulent, l'utilisateur peut trouver des copies identiques du même document dans différents dossiers.

Il peut y avoir une copie d'un livre dans le dossier Téléchargements, une autre dans le dossier Livres, et une troisième obtenue depuis une autre application.

Si l'application traite chaque fichier comme un document indépendant, les données de lecture et les notes risquent de se disperser entre des copies identiques du contenu.

BilanPDF propose des mécanismes pour ce scénario à travers le module des doublons et la structure d'identité du contenu.

### Empreintes du contenu

La bibliothèque utilise des empreintes SHA-256 dans ses mécanismes d'identification du contenu identique.

L'empreinte aide à relier l'identité du contenu aux octets et à la taille du fichier conformément au modèle du projet.

Des mécanismes de vérification au niveau des octets sont également disponibles dans les chemins de traitement des doublons.

### Un document logique, plusieurs emplacements

La documentation du projet décrit un modèle permettant de relier plusieurs emplacements à un même document logique lorsque leur identité de contenu correspond.

Cette structure permet à l'application de conserver les données de lecture liées au contenu tout en gérant séparément les emplacements des fichiers.

Si le contenu d'un fichier change à un emplacement, cet emplacement peut être séparé du document précédent conformément aux règles de liaison documentées.

### Conservation des données de lecture lors de la fusion

La structure décrit des politiques de traitement des données des documents lors de la fusion d'enregistrements identiques.

Ces politiques comprennent le transfert de données telles que les notes, les signets et les annotations, ainsi que le traitement des conflits de progression de lecture et d'indexation selon des règles définies.

Cette conception aide à réduire la dispersion des données lors de l'organisation de bibliothèques contenant des copies multiples du même contenu.

---

## Signatures numériques

BilanPDF comprend le module `bilanpdf-signatures` dédié aux signatures numériques dans les PDF.

Le module fournit des fonctions pour créer et vérifier des signatures numériques, et comprend des capacités documentées liées aux signatures PAdES, aux certificats, à l'horodatage et aux données de validation à long terme.

### Signatures visibles et invisibles

La bibliothèque prend en charge la création d'une signature numérique pouvant inclure une apparence visible sur la page conformément aux options de signature.

La page, la position et les dimensions peuvent être définies pour l'apparence visible prise en charge.

Une signature invisible peut également être créée pour le document selon les besoins de l'application.

### Vérification des signatures

Les interfaces de vérification fournissent des informations sur la validité de la signature et les données du certificat associé.

Les résultats du projet distinguent la validité mathématique de la signature du statut de confiance de la chaîne de certificats lorsque les racines de confiance appropriées sont fournies.

Cette distinction est importante lors de la construction d'une application qui affiche à l'utilisateur des informations de vérification de document.

### Horodatage

Le module prend en charge l'horodatage conformément aux capacités documentées, en utilisant RFC 3161.

L'application peut en bénéficier lorsqu'elle a besoin d'associer des informations temporelles à la signature.

Ces fonctions peuvent nécessiter une connexion à un service externe défini par l'application hôte.

### Données de validation à long terme

La documentation des versions récentes décrit des capacités comprenant DSS, VRI, les données de révocation des certificats (OCSP/CRL) et les horodatages d'archive dans les chemins de signature à long terme PAdES-LTA.

Ces fonctions aident à construire des applications qui doivent gérer des documents signés avec des données de validation supplémentaires.

La documentation du projet indique que les résultats n'ont pas encore été examinés par des outils de validation externes tels qu'Adobe ou veraPDF ; cette étape reste donc importante pour évaluer si les sorties répondent à des exigences d'entreprise précises.

---

## Export du contenu vers plusieurs formats

Le module `bilanpdf-export` fournit des fonctions qui aident l'application à extraire le contenu des documents PDF dans différents formats.

Il peut servir à construire des fonctions telles que l'extraction de texte, la création de résumés Markdown, l'export de pages en images ou la conversion d'un contenu textuel en DOCX.

### Export du texte

Le texte peut être extrait d'un document et exporté vers une destination définie par l'application.

Cette fonction permet d'utiliser le contenu dans d'autres opérations, comme l'analyse textuelle, la création d'index ou la préparation de documents dérivés.

### Export Markdown

La structure prend en charge les sorties Markdown, y compris les résumés des annotations prises en charge.

Le développeur peut l'utiliser dans des applications de prise de notes ou de gestion des connaissances personnelles.

### Export des pages en images

La bibliothèque peut dessiner des pages en images et les produire dans le format pris en charge par l'interface d'export.

Cette fonction est utile pour créer des aperçus de documents ou préparer des images pour afficher des pages précises en dehors de la visionneuse principale.

### Conversion du texte en DOCX

La bibliothèque fournit une conversion locale vers le format Word.

Cette conversion se concentre sur le contenu textuel et son organisation en paragraphes, en tenant compte du texte arabe et de son sens d'écriture conformément aux capacités documentées.

Le document produit peut différer de la conception visuelle du PDF d'origine, en particulier pour les mises en page complexes ou les pages contenant de nombreux éléments graphiques.

---

## Confidentialité des utilisateurs et traitement sur l'appareil

La confidentialité est l'un des principes fondamentaux mis en avant dans la documentation de BilanPDF.

Les fonctions de base de la bibliothèque s'exécutent sur l'appareil, notamment l'affichage des documents, l'extraction du texte, la recherche et le traitement local des fichiers.

Cette approche aide à construire des applications qui traitent des documents sensibles ou personnels dans l'environnement de l'appareil.

### Les données restent sous le contrôle de l'application

Lors de l'utilisation du module de stockage, les données de lecture sont enregistrées dans une base de données locale choisie par l'application.

Ces données peuvent comprendre la progression de lecture, les favoris, les étiquettes, les notes et les annotations.

L'architecture de l'application hôte détermine la manière de gérer, supprimer et sauvegarder ces données.

### Fonctionnement hors ligne

Les fonctions de base peuvent travailler sans dépendre d'une connexion Internet permanente.

Cela est utile dans les environnements où la connectivité est limitée, ou lorsque le développeur souhaite proposer une expérience de lecture et de traitement disponible en déplacement.

Certaines fonctions optionnelles peuvent se connecter à des services externes, comme certaines fonctions d'horodatage (TSA) et de récupération des données de validation (OCSP/CRL), lorsque l'application les active via des fournisseurs remplaçables.

### Contrôle par l'application hôte

La politique de confidentialité explique que la bibliothèque ne collecte pas elle-même de données personnelles et ne téléverse pas automatiquement les fichiers PDF vers un serveur.

L'application gère l'accès de l'utilisateur aux fichiers via les mécanismes Android appropriés.

Ce modèle aide à construire une expérience claire dans laquelle l'accès aux documents et aux données de lecture fait partie de la conception même de l'application.

---

## Une architecture modulaire de 15 modules

L'une des caractéristiques les plus marquantes de BilanPDF SDK est son architecture modulaire, qui permet au développeur de choisir les composants nécessaires à chaque projet.

Le développeur peut utiliser un module ou un ensemble de modules selon la nature de l'application. Pour les coordonnées Maven exactes et les modules à ajouter selon le type d'application, voir [Modules et dépendances](#modules-et-dépendances) et [docs/DEPENDENCIES.md](docs/DEPENDENCIES.md).

| Module | Rôle principal |
|---|---|
| `bilanpdf-core` | Cycle de vie des documents, contrats des moteurs, sources et données de base |
| `bilanpdf-engine-pdfium` | Implémentation du moteur de rendu des pages avec PDFium |
| `bilanpdf-viewer` | Visionneuse de pages PDF, zoom, interaction et sélection |
| `bilanpdf-compose` | Composants Jetpack Compose pour intégrer la visionneuse et les opérations du SDK |
| `bilanpdf-storage` | Stockage des documents, données de lecture et gestion de la bibliothèque |
| `bilanpdf-duplicates` | Empreintes du contenu et traitement des documents en double |
| `bilanpdf-search` | Extraction, normalisation, indexation et recherche du texte |
| `bilanpdf-annotations` | Import et export des annotations |
| `bilanpdf-tools` | Outils d'édition des pages, formulaires, images et fichiers, y compris le caviardage |
| `bilanpdf-signatures` | Signatures numériques et fonctions de vérification associées |
| `bilanpdf-ocr` | Reconnaissance optique et création de couches de texte pour les documents numérisés |
| `bilanpdf-export` | Export du texte, des images, des annotations et du DOCX |
| `bilanpdf-native` | Intégration du noyau de texte Rust, de la couche de texte PDFium native et du caviardage chirurgical |
| `bilanpdf-java` | Interfaces adaptées à Java |
| `bilanpdf-compat-androidpdfviewer` | Sous-ensemble compatible de l'API AndroidPdfViewer (Java/Kotlin et Android Views uniquement) |

### Flexibilité dans le choix des composants

Si l'application a seulement besoin d'afficher des fichiers PDF, le développeur peut se concentrer sur les modules liés à l'ouverture, au rendu et à l'affichage.

S'il construit une application intégrée de gestion documentaire, il peut ajouter le stockage, la recherche, les annotations et les outils d'édition.

Les modules OCR, signatures et export deviennent des options à inclure lorsque l'expérience de l'utilisateur le demande.

Cette organisation aide à répartir les responsabilités du projet et à clarifier les relations entre les composants.

### Répartition des responsabilités

Chaque module conserve un domaine d'action relativement clair.

Le moteur gère le rendu des pages, la visionneuse les présente à l'utilisateur, tandis que les modules de recherche, de stockage et d'édition répondent à leurs propres besoins.

Cette séparation aide les équipes de développement à travailler sur des parties précises, à les tester et à les faire évoluer de manière organisée.

---

## Prise en charge de Kotlin et Java

BilanPDF SDK est conçu dans l'écosystème Android avec Kotlin, avec des interfaces utilisables depuis Java.

La structure permet au développeur de créer, ouvrir et gérer des documents via les interfaces de base du projet.

Le module `bilanpdf-java` fournit des interfaces adaptées à Java pour un certain nombre de fonctions qui reposent en interne sur les mécanismes asynchrones de Kotlin, notamment `PdfToolsJava`, `SearchJava`, `PdfSignerJava`, `DocumentExporterJava`, `LibraryJava`, `ReadingJava`, `AnnotationsJava` et `JavaPdfViewListeners`.

Cela aide les équipes Android qui ont des applications Java existantes ou un code mêlant Java et Kotlin.

### Des interfaces adaptées à l'intégration

La structure comprend des interfaces pour des opérations telles que la recherche, les outils d'édition, l'export et certaines fonctions de gestion des données et de signature.

Les interfaces dédiées réduisent le besoin de créer des couches de conversion personnalisées dans chaque application.

La documentation du projet rappelle que les opérations bloquantes doivent être exécutées en dehors du thread principal de l'interface utilisateur afin de ne pas nuire à la réactivité de l'application.

---

## Intégration avec Jetpack Compose

Le module `bilanpdf-compose` offre une large couverture pour utiliser le SDK dans des interfaces Jetpack Compose.

`BilanPdfViewer` permet d'afficher un document dans une interface Compose, avec `BilanPdfViewerState` et `rememberBilanPdfViewerState` pour contrôler la page courante, le nombre de pages et les commandes d'affichage.

### Expérience déclarative

Le développeur peut définir des options comme le mode d'affichage, l'ajustement, le mode deux pages, l'alignement sur les pages et le mode nuit dans les paramètres du composant.

Les événements de rendu, de liens, de sélection de texte et d'annotations peuvent être gérés conformément aux interfaces disponibles.

### Gestion du cycle de vie de l'affichage

`BilanPdfDocumentViewModel` et `BilanPdfDocumentHost` assurent la gestion du cycle de vie des documents dans Compose, avec les états `Idle`, `Loading`, `Ready`, `Failed` et `Closed`, en différant la fermeture du document précédent jusqu'à la sortie de l'ancienne visionneuse de la composition, et en fermant le document lors de la libération du ViewModel.

### Opérations du SDK depuis Compose

`BilanPdfComposeKit` et `rememberBilanPdfComposeKit` fournissent des interfaces prêtes à l'emploi au-dessus des modules du SDK :

- `BilanPdfComposeTools` : les 32 outils PDF, les formulaires et le caviardage sécurisé et chirurgical.
- `BilanPdfComposeStorage` : recherche et indexation, bibliothèque, données de lecture, sauvegarde et restauration.
- `BilanPdfComposeOcr`, `BilanPdfComposeSigning` et `BilanPdfComposeExport` : OCR, signature, export et import.
- `BilanPdfOperationState` et `rememberBilanPdfOperationState` : suivi de l'état d'exécution, du résultat et de l'erreur.

Le module Compose est couvert par **14 tests instrumentés** portant sur la visionneuse, l'état, le cycle de vie ViewModel/Host, le cycle de vie du document mémorisé, les outils, les formulaires, le caviardage sécurisé, la recherche, la bibliothèque, la lecture, la sauvegarde, l'OCR, la signature et l'export. Le caviardage chirurgical est transmis à `PdfTools` et nécessite la bibliothèque native Rust, tandis que le test Compose couvre le caviardage sécurisé. `bilanpdf-duplicates` ne fait pas partie du Kit mais reste appelable directement depuis Kotlin/Compose, et `bilanpdf-compat-androidpdfviewer` n'est pas encapsulé car AndroidPdfViewer elle-même ne propose pas d'API Compose native.

---

## Flutter et une expérience de développement partagée

Le projet comprend un plugin Flutter nommé `bilanpdf_flutter`.

Le plugin permet d'intégrer la visionneuse BilanPDF dans des applications Flutter sur Android, avec un ensemble d'interfaces de contrôle depuis Dart.

Le développeur peut ouvrir un document, naviguer entre les pages, contrôler le zoom, les modes d'affichage et la rotation, et écouter des événements tels que le changement de page, la sélection de texte et le clic sur un lien.

### Fonctions de traitement depuis Flutter

Sur Android, le plugin expose **les 32 outils PDF**, ainsi que les formulaires (lecture, remplissage et création), la recherche, l'import et l'export des annotations, la bibliothèque locale (étiquettes, dossiers, statistiques, sauvegarde et restauration), les données de lecture (signets, notes, citations), l'OCR et la création de PDF interrogeables, la signature numérique, l'export DOCX/HTML et le caviardage sécurisé et chirurgical (`redact`).

Ces intégrations aident le développeur à construire une interface Flutter tout en s'appuyant sur l'implémentation du SDK sur Android.

### Tests et vérification

Le projet couvre le plugin par **28 tests Dart**, ainsi qu'un test d'intégration réel sur l'émulateur vérifiant la visionneuse, la recherche, les formulaires, les annotations, les outils, le filigrane, le caviardage sécurisé, le DOCX, l'OCR, le remplissage de formulaire, la bibliothèque, la sauvegarde et les données de lecture.

Le caviardage chirurgical est disponible dans l'interface Flutter mais nécessite la bibliothèque native Rust qui n'est pas intégrée dans l'APK d'exemple ; le test d'intégration couvre donc uniquement le caviardage sécurisé.

### État d'iOS

Le projet comprend une implémentation initiale en Swift basée sur PDFKit dans l'intégration Flutter.

La documentation du projet indique que cette implémentation n'a pas encore été compilée ni testée sur macOS avec Xcode.

Les capacités écrites comprennent l'affichage de base, la navigation et certaines interactions avec le document, tandis que des fonctions comme la compression, la signature et la bibliothèque locale ne sont pas implémentées dans ce chemin (`not_implemented`).

Android reste donc la plateforme la plus mature et la plus testée du projet, et le chemin iOS nécessite une vérification pratique avant toute utilisation en production.

---

## Couche de compatibilité AndroidPdfViewer

BilanPDF comprend `bilanpdf-compat-androidpdfviewer`, un module de compatibilité qui fournit de nouveau le paquet `com.github.barteksc.pdfviewer` au-dessus de BilanPDF.

Il remplace uniquement la dépendance pour les applications dont l'usage reste dans le sous-ensemble d'API pris en charge (voir [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md)). Supprimez entièrement la dépendance AndroidPdfViewer d'origine pour éviter les classes en double, puis ajoutez :

```kotlin
implementation("io.github.bilandesign:bilanpdf-compat-androidpdfviewer:0.2.0")
```

Le module nécessite `compileSdk 37.1` et `minSdk 23`, et fournit transitivement `bilanpdf-core`, `bilanpdf-viewer`, `bilanpdf-engine-pdfium` et `pdfium-android`. L'artefact publié `0.2.0` ne contient que le sous-ensemble initial ; les sources sur `main` (non publiées) l'étendent avec `fromStream`/`fromSource`, `pages`/`password`/`pageFitPolicy`, les poignées de défilement, les gestionnaires de liens, tous les écouteurs hérités, les contrôles de zoom/navigation et `recycle()` réutilisable, avec des approximations et limites documentées. Ce n'est toujours pas une réimplémentation complète de toutes les classes ni du comportement interne d'AndroidPdfViewer. Il prend en charge Java/Kotlin avec Android Views uniquement et ne fournit pas d'API native pour Jetpack Compose (la demande dans l'Issue #1158 reste ouverte) ni pour Flutter. Il n'est donc pas encapsulé dans `bilanpdf-compose` ; les applications Compose utilisent directement `BilanPdfViewer`, et les applications Flutter utilisent le plugin. L'utilisation de l'ancien `PDFView` dans `AndroidView` est techniquement possible comme pont de migration, mais elle ne constitue pas une API Compose officielle et n'est pas couverte par les tests Compose.

La vérification du comportement réel de l'application et le test des fonctions sur lesquelles elle s'appuie restent nécessaires lors de toute migration entre bibliothèques. Les détails se trouvent dans [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md).

---

## Noyau Rust optionnel

Le projet contient un noyau partagé écrit en Rust.

Ce noyau implémente certaines opérations de traitement du texte, comme la normalisation et des fonctions liées au sens d'écriture et à l'ordre du texte, en plus de la **couche de texte PDFium native** (`NativePdfText` via `FPDFText_*`) et du **caviardage chirurgical** via PDFium.

Un mécanisme relie le noyau à Android via JNI, avec une implémentation de repli en Kotlin pour le traitement du texte dans l'architecture documentée.

### Unification du traitement du texte

L'utilisation d'un noyau partagé peut aider à maintenir la cohérence des résultats de traitement du texte entre différents environnements.

Ce point est important lorsque la recherche et l'indexation reposent sur des règles de normalisation qui doivent être proches d'une plateforme à l'autre.

La documentation du projet décrit des tests de parité entre les deux implémentations, ainsi que des mesures de performance pour certaines opérations du noyau, avec **20 tests Rust réussis**.

Les résultats de performance doivent être lus dans le cadre de leurs conditions de test, car leur impact dans l'application complète dépend du type de documents, du volume de données et de l'appareil utilisé.

---

## Web et WASM

Le travail du projet s'étend aux technologies web via WebAssembly et JavaScript.

La documentation des versions récentes décrit un noyau de texte partagé compilé en WASM, une enveloppe JavaScript avec des types TypeScript, une démonstration d'affichage basée sur pdf.js, des fonctions OCR utilisant tesseract.js et un stockage local via IndexedDB dans le périmètre documenté.

La documentation indique que certains de ces composants ont été vérifiés dans un navigateur fonctionnant sans interface graphique (Chrome headless).

### Limites actuelles

Le paquet SDK Web complet reste inachevé selon le registre du projet.

Aucun paquet npm publié n'est documenté dans l'état examiné, et il n'existe pas encore de parité complète avec les fonctions Android ni de signature numérique sur le Web.

Le travail Web constitue une base pour développer des capacités partagées et étendre la couverture des plateformes à l'avenir ; il convient de consulter la matrice de prise en charge pour connaître l'état de chaque fonction.

---

## Compatibilité Android et gestion des ressources

La bibliothèque cible Android à partir de l'API 23 conformément aux paramètres documentés du projet.

Les modules d'affichage et de traitement utilisent des ressources de natures diverses : mémoire des images, documents ouverts, flux de fichiers et bibliothèques natives.

La documentation du projet met donc l'accent sur les règles de propriété et de fermeture des ressources.

### Cycle de vie du document

L'appelant est responsable de la fermeture du document lorsqu'il n'est plus nécessaire dans les interfaces qui lui accordent cette propriété.

La visionneuse possède ses propres ressources d'affichage, qui peuvent être libérées via `release()`.

Ces règles aident à clarifier les responsabilités lors de l'intégration de la bibliothèque dans des applications comportant plusieurs écrans ou des opérations en arrière-plan.

### Gestion des erreurs

La bibliothèque fournit des types d'erreur pour des cas tels qu'un document fermé, une demande de page hors limites ou l'utilisation d'une source non prise en charge.

L'application peut utiliser ces cas pour afficher des messages compréhensibles à l'utilisateur et organiser son flux de travail.

### Compatibilité avec les pages mémoire de 16 Ko

La documentation accorde une attention à la compatibilité des bibliothèques natives avec les appareils Android utilisant des pages mémoire de 16 Ko.

Les étapes de vérification comprennent le contrôle des composants de bibliothèques natives et des paquets d'application, ainsi que l'exécution de scénarios d'affichage réels dans un environnement adapté.

La documentation du projet enregistre des résultats réussis sur un émulateur prenant en charge cette taille de page, notamment `libbilanpdf_text.so` et le paquet de test Android qui le contient.

Les tests sur de vrais appareils ARM64 et les mesures de performance sur du matériel physique restent des aspects à vérifier davantage selon la matrice de prise en charge.

---

## Une expérience d'utilisation adaptée à différents domaines

L'ensemble des fonctions de BilanPDF permet de construire des produits répondant à des besoins variés.

### Applications de lecture de livres

Une équipe de développement peut construire un lecteur de livres prenant en charge le défilement vertical ou l'affichage horizontal, le zoom, le mode nuit, les signets et le surlignage.

Les fonctions de recherche arabe aident à accéder aux mots et expressions dans les livres.

Le stockage local peut enregistrer la progression de lecture et les notes.

### Applications éducatives

Les plateformes éducatives peuvent utiliser la visionneuse, les outils de sélection et les annotations pour proposer des fiches de cours et des manuels interactifs.

L'application peut aider l'étudiant à mettre en évidence les paragraphes importants, à ajouter des notes et à rechercher des termes.

L'OCR peut être intégré pour traiter certains supports pédagogiques numérisés.

### Archivage numérique

Les applications d'archivage ont besoin d'organiser les documents, d'extraire le texte et de rechercher dans le contenu.

Le stockage, les empreintes, l'indexation et l'OCR peuvent être combinés pour construire un flux de travail traitant à la fois les fichiers textuels et les fichiers image.

Les mécanismes de détection des doublons aident à organiser les documents identiques lorsqu'ils existent à plusieurs emplacements.

### Applications métier

Les applications métier peuvent avoir besoin de lire et remplir des formulaires, de fusionner des rapports et d'extraire des pages précises.

Les modules d'édition, d'affichage et d'export fournissent une base pour construire ces fonctions dans une même interface d'application.

Les capacités de signature numérique peuvent être évaluées lorsque la nature des documents l'exige, en tenant compte des exigences de validation et d'accréditation de l'organisation.

### Applications de gestion des connaissances

Les applications de connaissances personnelles peuvent utiliser la recherche, les annotations, les notes et l'export pour construire une expérience qui réunit les documents et ce que l'utilisateur écrit à leur sujet.

Les interfaces Markdown et texte aident à transférer certains contenus vers d'autres outils pris en charge par l'application.

### Outils PDF spécialisés

Une application peut se concentrer sur une opération précise, comme la fusion de fichiers, l'extraction d'images, l'organisation des pages ou la conversion de documents en versions interrogeables.

L'architecture modulaire permet d'utiliser uniquement les modules qui répondent à la fonction principale du produit.

---

## Tests et crédibilité de l'état de prise en charge

L'évaluation d'une bibliothèque PDF repose sur la compréhension des fonctions implémentées et des environnements dans lesquels elles ont été testées.

Le projet BilanPDF documente les résultats des tests JVM et des tests Android nécessitant un appareil ou un émulateur, ainsi que les tests Rust et certaines vérifications pour d'autres plateformes.

Les domaines de test documentés comprennent l'ouverture des documents et le rendu des pages, la gestion du cycle de vie, les migrations de base de données, la recherche, les opérations d'édition, l'OCR et les différentes interfaces.

La matrice de prise en charge examinée mentionne **129 tests JVM, 204 tests sur appareil, 20 tests Rust et 28 tests Dart**, en plus du test d'intégration Flutter sur appareil, tous réussis lors de la dernière exécution documentée.

Ces chiffres reflètent un état documenté du projet à une date donnée et peuvent évoluer avec la mise à jour des modules et des tests.

### Vérification des plateformes

La documentation indique clairement qu'Android est le chemin le plus testé.

iOS nécessite une compilation et une exécution sur macOS avec Xcode, tandis que le Web dispose de composants vérifiés dans un périmètre limité, avec un travail en cours pour compléter le paquet.

La documentation souligne également l'importance des tests sur appareils réels, en particulier les appareils ARM64, et de l'évaluation de la mémoire et des performances avec des documents réalistes.

Cette clarté aide les équipes de développement à déterminer ce qu'elles doivent tester avant d'adopter la bibliothèque dans leur produit.

---

## Un projet open source sous licence Apache 2.0

BilanPDF SDK est proposé sous licence Apache License 2.0.

La licence autorise l'utilisation, la modification et la distribution du projet selon ses conditions, ce qui le rend disponible pour les projets open source et commerciaux.

Le développeur doit respecter les avis de licence et les exigences des composants tiers utilisés par le projet.

Les dépôts et la documentation contiennent les fichiers de licence et d'avis des composants concernés.

### Une communauté ouverte aux contributions

Le projet accueille les contributions, notamment les corrections de bugs, le développement de fonctionnalités, l'amélioration de la documentation, l'ajout d'exemples et les résultats de tests sur différents appareils et plateformes.

Les rapports sur appareils réels sont particulièrement précieux dans les domaines qui n'ont pas encore été suffisamment vérifiés.

Les directives de contribution expliquent les exigences de test, la mise à jour du journal des modifications et la documentation des interfaces publiques.

### Compréhension de l'implémentation

L'open source permet aux équipes de développement de lire l'implémentation, de comprendre le traitement des documents et de suivre l'évolution des interfaces.

L'équipe peut évaluer dans quelle mesure les décisions techniques conviennent à ses besoins et construire ses intégrations selon l'architecture du projet.

---

## Une expérience d'intégration pensée pour les développeurs

Les modules Android sont publiés via Maven avec des identifiants dans l'espace de noms `io.github.bilandesign`.

Le développeur peut ajouter les modules nécessaires à un projet Gradle, puis utiliser leurs interfaces depuis Kotlin, Java ou Compose selon le type d'application.

La version `0.2.0` (15 modules) est publiée sur Maven Central ; la version `0.1.0` (14 modules) reste également disponible.

La documentation du projet fournit des exemples pour ouvrir des documents, créer et contrôler la visionneuse et gérer les ressources.

Il existe également des exemples Flutter et des interfaces écrites pour d'autres plateformes, avec un état de prise en charge documenté pour chacune.

### Commencer par un projet simple

Le produit peut commencer par ouvrir un document PDF depuis une source définie par l'application et l'afficher dans un écran Android.

L'équipe peut ensuite ajouter le contrôle de la navigation, du zoom et des modes d'affichage.

À mesure que les besoins évoluent, la recherche, les annotations et le stockage local peuvent être introduits progressivement.

### Évolution vers un produit intégré

Un simple écran de visionneuse peut devenir un lecteur doté d'une bibliothèque de documents, de pages de recherche, de signets et de notes.

Le produit peut ensuite s'étendre à l'OCR, à l'édition de fichiers, à la gestion des formulaires et à l'export.

L'architecture modulaire aide à organiser cette évolution afin que les responsabilités de chaque partie restent claires.

---

## Qu'est-ce qui rend BilanPDF adapté aux projets arabes ?

L'importance de BilanPDF pour les projets arabes vient de la réunion de plusieurs capacités dans une même architecture.

La valeur commence par l'affichage des documents, s'étend à la normalisation du texte arabe pour la recherche, à la prise en charge de l'OCR arabe, à la gestion du sens d'écriture dans les aspects pris en charge et à la fourniture de sorties textuelles utilisables à l'export.

Ces capacités aident le développeur arabe à construire une expérience qui tient compte des caractéristiques des textes que son public traite quotidiennement.

Lorsqu'un étudiant recherche un mot dans un livre arabe, le traitement des diacritiques et des formes de lettres a un effet direct sur la qualité des résultats.

Lorsqu'un utilisateur convertit un document numérisé en texte, la qualité de la prise en charge de l'arabe par l'OCR devient un facteur d'exploitabilité du contenu.

Lorsqu'un utilisateur enregistre ses notes et revient au livre plus tard, la gestion des données de lecture fait partie de l'expérience intégrée.

Ensemble, ces capacités fournissent une base adaptée aux applications arabes et multilingues.

---

## Limites à connaître lors de l'évaluation de la bibliothèque

BilanPDF propose un large éventail de fonctions, mais son évaluation pour un projet de production exige de comprendre l'état réel de la prise en charge.

Android est la plateforme principale où les tests sont documentés le plus largement.

L'implémentation iOS nécessite une vérification par compilation et exécution, tandis que le chemin Web reste partiel.

Certaines fonctions de signature à long terme (LTV) et le caviardage chirurgical nécessitent une validation externe supplémentaire ; le caviardage chirurgical est expérimental, requiert la bibliothèque native Rust et reste approximatif aux limites des objets. Les deux modes de caviardage appliquent un nettoyage structurel au niveau du document (métadonnées Info/XMP, AcroForm/widgets, fichiers intégrés/JavaScript, actions, signets, arbre de structure, métadonnées de pages et de ressources), qui n'est pas une garantie formelle contre toute construction cachée.

La conversion DOCX se concentre sur le texte et ne garantit pas la restauration de la mise en page visuelle d'origine du document.

La qualité de l'OCR dépend de la qualité des images et des documents utilisés.

Dans Compose, `bilanpdf-duplicates` n'est pas encapsulé dans le Kit mais reste appelable directement, et `bilanpdf-compat-androidpdfviewer` n'est pas encapsulé car AndroidPdfViewer prend en charge Java/Kotlin et Android Views uniquement.

Les tests de performance et de mémoire sur appareils réels restent importants, en particulier dans les applications qui traitent de gros fichiers ou utilisent intensivement la visionneuse.

La connaissance de ces limites permet de définir un plan de test réaliste adapté au produit et aux exigences de son public.

---

## BilanPDF SDK dans un contexte plus large

BilanPDF SDK peut être considéré comme une plateforme pour construire des expériences documentaires dans les applications Android, avec de multiples interfaces pour les développeurs et des voies d'extension vers des plateformes supplémentaires.

La bibliothèque combine l'affichage, la recherche, le stockage, l'OCR, l'édition, l'export et les données de lecture dans une conception qui permet d'assembler les fonctions selon les besoins.

La langue arabe occupe une place claire dans la conception du traitement du texte, de la recherche et de l'OCR.

La bibliothèque s'appuie sur PDFium pour le rendu des pages, PDFBox-Android pour certains aspects du traitement des documents et de l'extraction du texte, Tesseract pour l'OCR, Room pour le stockage local des données, ainsi que sur un noyau Rust optionnel pour le traitement du texte et le caviardage chirurgical.

Ces composants sont organisés en modules que le développeur peut utiliser pour construire différentes fonctions, en s'appuyant sur les interfaces Kotlin, Java, Compose et Flutter sur Android.

---

## Conclusion

**BilanPDF SDK** est un ensemble open source qui fournit une base complète pour construire des applications PDF, avec un accent particulier sur l'arabe, le traitement local et la souplesse d'intégration.

Il permet au développeur d'afficher des documents, de gérer l'expérience de lecture, de rechercher du texte, de traiter les pages, les formulaires et les images, d'ajouter des annotations, d'utiliser l'OCR et d'exporter du contenu.

Il fournit également une structure pour stocker les données de lecture, gérer les bibliothèques locales et traiter le contenu en double, ainsi que des fonctions de signature numérique dont les limites et l'état des tests sont décrits dans la documentation du projet.

L'organisation modulaire de la bibliothèque donne aux équipes de développement la liberté de choisir les capacités nécessaires à chaque produit, puis de les étendre au fur et à mesure de l'évolution des besoins des utilisateurs.

Que l'objectif soit de construire un lecteur de livres arabes, une application éducative, un outil de gestion documentaire ou une boîte à outils de traitement PDF, BilanPDF SDK propose un ensemble de composants utilisables dans une même architecture.

**BilanPDF SDK de BilanDesign**

Une bibliothèque PDF open source, à vocation arabe et aux capacités multiples, conçue pour offrir aux développeurs une base souple leur permettant de construire des expériences intégrées de lecture et de traitement de documents sur Android, avec le développement continu de ses capacités sur différentes plateformes.

## Plateformes prises en charge

| Langue / plateforme | État |
|---|---|
| Kotlin (Android) | ✅ pris en charge |
| Java (Android) | ✅ pris en charge |
| Jetpack Compose | ✅ pris en charge : visionneuse, cycle de vie ViewModel/Host, les 32 outils PDF (le caviardage chirurgical nécessite la bibliothèque native Rust), formulaires, recherche, bibliothèque/lecture/sauvegarde, OCR, signature et export ; 14 tests instrumentés |
| Flutter (Android) | 🟡 large couverture (les 32 outils PDF sont exposés) ; 28 tests Dart et un test d'intégration sur appareil |
| iOS (Swift, plugin Flutter) | 🟡 implémentation écrite, **pas encore compilée ni testée** |
| Web (WASM/JS) | 🟡 noyau de texte, démo navigateur, OCR et bibliothèque IndexedDB vérifiés dans Chrome headless ; pas encore de paquet npm ni de signature Web |

`bilanpdf-compat-androidpdfviewer` fournit un sous-ensemble compatible de l'API Java/Kotlin Android Views d'AndroidPdfViewer uniquement (voir le périmètre pris en charge dans [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md)). AndroidPdfViewer ne dispose pas d'API native pour Jetpack Compose ou Flutter ; les applications Compose utilisent donc `bilanpdf-compose` et les applications Flutter utilisent le plugin ; voir [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md).

Voir [docs/SUPPORT_MATRIX.md](docs/SUPPORT_MATRIX.md) pour le détail par module de ce qui est testé ou non vérifié, et pour savoir comment signaler des résultats sur d'autres plateformes ou appareils.

## Modules et dépendances

Chaque module est publié séparément sous
`io.github.bilandesign:<module>:0.2.0` sur Maven Central. N'ajoutez que les
modules utilisés par votre application. Consultez
[docs/DEPENDENCIES.md](docs/DEPENDENCIES.md) pour le guide détaillé par module
(en arabe) : coordonnées Maven, dépendances transitives, exemples d'utilisation
et dépannage.

### Quelles dépendances ajouter ?

| Type d'application | Ajouter dans Gradle | Remarques |
|---|---|---|
| Android Views (Kotlin/Java) avec les API BilanPDF | `bilanpdf-viewer:0.2.0` + `bilanpdf-engine-pdfium:0.2.0` | `bilanpdf-viewer` n'inclut **pas** le moteur PDFium ; ajoutez-le séparément. `bilanpdf-core` vient avec `bilanpdf-viewer`. Ajoutez les autres modules seulement au besoin |
| Jetpack Compose | `bilanpdf-compose:0.2.0` + `bilanpdf-engine-pdfium:0.2.0` | `bilanpdf-compose` apporte core, viewer, tools, search, storage, OCR, signatures, export et annotations, mais **pas** le moteur |
| Java avec façades bloquantes | `bilanpdf-java:0.2.0` + `bilanpdf-engine-pdfium:0.2.0` | `bilanpdf-java` n'inclut pas le moteur |
| Remplacer AndroidPdfViewer dans une application Android Views existante | `bilanpdf-compat-androidpdfviewer:0.2.0` uniquement | Supprimez entièrement la dépendance AndroidPdfViewer d'origine. Ne couvre que le sous-ensemble d'API décrit dans [docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md) et exige `compileSdk 37.1` et `minSdk 23`. Pas pour Compose ni Flutter |
| Flutter | plugin dans [flutter/bilanpdf_flutter](flutter/bilanpdf_flutter) | Pas une dépendance Maven |

**Important :**

- `bilanpdf-viewer` et `bilanpdf-compat-androidpdfviewer` ne sont pas
  interchangeables : le premier fournit l'API BilanPDF `BilanPdfPageView`, le
  second fournit l'ancienne API `com.github.barteksc.pdfviewer.PDFView`.
- Ne conservez **pas** AndroidPdfViewer (`io.github.oothp:android-pdf-viewer` ou
  `com.github.barteksc:AndroidPdfViewer`) avec
  `bilanpdf-compat-androidpdfviewer` : les deux définissent le paquet
  `com.github.barteksc.pdfviewer` et provoquent des classes en double.
- Le rendu exige d'ajouter explicitement `bilanpdf-engine-pdfium` avec
  `bilanpdf-viewer`, `bilanpdf-compose` et `bilanpdf-java`.

<a id="installation"></a>

### Exemples d'installation

Android Views (Kotlin/Java) :

```kotlin
dependencies {
    implementation("io.github.bilandesign:bilanpdf-viewer:0.2.0")
    implementation("io.github.bilandesign:bilanpdf-engine-pdfium:0.2.0")
}
```

Jetpack Compose :

```kotlin
dependencies {
    implementation("io.github.bilandesign:bilanpdf-compose:0.2.0")
    implementation("io.github.bilandesign:bilanpdf-engine-pdfium:0.2.0")
}
```

Remplacer AndroidPdfViewer (supprimez d'abord l'ancienne dépendance ; Android Views uniquement) :

```kotlin
dependencies {
    implementation("io.github.bilandesign:bilanpdf-compat-androidpdfviewer:0.2.0")
}
```

Le code `PDFView` existant reste dans le sous-ensemble pris en charge, par exemple
`pdfView.fromAsset("book.pdf").defaultPage(0).onPageChange(...).onLoad(...).load();`
et `pdfView.jumpTo(page, true);`. Voir
[docs/ANDROIDPDFVIEWER_COMPAT.md](docs/ANDROIDPDFVIEWER_COMPAT.md) pour la liste
exacte des API implémentées et manquantes.

Tous les modules :

| Module | Rôle |
|---|---|
| `bilanpdf-core` | Cycle de vie des documents, contrat des moteurs, sources, métadonnées, liens, erreurs |
| `bilanpdf-engine-pdfium` | Moteur de rendu PDFium (Android) ; à ajouter explicitement avec viewer/compose/java |
| `bilanpdf-viewer` | `BilanPdfPageView` : visionneuse paginée, sélection, marqueur, liens, annotations, tuiles |
| `bilanpdf-compose` | Enveloppes Jetpack Compose (`BilanPdfViewer`, cycle de vie ViewModel/Host, outils, stockage, OCR, signature, export, kit) |
| `bilanpdf-storage` | Base de données Room, bibliothèque SAF, données de lecture, index de recherche, sauvegarde/restauration |
| `bilanpdf-duplicates` | Empreintes SHA-256, regroupement des doublons et vérification octet par octet |
| `bilanpdf-search` | Extraction du texte, normalisation, recherche FTS et classement BM25 |
| `bilanpdf-annotations` | Export/import des annotations vers PDF |
| `bilanpdf-tools` | 25 opérations d'édition PDF (fusion, séparation, formulaires, compression, caviardage, …) |
| `bilanpdf-signatures` | Signatures PAdES/LTA, vérification, horodatage, DSS/VRI et récupération de révocation |
| `bilanpdf-ocr` | OCR Tesseract optionnel et création de PDF interrogeables |
| `bilanpdf-export` | Export texte/Markdown/images de pages/annotations/DOCX |
| `bilanpdf-native` | Noyau de texte Rust optionnel, couche de texte PDFium native (`NativePdfText`) et caviardage chirurgical via JNI (avec repli Kotlin) |
| `bilanpdf-java` | Façades bloquantes adaptées à Java |
| `bilanpdf-compat-androidpdfviewer` | Sous-ensemble compatible de `com.github.barteksc.pdfviewer` au-dessus de BilanPDF (Java/Kotlin Android Views uniquement ; pas Compose/Flutter ; voir [le périmètre](docs/ANDROIDPDFVIEWER_COMPAT.md)) |

<a id="requirements"></a>

## Prérequis

- Android `minSdk` 23, `compileSdk` 37.1
- JDK 21 (17 minimum)
- Gradle via le wrapper inclus
- **Kotlin 2.2+ pour les consommateurs.** Le SDK est compilé avec `languageVersion
  2.2` et déclare `kotlin-stdlib:2.2.0`, donc le Kotlin intégré d'AGP 9.5.3
  fonctionne. Les versions plus récentes de Kotlin conviennent aussi.

## Démarrage rapide

Kotlin : [examples/kotlin](examples/kotlin) · Java : [examples/java](examples/java) ·
Compose : [examples/compose](examples/compose) ·
Flutter : [examples/flutter](examples/flutter) · iOS : [examples/ios](examples/ios)

```kotlin
val engine = PdfiumEngine(context)
val document = BilanPDF.open(engine, DocumentSource.ContentUri(uri))

val view = BilanPdfPageView(context)
view.setDocument(document)
view.setDisplayMode(PageDisplayMode.VERTICAL)

// Libérer la visionneuse, puis fermer le document.
view.release()
document.close()
```

## Compilation et tests

```powershell
.\gradlew.bat assembleDebug        # compiler le SDK
.\gradlew.bat testDebugUnitTest    # tests JVM
.\gradlew.bat connectedDebugAndroidTest  # tests sur appareil (émulateur ou appareil)
```

Noyau Rust (optionnel) :

```powershell
 cd native\bilanpdf-text
 cargo test
```

Voir [TESTING.md](TESTING.md) pour la matrice complète et les résultats attendus.

## Documentation

- [Modules et dépendances](docs/DEPENDENCIES.md)
- [Guide API](docs/API_GUIDE.md)
- [Matrice de prise en charge](docs/SUPPORT_MATRIX.md)
- [Comparaison avec d'autres bibliothèques](docs/COMPARISON.md)
- [Conception de la visionneuse](docs/VIEWER_DESIGN.md)
- [Conception de la recherche](docs/SEARCH_DESIGN.md)
- [Prise en charge des langues](docs/LANGUAGE_SUPPORT.md)
- [Conception des signatures](docs/SIGNATURES_DESIGN.md)
- [Conception de l'OCR](docs/OCR_DESIGN.md)
- [Outils PDF](docs/PDF_TOOLS.md)
- [Compatibilité 16 Ko](docs/16KB_COMPATIBILITY.md)
- [Politique de confidentialité](docs/PRIVACY_POLICY.md)

## Contribution

Les contributions sont bienvenues, en particulier les résultats sur appareils réels et les corrections.
Lisez [CONTRIBUTING.md](CONTRIBUTING.md) et utilisez les modèles d'issues pour les rapports de bugs, les demandes de fonctionnalités ou les résultats de tests d'appareils/plateformes.

## Support

Voir [SUPPORT.md](SUPPORT.md). Pour les rapports de sécurité, utilisez
[SECURITY.md](SECURITY.md), pas une issue publique.

## Licence

Licence Apache 2.0. Voir [LICENSE](LICENSE) et [NOTICE](NOTICE).
Les composants tiers conservent leurs propres licences ; voir
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

BilanDesign est une marque de son propriétaire ; BilanPDF est l'un de ses projets.
PDFium, PdfiumAndroid et PDFBox sont des projets indépendants.
