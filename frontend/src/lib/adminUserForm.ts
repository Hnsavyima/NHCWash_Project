/** Account kind chosen in the admin create dialog. */
export type AdminUserRole = "CLIENT" | "EMPLOYEE";
export type EmployeeSubRole = "RECEPTION" | "LIVRAISON";

export interface AdminUserFormValues {
  firstName: string;
  lastName: string;
  email: string;
  phone: string;
  preferredLanguage: string;
  role: AdminUserRole;
  /** "" when none selected yet; required when role is EMPLOYEE. */
  subRole: EmployeeSubRole | "";
}

/** Error code per field; absent field = valid. Component maps codes to i18n. */
export interface AdminUserFormErrors {
  firstName?: "required";
  lastName?: "required";
  email?: "required" | "email";
  phone?: "required" | "phone";
  subRole?: "required";
}

export interface AdminUserFormRules {
  requireEmail: boolean;
  /** Phone is required on create (mirrors public registration); optional on edit. */
  requirePhone: boolean;
}

// Pragmatic shape checks; the backend enforces the authoritative @Email / @Pattern validation.
const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
// Same rule as public registration (MultipartSignupRequest.phone).
const PHONE_RE = /^\+?[0-9\s\-()]{8,22}$/;

export function isValidEmail(value: string): boolean {
  return EMAIL_RE.test(value.trim());
}

export function isValidPhone(value: string): boolean {
  return PHONE_RE.test(value.trim());
}

/**
 * Validates the admin create/edit form. Create passes {requireEmail:true, requirePhone:true} to match
 * public registration; edit passes both false (email read-only, phone already existing).
 * Returns a map of field → error code; an empty object means valid.
 */
export function validateAdminUserForm(
  values: AdminUserFormValues,
  opts: AdminUserFormRules,
): AdminUserFormErrors {
  const errors: AdminUserFormErrors = {};
  if (!values.firstName.trim()) errors.firstName = "required";
  if (!values.lastName.trim()) errors.lastName = "required";
  if (opts.requireEmail) {
    const email = values.email.trim();
    if (!email) errors.email = "required";
    else if (!isValidEmail(email)) errors.email = "email";
  }
  if (opts.requirePhone) {
    const phone = values.phone.trim();
    if (!phone) errors.phone = "required";
    else if (!isValidPhone(phone)) errors.phone = "phone";
  }
  // Sub-role is mandatory when creating an employee (mirrors the server rule).
  if (values.role === "EMPLOYEE" && !values.subRole) {
    errors.subRole = "required";
  }
  return errors;
}

export function isAdminUserFormValid(values: AdminUserFormValues, opts: AdminUserFormRules): boolean {
  return Object.keys(validateAdminUserForm(values, opts)).length === 0;
}
