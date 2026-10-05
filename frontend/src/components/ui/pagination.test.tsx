import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import i18n from "@/i18n";
import { Pagination } from "./pagination";

describe("Pagination", () => {
  it("affiche Précédent / Suivant dans la langue du visiteur", async () => {
    const labels: Record<string, [string, string]> = {
      fr: ["Précédent", "Suivant"],
      en: ["Previous", "Next"],
      nl: ["Vorige", "Volgende"],
      de: ["Zurück", "Weiter"],
    };
    for (const [lang, [previous, next]] of Object.entries(labels)) {
      await i18n.changeLanguage(lang);
      const { unmount } = render(<Pagination currentPage={2} totalPages={3} onPageChange={() => {}} />);
      expect(screen.getByRole("button", { name: previous })).toBeInTheDocument();
      expect(screen.getByRole("button", { name: next })).toBeInTheDocument();
      unmount();
    }
  });
});
