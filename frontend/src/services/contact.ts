import { apiRequest } from "@/lib/api";

export type ContactFormData = {
  name: string;
  email: string;
  phone?: string;
  subject: string;
  message: string;
};

export async function submitContactForm(data: ContactFormData): Promise<void> {
  const email = data.email.trim();
  const phone = (data.phone ?? "").trim();
  await apiRequest<void>("/contact", {
    method: "POST",
    body: JSON.stringify({
      name: data.name.trim(),
      // Omit blank optionals so backend @Email validation doesn't reject an empty string.
      email: email || undefined,
      phone: phone || undefined,
      subject: data.subject.trim(),
      message: data.message.trim(),
    }),
    skipAuth: true,
  });
}
