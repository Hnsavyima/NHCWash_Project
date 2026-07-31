# syntax=docker/dockerfile:1
# ==============================================================================
# NHCWash — backend (Spring Boot 4.0.1 / Java 21)
#
# Multi-stage:
#   1. build   — Maven 3.9 + Temurin 21, tests SKIPPED (see below)
#   2. runtime — Temurin 21 JRE (Alpine), non-root, + client MySQL pour mysqldump
#
# Les 39 classes de test ne sont PAS exécutées ici : BackendApplicationTests#contextLoads
# exige une base MySQL joignable, ce qu'un `docker build` n'a pas. Les tests restent lancés
# hors image via `./mvnw test`.
# ==============================================================================

# ------------------------------------------------------------------------------
# Stage 1 — build
# ------------------------------------------------------------------------------
# L'image maven:3.9-eclipse-temurin-21 fournit déjà Maven ET un JDK 21 : on n'utilise
# volontairement PAS ./mvnw, car backend/.mvn/wrapper ne contient que le .properties
# (distributionType=only-script) — le wrapper téléchargerait Maven à chaque build.
FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /build

# Le pom seul d'abord : tant qu'il ne change pas, cette couche (et le téléchargement des
# dépendances) est réutilisée depuis le cache à chaque modification de src/.
COPY pom.xml ./

# Préchauffage du dépôt local. `|| true` volontaire : go-offline est une OPTIMISATION de cache,
# pas une étape fonctionnelle. Il lui arrive d'échouer sur la résolution d'un plugin lié à une
# phase ultérieure ; le `mvn package` qui suit retéléchargerait alors simplement ce qui manque.
# Faire échouer le build ici masquerait un problème de cache derrière une erreur de compilation.
RUN mvn -B -ntp -DskipTests dependency:go-offline || true

COPY src ./src

RUN mvn -B -ntp -DskipTests package

# ------------------------------------------------------------------------------
# Stage 2 — runtime
# ------------------------------------------------------------------------------
# Base Ubuntu (glibc) et NON Alpine — ce choix est imposé par mysqldump, voir ci-dessous.
FROM eclipse-temurin:21-jre-noble AS runtime

# --- Client MySQL (mysqldump) -------------------------------------------------
# Requis par DatabaseBackupService : la sauvegarde à la demande du back-office
# (POST /api/admin/backup/dump-now) lance le binaire `mysqldump` en sous-processus.
#
# POURQUOI PAS ALPINE + mariadb-client (première tentative, VÉRIFIÉE EN ÉCHEC) :
# le paquet mariadb-client d'Alpine livre un répertoire /usr/lib/mariadb/plugin/ VIDE.
# Aucun greffon d'authentification n'est embarqué, si bien que la connexion échoue :
#   1045 "Plugin caching_sha2_password could not be loaded: ...
#         /usr/lib/mariadb/plugin/caching_sha2_password.so: No such file or directory"
# Or caching_sha2_password est le greffon PAR DÉFAUT de MySQL 8, et l'image mysql:8
# résout aujourd'hui vers 8.4 — version où l'option serveur --default-authentication-plugin
# a été SUPPRIMÉE. Le client MariaDB ne peut donc pas s'authentifier, quelle que soit la
# configuration. (Un premier symptôme masque le second : en corrigeant d'abord l'erreur TLS
# 2026 « self-signed certificate », on ne fait qu'atteindre l'erreur 1045 ci-dessus.)
#
# Le paquet `mysql-client` d'Ubuntu est le client Oracle MySQL authentique, qui intègre
# caching_sha2_password nativement — d'où la base noble (glibc) plutôt qu'Alpine (musl).
# Les options passées par le service (--defaults-extra-file, --single-transaction,
# --no-tablespaces, --routines, --triggers, --default-character-set) sont celles d'Oracle,
# et le dump se termine par le marqueur "-- Dump completed" qu'exige validateDump().
#
# `mysqldump --version` fait ÉCHOUER le build si le binaire est absent — la panne est
# détectée ici et non six mois plus tard, à 03h00, dans un log d'audit.
#
# tzdata : le projet raisonne en Europe/Brussels (Review.createdAt via LocalDateTime.now(),
# DevDataSeeder, nhcwash.site.timezone). Un conteneur est en UTC par défaut, ce qui décalerait
# les horodatages de 1 à 2 h par rapport au comportement actuel sous Windows. Installer tzdata
# et fournir TZ=Europe/Brussels (voir docker-compose.yml) restaure l'heure murale d'origine.
RUN apt-get update \
    && apt-get install -y --no-install-recommends mysql-client tzdata \
    && rm -rf /var/lib/apt/lists/* \
    && mysqldump --version

# --- Utilisateur non privilégié ----------------------------------------------
# UID/GID FIGÉS volontairement. Sans cela, l'identifiant dépend de la distribution de base
# (Alpine attribuait 100, Ubuntu attribue 999) : changer d'image de base modifie donc le
# propriétaire attendu, et les VOLUMES déjà créés — dont le journal d'audit — deviennent
# illisibles en écriture. Le symptôme est trompeur, l'application ne démarre plus du tout :
#   ERROR in RollingFileAppender[FILE] - openFile(logs/nhcwash.log) ... Permission denied
# Figer la valeur rend l'appariement conteneur/volume stable dans le temps.
RUN groupadd --system --gid 999 spring \
    && useradd --system --uid 999 --gid spring --create-home spring

# WORKDIR /app est structurant, pas cosmétique : nhcwash.upload.dir (défaut "uploads"),
# nhcwash.backup.dir (défaut "backups") et LOG_DIR (défaut "logs") sont des chemins RELATIFS
# au répertoire de travail du processus. Avec /app ils deviennent /app/uploads, /app/backups
# et /app/logs — c'est là que docker-compose.yml monte les volumes.
#
# Point d'attention conservé tel quel (aucun code modifié) : WebMvcConfig sert les fichiers
# statiques depuis le chemin CODÉ EN DUR "file:uploads/", alors que FileStorageService écrit
# dans ${nhcwash.upload.dir}. Les deux ne coïncident que si l'on garde la valeur par défaut.
# NE PAS définir NHCWASH_UPLOAD_DIR : les avatars seraient écrits à un endroit d'où ils ne
# seraient jamais servis. Monter un volume sur /app/uploads est la bonne façon de les persister.
WORKDIR /app

# Le fat jar produit par spring-boot-maven-plugin. Le glob ne capture que backend-<version>.jar :
# l'artefact intermédiaire backend-<version>.jar.original ne correspond pas au motif *.jar.
COPY --from=build /build/target/*.jar app.jar

# Créés et attribués AVANT le passage en non-root : sinon l'utilisateur `spring` ne pourrait pas
# créer ces répertoires au premier démarrage (le montage d'un volume Docker sur un chemin
# existant hérite de son propriétaire).
RUN mkdir -p /app/uploads/avatars /app/logs /app/backups \
    && chown -R spring:spring /app

USER spring

EXPOSE 8080

# MaxRAMPercentage plutôt qu'un -Xmx fixe : la JVM dimensionne son tas d'après la limite mémoire
# du conteneur, ce qui reste correct que l'on soit sur Docker Desktop ou sur une petite EC2.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
