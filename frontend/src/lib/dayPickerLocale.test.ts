import { describe, expect, it } from "vitest";

import { dayPickerLocaleFromI18n } from "./dayPickerLocale";

describe("dayPickerLocaleFromI18n", () => {
  it("associe chaque langue du site à sa locale de calendrier, français par défaut", () => {
    expect(dayPickerLocaleFromI18n("fr").code).toBe("fr");
    expect(dayPickerLocaleFromI18n("en").code).toBe("en-GB");
    expect(dayPickerLocaleFromI18n("nl").code).toBe("nl-BE");
    expect(dayPickerLocaleFromI18n("de-DE").code).toBe("de");
    expect(dayPickerLocaleFromI18n(undefined).code).toBe("fr");
    expect(dayPickerLocaleFromI18n("es").code).toBe("fr");
  });
});
