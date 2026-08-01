import { useCallback, useEffect, useId, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { Html5Qrcode } from "html5-qrcode";
import { Camera, Upload } from "lucide-react";
import { useTranslation } from "react-i18next";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { extractOrderReferenceFromScan } from "@/lib/orderReference";
import { ApiError } from "@/lib/api";
import { getStaffOrderByReference } from "@/services/orders";
import { toast } from "@/components/ui/sonner";

export type OrderScannerProps = {
  open: boolean;
  onOpenChange: (open: boolean) => void;
};

type ScanMode = "camera" | "upload";

/**
 * Classe l'échec de `Html5Qrcode.start()` en un cas traduisible.
 *
 * La librairie propage tantôt la {@link DOMException} de `getUserMedia` (avec un `name` normalisé),
 * tantôt une simple chaîne de message : on teste donc les deux.
 */
function cameraErrorKey(e: unknown): string {
  const name = typeof e === "object" && e !== null && "name" in e ? String((e as { name: unknown }).name) : "";
  const message = e instanceof Error ? e.message : typeof e === "string" ? e : "";
  const probe = `${name} ${message}`;
  if (/NotAllowedError|SecurityError|[Pp]ermission/.test(probe)) return "permissionDenied";
  if (/NotFoundError|DevicesNotFound|OverconstrainedError|no camera|not found/i.test(probe)) return "noCamera";
  if (/NotReadableError|TrackStartError|AbortError|in use|busy/i.test(probe)) return "cameraBusy";
  return "startError";
}

/**
 * Staff QR scanner: reads CMD-xxx from customer phone, resolves via API, navigates to order detail.
 *
 * <p>Mode par défaut : la caméra en direct, contrainte sur {@code facingMode: "environment"} — caméra
 * arrière sur téléphone, webcam intégrée sur portable. L'import d'image reste disponible en repli :
 * l'accès caméra exige un contexte sécurisé (https ou localhost) et peut être refusé, indisponible ou
 * déjà occupé par une autre application.
 */
export function OrderScanner({ open, onOpenChange }: OrderScannerProps) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const scannerRef = useRef<Html5Qrcode | null>(null);
  const handledRef = useRef(false);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const reactId = useId().replace(/:/g, "");
  const readerId = `html5qrcode-reader-${reactId}`;
  const [mode, setMode] = useState<ScanMode>("camera");
  const [starting, setStarting] = useState(false);
  const [errorKey, setErrorKey] = useState<string | null>(null);

  /** Libère caméra et DOM. Idempotent : appelée à la fermeture, au démontage et avant navigation. */
  const releaseScanner = useCallback(async () => {
    const instance = scannerRef.current;
    scannerRef.current = null;
    if (!instance) return;
    try {
      if (instance.isScanning) await instance.stop();
    } catch {
      /* déjà arrêtée */
    }
    try {
      instance.clear();
    } catch {
      /* élément déjà démonté */
    }
  }, []);

  const handleDecoded = useCallback(
    async (decodedText: string) => {
      if (handledRef.current) return;
      const ref = extractOrderReferenceFromScan(decodedText);
      if (!ref) {
        toast.error(t("backoffice.orderScanner.invalidRef"));
        return;
      }
      handledRef.current = true;
      try {
        await releaseScanner();
        const order = await getStaffOrderByReference(ref);
        onOpenChange(false);
        navigate(`/backoffice/orders/${order.id}`);
      } catch (e) {
        handledRef.current = false;
        await releaseScanner();
        toast.error(e instanceof ApiError ? e.message : t("backoffice.orderScanner.resolveError"));
        onOpenChange(false);
      }
    },
    [navigate, onOpenChange, releaseScanner, t]
  );

  // Remet le composant à zéro à la fermeture, pour rouvrir sur la caméra sans erreur résiduelle.
  useEffect(() => {
    if (open) return;
    handledRef.current = false;
    setMode("camera");
    setErrorKey(null);
    setStarting(false);
  }, [open]);

  // Démarrage/arrêt de la caméra. Le nettoyage couvre fermeture du modal, bascule de mode et démontage.
  useEffect(() => {
    if (!open || mode !== "camera") return undefined;
    let cancelled = false;
    setErrorKey(null);
    setStarting(true);

    // Le conteneur n'existe qu'une fois le contenu du Dialog monté.
    const timer = window.setTimeout(() => {
      const instance = new Html5Qrcode(readerId, false);
      scannerRef.current = instance;
      instance
        .start(
          { facingMode: "environment" },
          { fps: 10, qrbox: { width: 260, height: 260 } },
          (decodedText) => {
            void handleDecoded(decodedText);
          },
          // Échec de décodage image par image (aucun QR dans le cadre) : c'est le cas nominal
          // pendant la visée, il ne doit produire aucune notification.
          undefined
        )
        .then(() => {
          if (!cancelled) setStarting(false);
        })
        .catch((e: unknown) => {
          if (cancelled) return;
          setStarting(false);
          setErrorKey(cameraErrorKey(e));
          scannerRef.current = null;
        });
    }, 150);

    return () => {
      cancelled = true;
      window.clearTimeout(timer);
      void releaseScanner();
    };
  }, [open, mode, readerId, handleDecoded, releaseScanner]);

  const onFileSelected = async (file: File | undefined) => {
    if (!file) return;
    setErrorKey(null);
    await releaseScanner();
    const instance = new Html5Qrcode(readerId, false);
    scannerRef.current = instance;
    try {
      const decodedText = await instance.scanFile(file, true);
      await handleDecoded(decodedText);
    } catch {
      toast.error(t("backoffice.orderScanner.fileScanError"));
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-md gap-4">
        <DialogHeader>
          <DialogTitle>{t("backoffice.orderScanner.title")}</DialogTitle>
          <DialogDescription>{t("backoffice.orderScanner.description")}</DialogDescription>
        </DialogHeader>

        <div className="flex gap-2">
          <Button
            type="button"
            size="sm"
            variant={mode === "camera" ? "default" : "outline"}
            className="flex-1 gap-2"
            onClick={() => setMode("camera")}
          >
            <Camera className="h-4 w-4" /> {t("backoffice.orderScanner.cameraTab")}
          </Button>
          <Button
            type="button"
            size="sm"
            variant={mode === "upload" ? "default" : "outline"}
            className="flex-1 gap-2"
            onClick={() => setMode("upload")}
          >
            <Upload className="h-4 w-4" /> {t("backoffice.orderScanner.uploadTab")}
          </Button>
        </div>

        <div id={readerId} className="min-h-[280px] w-full overflow-hidden rounded-lg border border-border bg-muted/20" />

        {mode === "camera" && starting && !errorKey && (
          <p className="text-sm text-muted-foreground">{t("backoffice.orderScanner.starting")}</p>
        )}

        {mode === "camera" && !starting && !errorKey && (
          <div className="text-sm text-muted-foreground">
            <p className="font-medium text-foreground">{t("backoffice.orderScanner.scanHint")}</p>
            <p className="text-xs">{t("backoffice.orderScanner.scanHintSub")}</p>
          </div>
        )}

        {errorKey && (
          <div className="space-y-2 rounded-md border border-destructive/30 bg-destructive/10 p-3">
            <p className="text-sm text-destructive">{t(`backoffice.orderScanner.${errorKey}`)}</p>
            <Button type="button" size="sm" variant="outline" className="gap-2" onClick={() => setMode("upload")}>
              <Upload className="h-4 w-4" /> {t("backoffice.orderScanner.switchToUpload")}
            </Button>
          </div>
        )}

        {mode === "upload" && (
          <div className="space-y-2">
            <input
              ref={fileInputRef}
              type="file"
              accept="image/*"
              className="hidden"
              onChange={(e) => {
                void onFileSelected(e.target.files?.[0]);
                e.target.value = "";
              }}
            />
            <Button type="button" variant="outline" className="w-full gap-2" onClick={() => fileInputRef.current?.click()}>
              <Upload className="h-4 w-4" /> {t("backoffice.orderScanner.pickImage")}
            </Button>
            <p className="text-xs text-muted-foreground">{t("backoffice.orderScanner.uploadHint")}</p>
          </div>
        )}
      </DialogContent>
    </Dialog>
  );
}
