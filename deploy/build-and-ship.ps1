<#
.SYNOPSIS
    NHCWash — construit les images Docker sur le PC Windows et les transfère vers l'EC2.

.DESCRIPTION
    L'instance EC2 (2 Go de RAM) ne peut pas faire tourner Maven : les images sont donc
    fabriquées ici, exportées, compressées, puis envoyées par scp. Le script transfère aussi
    les fichiers de déploiement (compose, script serveur, modèle d'environnement).

    À exécuter depuis n'importe quel répertoire : les chemins sont résolus à partir de
    l'emplacement du script.

.EXAMPLE
    .\deploy\build-and-ship.ps1 -ServerIp 12.34.56.78 -KeyPath C:\Users\hnsav\.ssh\nhcwash.pem

.EXAMPLE
    # Réutiliser les images déjà construites (transfert seul)
    .\deploy\build-and-ship.ps1 -ServerIp 12.34.56.78 -KeyPath C:\keys\nhcwash.pem -SkipBuild
#>

[CmdletBinding()]
param(
    # ---- À RENSEIGNER (ou à passer en argument) --------------------------------
    [Parameter(Mandatory = $true)]
    [string] $ServerIp,

    [Parameter(Mandatory = $true)]
    [string] $KeyPath,

    [string] $RemoteUser = "ec2-user",

    [string] $RemoteDir  = "/home/ec2-user/nhcwash",

    # URL de l'API vue par le NAVIGATEUR. Figée dans le bundle par Vite au moment du build :
    # la modifier impose de reconstruire ET de retransférer l'image frontend.
    # Le suffixe "/api" est OBLIGATOIRE (src/lib/avatarUrl.ts le retire pour reconstituer
    # l'origine du backend et afficher les avatars).
    [string] $ApiUrl = "https://api.nhcwash.com/api",

    # Sauter la construction et ne faire que l'export + le transfert.
    [switch] $SkipBuild
)

$ErrorActionPreference = 'Stop'

# ---------------------------------------------------------------------------
# Chemins
# ---------------------------------------------------------------------------
$DeployDir = $PSScriptRoot
$RepoRoot  = Split-Path $DeployDir -Parent
$OutDir    = Join-Path $DeployDir "artifacts"

$BackendImage  = "nhcwash-backend:latest"
$FrontendImage = "nhcwash-frontend:latest"

$BackendTar   = Join-Path $OutDir "nhcwash-backend.tar"
$FrontendTar  = Join-Path $OutDir "nhcwash-frontend.tar"
$BackendGz    = "$BackendTar.gz"
$FrontendGz   = "$FrontendTar.gz"

# ---------------------------------------------------------------------------
# Utilitaires
# ---------------------------------------------------------------------------
function Write-Step($Message) {
    Write-Host ""
    Write-Host "==> $Message" -ForegroundColor Cyan
}

# Vérifie le code de retour d'une commande NATIVE. PowerShell ne lève pas d'exception sur
# un exit code non nul (ErrorActionPreference ne couvre que les cmdlets) : sans ce contrôle
# explicite, un échec de docker build passerait inaperçu et l'on transférerait l'image
# PRÉCÉDENTE en croyant déployer la nouvelle.
function Assert-LastExitCode($What) {
    if ($LASTEXITCODE -ne 0) {
        throw "$What a échoué (code $LASTEXITCODE)."
    }
}

<#
    Compression gzip par flux .NET.

    POURQUOI PAS "docker save ... | gzip" : dans un pipeline PowerShell, la sortie d'une
    commande native est DÉCODÉE EN TEXTE avant d'être transmise à l'étage suivant. Le flux
    binaire du tar est alors corrompu (réencodage, substitution des octets invalides,
    conversion des fins de ligne) et l'archive obtenue est inutilisable : « docker load »
    échoue côté serveur, après le transfert de plusieurs centaines de mégaoctets.
    On écrit donc le tar sur disque (docker save -o, aucun pipe), puis on le compresse ici.
#>
function Compress-ToGzip {
    param(
        [Parameter(Mandatory = $true)][string] $Source,
        [Parameter(Mandatory = $true)][string] $Destination
    )
    if (Test-Path $Destination) { Remove-Item $Destination -Force }

    $in   = [System.IO.File]::OpenRead($Source)
    try {
        $out = [System.IO.File]::Create($Destination)
        try {
            $gzip = New-Object System.IO.Compression.GZipStream(
                $out, [System.IO.Compression.CompressionMode]::Compress)
            try   { $in.CopyTo($gzip) }
            finally { $gzip.Dispose() }
        }
        finally { $out.Dispose() }
    }
    finally { $in.Dispose() }
}

function Show-Size($Path) {
    $mb = [math]::Round((Get-Item $Path).Length / 1MB, 1)
    Write-Host ("    {0}  —  {1} Mo" -f (Split-Path $Path -Leaf), $mb)
}

# ---------------------------------------------------------------------------
# Contrôles préalables
# ---------------------------------------------------------------------------
Write-Step "Contrôles préalables"

if (-not (Test-Path $KeyPath)) { throw "Clé SSH introuvable : $KeyPath" }
foreach ($exe in @('docker', 'scp', 'ssh')) {
    if (-not (Get-Command $exe -ErrorAction SilentlyContinue)) {
        throw "'$exe' est introuvable dans le PATH."
    }
}
docker info --format '{{.ServerVersion}}' | Out-Null
Assert-LastExitCode "docker info (le démon est-il démarré ?)"

New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
Write-Host "    Dépôt      : $RepoRoot"
Write-Host "    Artefacts  : $OutDir"
Write-Host "    Cible      : $RemoteUser@$ServerIp : $RemoteDir"
Write-Host "    API (bundle) : $ApiUrl"

# ---------------------------------------------------------------------------
# 1. Construction
# ---------------------------------------------------------------------------
if ($SkipBuild) {
    Write-Step "Construction IGNORÉE (-SkipBuild)"
}
else {
    # docker build (et non docker compose build) : Compose nommerait les images d'après le
    # répertoire du projet (nhcwash_project-backend), alors que docker-compose.prod.yml
    # référence nhcwash-backend:latest. Un mauvais tag provoquerait un « image not found »
    # sur le serveur, après le transfert.
    Write-Step "Construction du backend -> $BackendImage"
    docker build -t $BackendImage (Join-Path $RepoRoot "backend")
    Assert-LastExitCode "docker build backend"

    Write-Step "Construction du frontend -> $FrontendImage  (VITE_API_BASE_URL=$ApiUrl)"
    docker build -t $FrontendImage --build-arg "VITE_API_BASE_URL=$ApiUrl" (Join-Path $RepoRoot "frontend")
    Assert-LastExitCode "docker build frontend"
}

# ---------------------------------------------------------------------------
# 2. Export + compression
# ---------------------------------------------------------------------------
Write-Step "Export des images (docker save, sans pipe)"
docker save -o $BackendTar  $BackendImage
Assert-LastExitCode "docker save backend"
docker save -o $FrontendTar $FrontendImage
Assert-LastExitCode "docker save frontend"

Write-Step "Compression gzip (flux .NET)"
Compress-ToGzip -Source $BackendTar  -Destination $BackendGz
Compress-ToGzip -Source $FrontendTar -Destination $FrontendGz
Remove-Item $BackendTar, $FrontendTar -Force
Show-Size $BackendGz
Show-Size $FrontendGz

# ---------------------------------------------------------------------------
# 3. Transfert
# ---------------------------------------------------------------------------
Write-Step "Préparation du répertoire distant"
ssh -i $KeyPath "$RemoteUser@$ServerIp" "mkdir -p '$RemoteDir'"
Assert-LastExitCode "ssh mkdir"

Write-Step "Transfert des archives d'images (long — plusieurs centaines de Mo)"
scp -i $KeyPath $BackendGz $FrontendGz "${RemoteUser}@${ServerIp}:${RemoteDir}/"
Assert-LastExitCode "scp images"

Write-Step "Transfert des fichiers de déploiement"
$files = @(
    (Join-Path $DeployDir "docker-compose.prod.yml"),
    (Join-Path $DeployDir "server-deploy.sh"),
    (Join-Path $DeployDir ".env.prod.example")
)
scp -i $KeyPath @files "${RemoteUser}@${ServerIp}:${RemoteDir}/"
Assert-LastExitCode "scp fichiers de déploiement"

# .env.prod n'est JAMAIS transféré : il contient les secrets de production et se remplit
# directement sur le serveur, à partir du modèle. Il ne doit pas transiter par le PC.

# ---------------------------------------------------------------------------
# 4. Suite
# ---------------------------------------------------------------------------
Write-Step "Transfert terminé"
Write-Host ""
Write-Host "Sur le serveur :" -ForegroundColor Yellow
Write-Host "    ssh -i $KeyPath $RemoteUser@$ServerIp"
Write-Host "    cd $RemoteDir"
Write-Host "    cp .env.prod.example .env.prod && chmod 600 .env.prod && nano .env.prod"
Write-Host "    chmod +x server-deploy.sh && ./server-deploy.sh"
Write-Host ""
Write-Host "Premier déploiement : lire DEPLOY.md (amorçage dev -> prod, puis CHANGEMENT" -ForegroundColor Yellow
Write-Host "des mots de passe des comptes semés)." -ForegroundColor Yellow
