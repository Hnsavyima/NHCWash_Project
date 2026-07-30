# syntax=docker/dockerfile:1
# ==============================================================================
# NHCWash — frontend (React 18 + Vite 5 + TypeScript)
#
# Multi-stage:
#   1. build   — Node 20, `npm ci` puis `vite build` -> dist/
#   2. runtime — nginx:alpine servant dist/ en statique, avec repli SPA
# ==============================================================================

# ------------------------------------------------------------------------------
# Stage 1 — build
# ------------------------------------------------------------------------------
FROM node:20-alpine AS build

WORKDIR /app

# package.json + package-lock.json seuls d'abord : la couche `npm ci` n'est réinvalidée
# que lorsque les dépendances changent, pas à chaque modification de src/.
# `npm ci` (et non `npm install`) : installation reproductible, strictement conforme au lock.
# L'installation COMPLÈTE est nécessaire — vite, typescript, @vitejs/plugin-react-swc et
# lovable-tagger (importé en tête de vite.config.ts) sont des devDependencies.
COPY package.json package-lock.json ./
RUN npm ci

COPY . .

# --- Configuration injectée à la COMPILATION ---------------------------------
# VITE_API_BASE_URL est la SEULE variable import.meta.env du projet. Elle est lue à deux
# endroits, et Vite l'inline dans le bundle : sa valeur est donc figée au build, elle ne peut
# pas être changée au démarrage du conteneur (changer d'URL d'API = reconstruire l'image).
#
#   src/lib/api.ts:3      -> base de tous les appels REST
#   src/lib/avatarUrl.ts:8 -> même valeur, dont on RETIRE le "/api" final (ligne 9) pour
#                             reconstituer l'ORIGINE du backend et servir /uploads/avatars/…
#
# La valeur DOIT donc se terminer par "/api". Sans ce suffixe, les appels REST fonctionnent
# mais toutes les photos de profil pointent vers une origine erronée.
ARG VITE_API_BASE_URL=http://localhost:8080/api
ENV VITE_API_BASE_URL=$VITE_API_BASE_URL

RUN npm run build

# ------------------------------------------------------------------------------
# Stage 2 — runtime
# ------------------------------------------------------------------------------
FROM nginx:alpine AS runtime

# Remplace le server block par défaut (celui de l'image ne connaît pas le repli SPA).
COPY nginx.conf /etc/nginx/conf.d/default.conf

COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 80

# CMD hérité de nginx:alpine (nginx -g "daemon off;"). Le master tourne en root pour lier
# le port 80, les workers redescendent sur l'utilisateur `nginx` — comportement standard
# de l'image officielle, conservé tel quel.
