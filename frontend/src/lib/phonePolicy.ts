/**
 * Matches backend `PhoneRules.PATTERN` (Belgian mobiles and landlines, national or international form).
 *
 * Accepted: mobile `+32 4[5-9]X XX XX XX` / `04XX XX XX XX`, landline `+32 2 XXX XX XX` / `02 XXX XX XX`
 * and the other area codes. Separators (space, dot, dash, slash, parentheses) and the `0032` prefix are
 * tolerated on input; the server normalises to `+32XXXXXXXXX` before storing.
 *
 * This check is for user experience only — it is trivially bypassed by calling the API directly, so the
 * server enforces the same rule on every write path. Keep the two in step: the previous duplicate of this
 * regex allowed `.` here but not on the backend, so `0490.84.05.60` passed the browser and was then
 * refused by the server.
 */
export const PHONE_POLICY_REGEX =
  /^[\s(]*(?:\+32|0032|0)[\s./()-]*(?:4[5-9](?:[\s./()-]*\d){7}|[1-9](?:[\s./()-]*\d){7})\s*$/;

/** True when the value is an acceptable Belgian number. Empty is NOT accepted — callers decide if optional. */
export function isValidBelgianPhone(value: string): boolean {
  return PHONE_POLICY_REGEX.test(value.trim());
}
