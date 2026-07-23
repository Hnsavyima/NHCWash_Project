import { useEffect, useId, useRef } from "react";
import { useNavigate } from "react-router-dom";
import { Html5QrcodeScanner } from "html5-qrcode";
import { useTranslation } from "react-i18next";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { extractOrderReferenceFromScan } from "@/lib/orderReference";
import { ApiError } from "@/lib/api";
import { getStaffOrderByReference } from "@/services/orders";
import { toast } from "@/components/ui/sonner";

export type OrderScannerProps = {
  open: boolean;
  onOpenChange: (open: boolean) => void;
};

/**
 * Staff QR scanner: reads CMD-xxx from customer phone, resolves via API, navigates to order detail.
 */
export function OrderScanner({ open, onOpenChange }: OrderScannerProps) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const scannerRef = useRef<Html5QrcodeScanner | null>(null);
  const handledRef = useRef(false);
  const lastSoftErrorToastAt = useRef(0);
  const reactId = useId().replace(/:/g, "");
  const readerId = `html5qrcode-reader-${reactId}`;

  useEffect(() => {
    if (!open) {
      handledRef.current = false;
      if (scannerRef.current) {
        scannerRef.current.clear().catch(() => {});
        scannerRef.current = null;
      }
      return undefined;
    }

    const startTimer = window.setTimeout(() => {
      try {
        const scanner = new Html5QrcodeScanner(
          readerId,
          { fps: 10, qrbox: { width: 260, height: 260 } },
          false
        );
        scannerRef.current = scanner;

        scanner.render(
          async (decodedText) => {
            if (handledRef.current) return;
            const ref = extractOrderReferenceFromScan(decodedText);
            if (!ref) {
              toast.error(t("backoffice.orderScanner.invalidRef"));
              return;
            }
            handledRef.current = true;
            try {
              if (scannerRef.current) {
                await scannerRef.current.clear();
                scannerRef.current = null;
              }
              const order = await getStaffOrderByReference(ref);
              onOpenChange(false);
              navigate(`/backoffice/orders/${order.id}`);
            } catch (e) {
              handledRef.current = false;
              try {
                if (scannerRef.current) {
                  await scannerRef.current.clear();
                  scannerRef.current = null;
                }
              } catch {
                scannerRef.current = null;
              }
              toast.error(e instanceof ApiError ? e.message : t("backoffice.orderScanner.resolveError"));
              onOpenChange(false);
            }
          },
          () => {
            const now = Date.now();
            if (now - lastSoftErrorToastAt.current < 12_000) return;
            lastSoftErrorToastAt.current = now;
            toast.message(t("backoffice.orderScanner.scanHint"), {
              description: t("backoffice.orderScanner.scanHintSub"),
            });
          }
        );
      } catch (e) {
        toast.error(e instanceof Error ? e.message : t("backoffice.orderScanner.startError"));
        onOpenChange(false);
      }
    }, 200);

    return () => {
      window.clearTimeout(startTimer);
      if (scannerRef.current) {
        scannerRef.current.clear().catch(() => {});
        scannerRef.current = null;
      }
    };
  }, [open, readerId, navigate, onOpenChange, t]);

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-md gap-4">
        <DialogHeader>
          <DialogTitle>{t("backoffice.orderScanner.title")}</DialogTitle>
          <DialogDescription>{t("backoffice.orderScanner.description")}</DialogDescription>
        </DialogHeader>
        <div id={readerId} className="min-h-[280px] w-full overflow-hidden rounded-lg border border-border bg-muted/20" />
      </DialogContent>
    </Dialog>
  );
}
