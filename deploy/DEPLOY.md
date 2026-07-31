# NHCWash — Runbook de déploiement

Cible : EC2 Amazon Linux 2023, x86_64, 2 Go de RAM, Docker 25 + Compose v5, Nginx (hôte)
avec Let's Encrypt sur `nhcwash.com`, `www.nhcwash.com`, `api.nhcwash.com`.

Principe : les images sont **construites sur le PC Windows** (l'instance n'a pas assez de
mémoire pour Maven), puis transférées et chargées sur le serveur.

| Composant | Écoute | Exposition |
|---|---|---|
| frontend (nginx conteneur) | `127.0.0.1:8082` | Nginx hôte → `nhcwash.com`, `www.nhcwash.com` |
| backend (Spring Boot) | `127.0.0.1:8080` | Nginx hôte → `api.nhcwash.com` |
| phpMyAdmin | `127.0.0.1:8081` | **tunnel SSH uniquement**, profil `admin` |
| MySQL | réseau Docker seul | **aucune publication de port** |

---

## 0. Préparation du serveur (une seule fois)

### 0.1 Swap — à faire AVANT le premier démarrage

2 Go de RAM sans swap, c'est trop juste : la JVM, MySQL et Nginx cohabitent, et le premier
démarrage (création du schéma Hibernate) est le moment le plus gourmand. Sans swap, le noyau
tue le processus le plus gros — le backend — et le conteneur repart en boucle.

```bash
# Amazon Linux 2023 — 2 Go de swap sur fichier
sudo dd if=/dev/zero of=/swapfile bs=1M count=2048 status=progress
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile

# Persistance après redémarrage
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab

# Vérification
swapon --show
free -h
```

> `dd` plutôt que `fallocate` : un fichier créé par `fallocate` n'est pas accepté comme
> swap sur certains systèmes de fichiers. `dd` fonctionne partout.

### 0.2 Nginx de l'hôte

La configuration existante convient. Point vérifié : `client_max_body_size 20M` est déjà
présent sur `api.nhcwash.com` — **c'est largement suffisant, aucune modification n'est
nécessaire.** (Voir la note « Envoi de fichiers » en fin de document : la vraie limite du
projet est bien plus basse et se situe en aval de Nginx.)

Les deux `proxy_pass` doivent viser la boucle locale : `http://127.0.0.1:8082` pour le site,
`http://127.0.0.1:8080` pour l'API.

---

## 1. Sur le PC — construire et transférer

```powershell
# Depuis la racine du dépôt
.\deploy\build-and-ship.ps1 -ServerIp <IP_EC2> -KeyPath C:\chemin\vers\cle.pem
```

Le script construit les deux images, les exporte, les compresse en `.tar.gz`, puis envoie
les archives **et** les fichiers de déploiement (`docker-compose.prod.yml`,
`server-deploy.sh`, `.env.prod.example`) dans `/home/ec2-user/nhcwash`.

Compter plusieurs centaines de mégaoctets pour le backend : prévoir le temps de transfert.

> `.env.prod` n'est jamais transféré depuis le PC. Il se remplit **sur le serveur**.

---

## 2. Sur le serveur — configurer

```bash
ssh -i <cle.pem> ec2-user@<IP_EC2>
cd /home/ec2-user/nhcwash

cp .env.prod.example .env.prod
chmod 600 .env.prod
openssl rand -base64 48      # -> JWT_SECRET
nano .env.prod
```

Renseigner au minimum : `DB_PASSWORD`, `JWT_SECRET`, `STRIPE_API_KEY`, `MAIL_USERNAME`,
`MAIL_PASSWORD`, `APP_ADMIN_EMAIL`. Les clés Stripe **de test** conviennent pour la
démonstration devant le jury.

`server-deploy.sh` refuse de démarrer tant qu'une valeur `REMPLACER_` subsiste.

> `DB_PASSWORD` est figé dans le volume MySQL à la première création. Le changer ensuite
> impose de détruire le volume, donc la base. Le choisir correctement du premier coup.

---

## 3. Premier démarrage — en profil `dev`, pour amorcer

En profil `prod`, `DevDataSeeder` est désactivé : la base reste vide, sans catalogue, sans
créneaux et **sans compte administrateur**. Le site serait en ligne mais inadministrable.

On amorce donc en `dev`, puis on bascule.

```bash
# Dans .env.prod, temporairement :
#   SPRING_PROFILES_ACTIVE=dev

chmod +x server-deploy.sh
./server-deploy.sh
```

Le script charge les images, démarre la pile, attend l'état `healthy` et vérifie l'API, le
frontend et le repli SPA. Vérifier que le catalogue n'est pas vide :

```bash
curl -s http://127.0.0.1:8080/api/services | head -c 300
```

---

## 4. Bascule en `prod`

```bash
nano .env.prod          # SPRING_PROFILES_ACTIVE=prod

docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --force-recreate backend
```

> **`docker compose restart` ne relit pas `env_file`.** Un simple `restart` laisserait le
> profil à `dev`. `up -d --force-recreate` est la seule commande qui applique le changement.

Contrôle :

```bash
docker logs nhcwash-backend | grep -i "profile"
```

---

## 5. ⚠ Changer les mots de passe semés — À FAIRE IMMÉDIATEMENT

**L'étape la plus importante du déploiement.**

`DevDataSeeder` a créé deux comptes avec des mots de passe **écrits en dur dans un fichier
source versionné** (`backend/src/main/java/com/nhcwash/backend/configs/DevDataSeeder.java`),
donc publics :

| Compte | Mot de passe semé |
|---|---|
| `admin@nhcwash.be` | `Admin@123` |
| `employee@nhcwash.be` | `Employee@123` |

Repasser en profil `prod` **ne les supprime pas** : ils restent en base, actifs, sur un site
accessible en HTTPS. Tant que ces mots de passe ne sont pas changés, toute personne ayant lu
le dépôt dispose d'un accès administrateur complet.

1. Se connecter sur `https://nhcwash.com` avec `admin@nhcwash.be` / `Admin@123`
2. Changer le mot de passe administrateur
3. Changer celui du compte employé
4. Ne communiquer l'URL à personne avant que ce soit fait

---

## 6. Webhook Stripe

1. Tableau de bord Stripe → **Developers → Webhooks → Add endpoint**
2. URL : `https://api.nhcwash.com/api/payments/webhook`
3. Événements : `checkout.session.completed`, `checkout.session.async_payment_succeeded`
4. Copier le secret de signature `whsec_…`
5. Le reporter dans `.env.prod` (`STRIPE_WEBHOOK_SECRET=whsec_…`) puis :

```bash
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --force-recreate backend
```

Tant que le secret est vide, l'endpoint répond `503` et Stripe réessaie. Les paiements
aboutissent quand même via la confirmation côté client, mais le filet de sécurité du webhook
est absent.

---

## 7. phpMyAdmin — profil `admin` + tunnel SSH

phpMyAdmin ne démarre pas avec la pile. Il est publié sur `127.0.0.1:8081` : rien n'est
joignable depuis Internet, même conteneur démarré.

```bash
# Sur le serveur — démarrer
docker compose -f docker-compose.prod.yml --env-file .env.prod --profile admin up -d phpmyadmin

# Sur le PC — ouvrir le tunnel
ssh -i <cle.pem> -L 8081:127.0.0.1:8081 ec2-user@<IP_EC2>
```

Puis, dans le navigateur du PC : **http://localhost:8081** — utilisateur `root`, mot de passe
= `DB_PASSWORD`.

```bash
# Sur le serveur — arrêter après usage (libère ~80 Mo)
docker compose -f docker-compose.prod.yml --env-file .env.prod --profile admin stop phpmyadmin
```

> Toute commande Compose qui **omet** `--profile admin` ignore ce service : un `up -d`
> ordinaire ne le redémarrera pas par mégarde.

---

## 8. Sauvegardes

Le job nocturne tourne à **03h00** (`BACKUP_CRON` laissé à son défaut), avec une rétention de
7 dumps, dans le volume `backend_backups`. La sauvegarde à la demande du back-office
(`POST /api/admin/backup/dump-now`) fonctionne également.

```bash
# Lister les dumps
docker exec nhcwash-backend ls -lh /app/backups

# Vérifier le journal d'audit des sauvegardes
docker exec nhcwash-backend grep db-backup /app/logs/audit.log | tail
```

Récupérer un dump **hors du serveur** — une sauvegarde qui ne quitte jamais la machine
qu'elle protège ne protège de rien :

```bash
# Sur le serveur : sortir le dump du conteneur
docker cp nhcwash-backend:/app/backups/<fichier>.sql /home/ec2-user/

# Sur le PC : le rapatrier
scp -i <cle.pem> ec2-user@<IP_EC2>:/home/ec2-user/<fichier>.sql .
```

---

## 9. Mise à jour d'une version

```powershell
# PC
.\deploy\build-and-ship.ps1 -ServerIp <IP_EC2> -KeyPath <cle.pem>
```

```bash
# Serveur
cd /home/ec2-user/nhcwash && ./server-deploy.sh
```

Les volumes (base, avatars, journaux, sauvegardes) sont préservés : seuls les conteneurs dont
l'image a changé sont recréés.

---

## 10. Retour arrière

```bash
# Voir les images disponibles
docker images | grep nhcwash

# Réétiqueter une image précédente et redémarrer
docker tag <ID_IMAGE_PRECEDENTE> nhcwash-backend:latest
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --force-recreate backend
```

> Le retour arrière du **code** ne défait pas les modifications de **schéma**. Le projet est
> en `ddl-auto=update`, sans migrations : Hibernate ajoute des colonnes mais n'en retire
> jamais. Revenir à une version antérieure fonctionne donc dans le sens « colonnes en trop »,
> jamais dans le sens inverse. Prendre un dump avant toute mise à jour sensible.

---

## 11. Dépannage

| Symptôme | Cause la plus probable |
|---|---|
| `image not found` au démarrage | tag incorrect — les images doivent être `nhcwash-backend:latest` / `nhcwash-frontend:latest` |
| backend en boucle de redémarrage | `JWT_SECRET` absent, ou MySQL pas encore `healthy` — `docker logs nhcwash-backend` |
| `Permission denied` sur `logs/nhcwash.log` | volume appartenant à un autre uid — l'image fixe `uid=999` ; `docker run --rm -v nhcwash_backend_logs:/l alpine chown -R 999:999 /l` |
| `blocked by CORS policy` | `APP_CORS_ORIGINS` — puis `up -d --force-recreate backend` |
| appels d'API vers `localhost:8080` depuis le site public | image frontend construite avec le mauvais `VITE_API_BASE_URL` — la valeur est figée dans le bundle, il faut **reconstruire** |
| avatars cassés (404) | `VITE_API_BASE_URL` ne finit pas par `/api` : `avatarUrl.ts` retire ce suffixe pour reconstituer l'origine du backend |
| `502 Bad Gateway` via Nginx | conteneur arrêté, ou `proxy_pass` vers un mauvais port — `docker compose ps` |
| backend tué sans message | mémoire — vérifier le swap (§0.1) et `docker stats` |

Journaux :

```bash
docker compose -f docker-compose.prod.yml --env-file .env.prod logs -f backend
docker exec nhcwash-backend tail -50 /app/logs/audit.log
docker stats --no-stream
```

---

## Note — envoi de fichiers (plafond relevé à 10 Mo)

Mesuré à l'exécution sur la pile locale (envoi réel, pas lecture de code) : un avatar de
1,5 Mo est rejeté par Spring avec `HTTP 413 "Maximum upload size exceeded"`, alors que
`FileStorageService` annonce une limite de 2 Mo. La cause est le défaut Spring Boot
`spring.servlet.multipart.max-file-size=1MB`, que le projet ne configure nulle part — ni par
propriété, ni par bean `MultipartConfigElement`.

Ce comportement est **antérieur à la conteneurisation** : il est identique sur le lancement
Windows actuel. Ce n'est pas un effet de la mise en conteneur, et le `client_max_body_size 20M`
du Nginx hôte n'y change rien — il se situe **en amont** de Spring.

Le point réellement bloquant est la **restauration** : `POST /api/admin/backup/import` subit
le même plafond. Dès que l'export JSON dépasse 1 Mo — ce qui arrive vite sur une base réelle —
la restauration devient impossible, alors que la sauvegarde/restauration est une
fonctionnalité évaluée.

`deploy/.env.prod.example` relève donc le plafond à **10 Mo**, valeur qui reste largement sous
le `client_max_body_size 20M` déjà en place :

```
SPRING_SERVLET_MULTIPART_MAX_FILE_SIZE=10MB
SPRING_SERVLET_MULTIPART_MAX_REQUEST_SIZE=25MB
```

Les noms de ces variables ont été **vérifiés à l'exécution**, pas supposés — trois mesures
sur des conteneurs réels :

| Configuration | Envoi | Résultat |
|---|---|---|
| témoin, sans surcharge | avatar 1,5 Mo | `413` — plafond de 1 Mo par défaut |
| avec les deux variables | avatar 1,5 Mo | `400` — multipart accepté, la validation refuse |
| avec les deux variables | avatar 12 Mo | `413` — plafond bien posé **à 10 Mo** |

La troisième ligne est la décisive : elle prouve que la *valeur* est prise en compte, et non
seulement que quelque chose a changé. Le relaxed binding des variables d'environnement réelles
fait donc bien correspondre `SPRING_SERVLET_MULTIPART_MAX_FILE_SIZE` à
`spring.servlet.multipart.max-file-size`.

> Ces variables ne figurent QUE dans la configuration de production. Le lancement local et le
> `docker-compose.yml` de développement conservent le comportement d'origine (1 Mo).
