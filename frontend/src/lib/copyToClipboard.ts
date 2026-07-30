/**
 * Copy text to the clipboard, with a fallback for browsers that expose no async
 * Clipboard API.
 *
 * `navigator.clipboard` is `undefined` outside a secure context — i.e. whenever the
 * back-office is reached over plain `http://` on anything other than `localhost`, which
 * is exactly how a LAN/demo deployment is served. Chrome, Edge and Firefox all gate it
 * the same way, so the API-key "copy" button would fail on every browser there.
 *
 * The fallback is the legacy hidden-textarea + `document.execCommand("copy")` trick:
 * deprecated but still implemented by every current browser, and it works on insecure
 * origins. It must run inside the user-gesture task, so call this directly from the
 * click handler without awaiting anything first.
 *
 * @returns `true` when the text was copied.
 */
export async function copyToClipboard(text: string): Promise<boolean> {
  if (!text) return false;

  if (typeof navigator !== "undefined" && navigator.clipboard?.writeText) {
    try {
      await navigator.clipboard.writeText(text);
      return true;
    } catch {
      // Permission denied or not focused — fall through to the legacy path.
    }
  }

  try {
    const ta = document.createElement("textarea");
    ta.value = text;
    // Keep it off-screen but still focusable/selectable (display:none would break the copy).
    ta.setAttribute("readonly", "");
    ta.style.position = "fixed";
    ta.style.top = "-9999px";
    ta.style.opacity = "0";
    document.body.appendChild(ta);
    ta.select();
    ta.setSelectionRange(0, text.length); // iOS Safari ignores select() alone.
    const ok = document.execCommand("copy");
    document.body.removeChild(ta);
    return ok;
  } catch {
    return false;
  }
}
