import { apiRequest } from "@/lib/api";

/**
 * Fiche client en lecture seule pour le personnel (`GET /api/employee/customers`).
 *
 * Type délibérément distinct de `AdminUserRowDto` : le back-end renvoie ici un DTO minimal
 * (StaffCustomerDTO) sans rôle, sans état actif et sans archivage. Ne pas l'élargir sans se demander
 * si un livreur a besoin de voir le champ ajouté.
 */
export type StaffCustomerDto = {
  id: number;
  firstName: string | null;
  lastName: string | null;
  email: string | null;
  phone: string | null;
  /** "rue numéro, code postal ville" ; null quand le client n'a aucune adresse. */
  defaultAddressSummary: string | null;
};

/** Comptes CLIENT uniquement — la restriction est appliquée côté serveur, dans la requête. */
export async function getStaffCustomers(): Promise<StaffCustomerDto[]> {
  return apiRequest<StaffCustomerDto[]>("/employee/customers");
}
