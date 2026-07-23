import { describe, it, expect } from "vitest";
import { validateAdminUserForm, isValidEmail, isValidPhone, isAdminUserFormValid } from "./adminUserForm";

import type { AdminUserFormValues } from "./adminUserForm";

const base: AdminUserFormValues = {
  firstName: "Nadia",
  lastName: "Sav",
  email: "nadia@example.com",
  phone: "+32 470 12 34 56",
  preferredLanguage: "FR",
  role: "CLIENT",
  subRole: "",
};
const CREATE = { requireEmail: true, requirePhone: true };
const EDIT = { requireEmail: false, requirePhone: false };

describe("isValidEmail", () => {
  it("accepts well-formed and rejects malformed", () => {
    expect(isValidEmail("a@b.co")).toBe(true);
    expect(isValidEmail(" nadia@example.com ")).toBe(true);
    expect(isValidEmail("nope")).toBe(false);
    expect(isValidEmail("a@b")).toBe(false);
    expect(isValidEmail("")).toBe(false);
  });
});

describe("isValidPhone", () => {
  it("matches the public-registration phone rule", () => {
    expect(isValidPhone("+32 470 12 34 56")).toBe(true);
    expect(isValidPhone("0470123456")).toBe(true);
    expect(isValidPhone("123")).toBe(false); // too short
    expect(isValidPhone("abc")).toBe(false);
    expect(isValidPhone("")).toBe(false);
  });
});

describe("validateAdminUserForm (create — requireEmail+requirePhone)", () => {
  it("passes for a complete form", () => {
    expect(validateAdminUserForm(base, CREATE)).toEqual({});
    expect(isAdminUserFormValid(base, CREATE)).toBe(true);
  });
  it("flags missing names", () => {
    expect(validateAdminUserForm({ ...base, firstName: "  ", lastName: "" }, CREATE)).toEqual({
      firstName: "required",
      lastName: "required",
    });
  });
  it("flags missing and malformed email", () => {
    expect(validateAdminUserForm({ ...base, email: "" }, CREATE)).toEqual({ email: "required" });
    expect(validateAdminUserForm({ ...base, email: "bad" }, CREATE)).toEqual({ email: "email" });
  });
  it("flags missing and malformed phone", () => {
    expect(validateAdminUserForm({ ...base, phone: "" }, CREATE)).toEqual({ phone: "required" });
    expect(validateAdminUserForm({ ...base, phone: "abc" }, CREATE)).toEqual({ phone: "phone" });
  });
});

describe("validateAdminUserForm (employee sub-role)", () => {
  it("requires a sub-role when role is EMPLOYEE", () => {
    expect(validateAdminUserForm({ ...base, role: "EMPLOYEE", subRole: "" }, CREATE)).toEqual({
      subRole: "required",
    });
    expect(validateAdminUserForm({ ...base, role: "EMPLOYEE", subRole: "LIVRAISON" }, CREATE)).toEqual({});
  });
  it("ignores sub-role for a client", () => {
    expect(validateAdminUserForm({ ...base, role: "CLIENT", subRole: "" }, CREATE)).toEqual({});
  });
});

describe("validateAdminUserForm (edit — nothing required beyond names)", () => {
  it("ignores email and phone entirely", () => {
    expect(validateAdminUserForm({ ...base, email: "", phone: "" }, EDIT)).toEqual({});
    expect(validateAdminUserForm({ ...base, email: "bad", phone: "bad" }, EDIT)).toEqual({});
  });
  it("still requires names", () => {
    expect(validateAdminUserForm({ ...base, firstName: "" }, EDIT)).toEqual({ firstName: "required" });
  });
});
