#!/usr/bin/env bash
# ==============================================================================
# NHCWash — déploiement sur l'EC2 (Amazon Linux 2023).
#
# À exécuter depuis le répertoire qui contient docker-compose.prod.yml, .env.prod
# et les deux archives d'images transférées par build-and-ship.ps1 :
#
#     cd /home/ec2-user/nhcwash
#     chmod +x server-deploy.sh
#     ./server-deploy.sh
#
# Le script est IDEMPOTENT : le relancer après un nouveau transfert recharge les images
# et recrée uniquement les conteneurs dont l'image a changé.
# ==============================================================================

set -euo pipefail

# -u fait échouer sur variable non définie ; on protège donc les valeurs optionnelles.
COMPOSE_FILE="docker-compose.prod.yml"
ENV_FILE=".env.prod"
BACKEND_ARCHIVE="nhcwash-backend.tar.gz"
FRONTEND_ARCHIVE="nhcwash-frontend.tar.gz"

# Raccourci : toutes les commandes Compose portent -f et --env-file.
# --env-file est OBLIGATOIRE — Compose ne charge automatiquement que ".env", et sans lui
# l'interpolation de ${DB_PASSWORD} échoue.
dc() { docker compose -f "$COMPOSE_FILE" --env-file "$ENV_FILE" "$@"; }

step()  { printf '\n\033[36m==> %s\033[0m\n' "$1"; }
ok()    { printf '    \033[32m✓\033[0m %s\n' "$1"; }
warn()  { printf '    \033[33m!\033[0m %s\n' "$1"; }
fail()  { printf '\n\033[31mÉCHEC : %s\033[0m\n' "$1" >&2; exit 1; }

# ------------------------------------------------------------------------------
# 1. Contrôles préalables
# ------------------------------------------------------------------------------
step "Contrôles préalables"

for f in "$COMPOSE_FILE" "$ENV_FILE" "$BACKEND_ARCHIVE" "$FRONTEND_ARCHIVE"; do
    [ -f "$f" ] || fail "fichier manquant : $f"
done
ok "fichiers présents"

# Une valeur laissée à REMPLACER_ démarrerait une production avec un secret factice.
if grep -q '^[A-Z_]*=REMPLACER_' "$ENV_FILE"; then
    printf '\n'
    grep -n '^[A-Z_]*=REMPLACER_' "$ENV_FILE" | sed 's/^/    /'
    fail "$ENV_FILE contient encore des valeurs à remplacer (voir ci-dessus)."
fi
ok "aucun placeholder restant dans $ENV_FILE"

# JWT_SECRET est obligatoire : sans lui l'application refuse de démarrer, et le diagnostic
# dans les logs d'un conteneur en boucle de redémarrage est nettement moins lisible qu'ici.
if ! grep -qE '^JWT_SECRET=.+' "$ENV_FILE"; then
    fail "JWT_SECRET est vide dans $ENV_FILE (générer : openssl rand -base64 48)"
fi
ok "JWT_SECRET renseigné"

if [ "$(stat -c '%a' "$ENV_FILE")" != "600" ]; then
    warn "$ENV_FILE n'est pas en 600 (secrets lisibles par d'autres comptes) — chmod 600 $ENV_FILE"
fi

docker info >/dev/null 2>&1 || fail "le démon Docker ne répond pas"
ok "démon Docker joignable"

# ------------------------------------------------------------------------------
# 2. Chargement des images
# ------------------------------------------------------------------------------
step "Chargement des images (docker load)"
docker load -i "$BACKEND_ARCHIVE"
docker load -i "$FRONTEND_ARCHIVE"

# Les tags doivent correspondre EXACTEMENT à ceux référencés par docker-compose.prod.yml.
for img in nhcwash-backend:latest nhcwash-frontend:latest; do
    docker image inspect "$img" >/dev/null 2>&1 || fail "image absente après chargement : $img"
    ok "$img"
done

# ------------------------------------------------------------------------------
# 3. Démarrage
# ------------------------------------------------------------------------------
step "Démarrage de la pile"
# phpMyAdmin n'est PAS démarré ici : il est derrière le profil "admin" (voir DEPLOY.md).
dc up -d

# ------------------------------------------------------------------------------
# 4. Attente de l'état healthy
# ------------------------------------------------------------------------------
step "Attente du backend (schéma Hibernate au premier démarrage — peut prendre 2 min)"
deadline=$(( SECONDS + 300 ))
health=""
while [ $SECONDS -lt $deadline ]; do
    health="$(docker inspect -f '{{.State.Health.Status}}' nhcwash-backend 2>/dev/null || echo 'absent')"
    state="$(docker inspect -f '{{.State.Status}}' nhcwash-backend 2>/dev/null || echo 'absent')"
    [ "$health" = "healthy" ] && break
    # Un conteneur sorti ne redeviendra pas healthy : inutile d'attendre les 5 minutes.
    if [ "$state" = "exited" ]; then
        printf '\n'
        docker logs --tail 40 nhcwash-backend || true
        fail "le conteneur backend s'est arrêté (voir les journaux ci-dessus)"
    fi
    sleep 5
done

if [ "$health" != "healthy" ]; then
    printf '\n'
    docker logs --tail 40 nhcwash-backend || true
    fail "le backend n'est pas 'healthy' après 5 minutes (journaux ci-dessus)"
fi
ok "backend healthy"

# ------------------------------------------------------------------------------
# 5. Vérification
# ------------------------------------------------------------------------------
step "Vérification — état des conteneurs"
dc ps

step "Vérification — requêtes HTTP réelles (boucle locale)"

# Rappel : le projet n'embarque PAS spring-boot-starter-actuator, il n'existe donc pas de
# /actuator/health. /api/services est public ET interroge la base : un 200 atteste à la fois
# du serveur HTTP et de la connexion MySQL.
code_api=$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8080/api/services || echo '000')
count_api=$(curl -s http://127.0.0.1:8080/api/services | grep -o '"serviceId"\|"id"' | wc -l || echo 0)
printf '    GET :8080/api/services   -> HTTP %s  (%s entrées dans la réponse)\n' "$code_api" "$count_api"

code_front=$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8082/ || echo '000')
printf '    GET :8082/               -> HTTP %s\n' "$code_front"

# Repli SPA : une route react-router doit renvoyer index.html et non 404.
code_spa=$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8082/backoffice/orders || echo '000')
printf '    GET :8082/backoffice/orders -> HTTP %s  (repli SPA)\n' "$code_spa"

[ "$code_api"   = "200" ] || fail "l'API ne répond pas 200 (obtenu : $code_api)"
[ "$code_front" = "200" ] || fail "le frontend ne répond pas 200 (obtenu : $code_front)"
[ "$code_spa"   = "200" ] || fail "le repli SPA ne fonctionne pas (obtenu : $code_spa)"
ok "les trois vérifications locales passent"

# Le catalogue vide n'est pas une erreur technique, mais c'est le symptôme d'un démarrage
# direct en profil "prod" sans amorçage : autant le dire ici plutôt que le découvrir dans
# le navigateur, page d'accueil déserte.
if [ "$count_api" -eq 0 ]; then
    warn "le catalogue est VIDE — la base n'a pas été amorcée."
    warn "Voir DEPLOY.md, étape 4 (premier démarrage en profil 'dev' puis bascule en 'prod')."
fi

# ------------------------------------------------------------------------------
# 6. Suite — contrôles manuels
# ------------------------------------------------------------------------------
step "Contrôles manuels restants (depuis un navigateur, via Nginx + TLS)"
cat <<'EOF'
    https://nhcwash.com                → le site public s'affiche
    https://www.nhcwash.com            → même site (redirection ou service direct)
    https://api.nhcwash.com/api/services → JSON du catalogue
    https://nhcwash.com/backoffice     → connexion au back-office (rafraîchir la page :
                                          le repli SPA doit tenir derrière Nginx aussi)

    Dans la console du navigateur : AUCUNE erreur CORS. Si "blocked by CORS policy"
    apparaît, c'est APP_CORS_ORIGINS dans .env.prod, suivi de :
        docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --force-recreate backend

    RAPPEL DE SÉCURITÉ — si la base vient d'être amorcée en profil "dev", les comptes
    admin@nhcwash.be / Admin@123 et employee@nhcwash.be / Employee@123 existent avec des
    mots de passe publics (écrits en dur dans le dépôt). Les changer MAINTENANT.
EOF

printf '\n\033[32mDéploiement terminé.\033[0m\n'
