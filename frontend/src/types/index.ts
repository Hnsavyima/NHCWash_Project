// ===== Aligned with Spring Boot backend DTOs =====

export interface User {
  id: number;
  email: string;
  firstName: string;
  lastName: string;
  phone?: string | null;
  /** Persisted locale: FR, EN, NL */
  preferredLanguage?: string | null;
  /** Server path such as `/uploads/avatars/{uuid}.jpg` */
  avatarUrl?: string | null;
  roles: string[];
  /** EMPLOYEE sub-role (RECEPTION / LIVRAISON); null for clients and admins. */
  subRole?: string | null;
}

export interface UserUpdatePayload {
  firstName: string;
  lastName: string;
  phone?: string;
  preferredLanguage?: string;
}

/** PATCH /api/users/me — omitted fields are left unchanged. */
export interface UserProfilePatchPayload {
  firstName?: string;
  lastName?: string;
  phone?: string | null;
  preferredLanguage?: string;
}

/** Billing unit for a catalogue service (mirror of backend PricingUnit). */
export type PricingUnit = "PER_KG" | "PER_ITEM" | "FLAT";

/** GET /api/services — ServiceDTO */
export interface ServiceDto {
  id: number;
  name: string;
  /** Immutable French base name (never language-resolved). Used to pick a language-stable service icon. */
  baseName?: string | null;
  description: string | null;
  price: number | null;
  /** Present on admin catalogue; public list only returns active services. */
  active?: boolean | null;
  /** Admin catalogue: category FK for forms. */
  categoryId?: number | null;
  estimatedDelayHours?: number | null;
  /** Billing unit; defaults to PER_ITEM when absent. */
  pricingUnit?: PricingUnit | null;
  /** Minimum orderable quantity (kg or pieces); null = no minimum. */
  minQuantity?: number | null;
  /** Stable service identifier (e.g. EXPRESS_24H) — read-only; used to mirror backend scheduling rules. */
  systemCode?: string | null;
  /** Admin edit form: per-language name overrides. `name`/`description` are already resolved to `?lang`. */
  nameTranslations?: Record<string, string> | null;
  descriptionTranslations?: Record<string, string> | null;
}

/** GET /api/admin/services/meta/categories */
export interface ServiceCategoryDto {
  id: number;
  name: string;
}

/** POST/PUT /api/admin/services — ServiceUpsertRequest */
export interface ServiceUpsertPayload {
  name: string;
  description?: string | null;
  basePrice: number;
  categoryId: number;
  estimatedDelayHours?: number | null;
  active?: boolean | null;
  /** Required by the backend (@NotNull). */
  pricingUnit: PricingUnit;
  /** Minimum orderable quantity; null/omitted = no minimum. */
  minQuantity?: number | null;
  /** Optional per-language overrides ({en,nl,de}); French-only save allowed. */
  nameTranslations?: Record<string, string> | null;
  descriptionTranslations?: Record<string, string> | null;
}

export function serviceUnitPrice(s: ServiceDto): number {
  return s.price ?? 0;
}

/** GET/POST /api/addresses — UserAddressDTO */
export interface UserAddress {
  id: number;
  label?: string | null;
  street: string;
  number?: string | null;
  box?: string | null;
  postalCode?: string | null;
  city: string;
  country: string;
  defaultAddress: boolean;
}

/** Display helper: backend uses postalCode */
export function formatAddressLine(addr: UserAddress): string {
  const line2 = [addr.postalCode, addr.city].filter(Boolean).join(" ");
  return [addr.street, line2, addr.country].filter(Boolean).join(", ");
}

export interface UserAddressCreatePayload {
  label?: string;
  street: string;
  number?: string;
  box?: string;
  postalCode?: string;
  city: string;
  country: string;
  defaultAddress?: boolean;
}

/** GET /api/orders — OrderDTO */
export interface OrderItemDto {
  /** Immutable French snapshot captured at order creation (articleType). */
  serviceName: string;
  /** Live per-language display name (falls back to serviceName / snapshot). */
  resolvedServiceName?: string | null;
  quantity: number;
  unitPrice: number | null;
}

/** Display name for an order line: live-resolved translation, falling back to the French snapshot. */
export function orderItemDisplayName(item: OrderItemDto): string {
  return (item.resolvedServiceName ?? "").trim() || (item.serviceName ?? "").trim();
}

/** Public reference in emails / QR (matches backend `EmailTemplateService.formatOrderRef`). */
export function orderPublicReference(orderId: number): string {
  return `CMD-${String(orderId).padStart(3, "0")}`;
}

export interface OrderDto {
  id: number;
  status: string;
  totalPrice: number | null;
  createdAt: string | null;
  instructions: string | null;
  items: OrderItemDto[];
  paymentStatus: string;
  checkoutPaymentMode?: string | null;
  /** HOME_DELIVERY or IN_STORE (staff planning label). */
  fulfillmentMode?: string | null;
  /** Succeeded payment method when known (e.g. CARD, CASH, POS_TERMINAL). */
  paymentMethod?: string | null;
  /** Staff listing from GET /api/employee/orders */
  clientFirstName?: string | null;
  clientLastName?: string | null;
  clientEmail?: string | null;
  /** Staff: display name from API (first + last, or email). */
  clientName?: string | null;
  /** When payment was refunded (ISO string from API). */
  refundDate?: string | null;
  /** STRIPE_API | MANUAL_CASH | MANUAL_POS */
  refundMethod?: string | null;
  /** Stripe refund id or manual note. */
  refundReference?: string | null;
  /** Status transition trail (oldest first); present on single-order views. */
  statusHistory?: OrderStatusHistoryDto[] | null;
}

export interface OrderStatusHistoryDto {
  oldStatus: string | null;
  newStatus: string | null;
  changedBy: string | null;
  changedAt: string | null;
}

/** GET /api/admin/contacts — ContactMessageDTO */
export interface ContactMessageDto {
  id: number;
  name: string;
  email?: string | null;
  phone?: string | null;
  subject: string;
  message: string;
  createdAt: string | null;
  read: boolean;
}

/** GET /api/employee/notifications — StaffNotificationDTO (one row per recipient). */
export interface StaffNotificationDto {
  id: number;
  type: string;
  orderId: number | null;
  orderReference: string | null;
  clientName: string | null;
  totalAmount: number | null;
  orderStatus: string | null;
  createdAt: string | null;
  /** Read timestamp of the CURRENT user; null when unread. Never another user's state. */
  readAt: string | null;
}

/** GET /api/employee/notifications — StaffNotificationListDTO */
export interface StaffNotificationListDto {
  items: StaffNotificationDto[];
  unreadCount: number;
}

export function orderLineSubtotal(item: OrderItemDto): number {
  const u = item.unitPrice ?? 0;
  return u * item.quantity;
}

export function orderComputedSubtotal(order: OrderDto): number {
  return order.items.reduce((sum, i) => sum + orderLineSubtotal(i), 0);
}

export function orderDisplayTotal(order: OrderDto): number {
  if (order.totalPrice != null) return order.totalPrice;
  return orderComputedSubtotal(order);
}

/** Staff / backoffice: client label for tables (uses API `clientName` or first/last/email). */
export function orderClientDisplayName(order: OrderDto): string {
  const fromApi = order.clientName?.trim();
  if (fromApi) return fromApi;
  const joined = [order.clientFirstName, order.clientLastName].filter(Boolean).join(" ").trim();
  if (joined) return joined;
  const email = order.clientEmail?.trim();
  if (email) return email;
  return "—";
}

/**
 * Comma-separated list of an order's service labels, using the live per-language name resolved by the
 * backend (`?lang`), falling back to the French snapshot. No client-side catalog mapping needed.
 */
export function orderServiceSummary(order: OrderDto): string {
  return order.items
    .map((i) => orderItemDisplayName(i))
    .filter((s) => s !== "")
    .join(", ");
}

export type CheckoutPaymentMode = "ONLINE" | "CASH_ON_SITE";

/** HOME_DELIVERY = collected/delivered at home; IN_STORE = drop-off/pick-up at the shop (no delivery fee). */
export type FulfillmentMode = "HOME_DELIVERY" | "IN_STORE";

export interface CreateOrderPayload {
  items: { serviceId: number; quantity: number }[];
  instructions?: string;
  /** Client's current UI language, snapshotted onto the invoice at purchase. */
  lang?: string;
  /** Default when omitted: HOME_DELIVERY. */
  fulfillmentMode?: FulfillmentMode;
  /** Default when omitted: ONLINE (Stripe). */
  checkoutPaymentMode?: CheckoutPaymentMode;
  /**
   * Express consent that service performance may begin before the end of the 14-day withdrawal
   * period (Book VI, Code de droit économique). The server rejects an order without it.
   */
  immediateExecutionConsent: boolean;
}

export type OrderStatusKey =
  | "PENDING"
  | "RECEIVED"
  | "PAID"
  | "PROCESSING"
  | "READY"
  | "DELIVERED"
  | "CANCELLED";

export const ORDER_STATUS_CONFIG: Record<string, { label: string; color: string }> = {
  PENDING: { label: "En attente", color: "bg-warning/10 text-warning" },
  RECEIVED: { label: "Reçue", color: "bg-warning/10 text-warning" },
  PAID: { label: "Payée", color: "bg-success/10 text-success" },
  PROCESSING: { label: "En traitement", color: "bg-info/10 text-info" },
  READY: { label: "Prête", color: "bg-info/10 text-info" },
  DELIVERED: { label: "Livrée", color: "bg-success/10 text-success" },
  CANCELLED: { label: "Annulée", color: "bg-destructive/10 text-destructive" },
  REFUNDED: { label: "Remboursée", color: "bg-muted text-muted-foreground" },
};

export function statusBadgeClass(status: string): string {
  const color = ORDER_STATUS_CONFIG[status]?.color ?? "bg-muted text-muted-foreground";
  return `${color} inline-flex items-center whitespace-nowrap`;
}

/** GET /api/timeslots — TimeSlotDTO */
export interface TimeSlotDto {
  id: number;
  slotType: "PICKUP" | "DELIVERY";
  startAt: string;
  endAt: string;
  capacityMax: number;
  remainingCapacity: number | null;
  active: boolean | null;
}

/** DELETE /api/admin/timeslots/{id} */
export interface TimeSlotDeleteResultDto {
  hardDeleted: boolean;
  slot: TimeSlotDto | null;
}

export type DayOfWeek =
  | "MONDAY"
  | "TUESDAY"
  | "WEDNESDAY"
  | "THURSDAY"
  | "FRIDAY"
  | "SATURDAY"
  | "SUNDAY";

export const DAYS_OF_WEEK: DayOfWeek[] = [
  "MONDAY",
  "TUESDAY",
  "WEDNESDAY",
  "THURSDAY",
  "FRIDAY",
  "SATURDAY",
  "SUNDAY",
];

/** GET/POST/PUT /api/admin/slot-templates — RecurringSlotTemplateDto */
export interface RecurringSlotTemplateDto {
  id: number;
  dayOfWeek: DayOfWeek;
  slotType: "PICKUP" | "DELIVERY";
  startTime: string;
  endTime: string;
  capacityMax: number;
  active: boolean | null;
}

export interface RecurringSlotTemplatePayload {
  dayOfWeek: DayOfWeek;
  slotType: "PICKUP" | "DELIVERY";
  startTime: string;
  endTime: string;
  capacityMax: number;
  active?: boolean;
}

/** GET/POST /api/admin/closure-periods — ClosurePeriodDto */
export interface ClosurePeriodDto {
  id: number;
  startDate: string;
  endDate: string;
  reason: string | null;
}

export interface ClosurePeriodPayload {
  startDate: string;
  endDate: string;
  reason?: string;
}

/** GET/PUT /api/admin/timeslots/settings — SlotGenerationSettingsDto */
export interface SlotGenerationSettingsDto {
  autoGenerationEnabled: boolean;
  slotGenerationHorizonDays: number;
}

/** POST /api/admin/timeslots/generate-now — SlotGenerationResultDto */
export interface SlotGenerationResultDto {
  skipped: boolean;
  created: number;
}

/** POST /api/admin/slot-templates/seed-standard-week */
export interface SeedStandardWeekPayload {
  capacityMax?: number;
  alsoGenerate?: boolean;
}

export interface SeedStandardWeekResultDto {
  rulesCreated: number;
  rulesSkipped: number;
  slotsCreated: number;
}

export interface AppointmentDto {
  id: number;
  orderId: number;
  timeSlotId: number;
  addressId: number;
  appointmentType: "PICKUP" | "DELIVERY";
  status: string;
  createdAt?: string;
  updatedAt?: string;
}

/** POST body uses `type` (see AppointmentBookingRequestDTO) */
export interface AppointmentBookingPayload {
  orderId: number;
  timeSlotId: number;
  /** Required for HOME_DELIVERY; omit/null for IN_STORE. */
  addressId?: number | null;
  type: "PICKUP" | "DELIVERY";
}

export type PaymentProvider = "STRIPE" | "PAYPAL" | "ONSITE";
export type PaymentMethod = "CARD" | "CASH" | "POS_TERMINAL";

export interface PaymentRequestPayload {
  orderId: number;
  provider: PaymentProvider;
  method: PaymentMethod;
  currency?: string;
}

/** {@code POST /api/payments/order/{id}} — open {@link CheckoutSessionResponse.url} in the browser. */
export interface CheckoutSessionResponse {
  url: string;
}

export interface PaymentDto {
  id: number;
  orderId: number;
  amount: number;
  currency: string;
  provider: PaymentProvider;
  method: PaymentMethod;
  status: string;
  providerTxId?: string | null;
  paidAt?: string | null;
  createdAt?: string | null;
}

export interface InvoiceLineDto {
  id: number;
  label: string;
  quantity: number;
  unitPrice: number;
  lineTotal: number;
}

export interface InvoiceDto {
  id: number;
  orderId: number;
  invoiceNumber: string;
  issuedAt: string;
  vatRate: number;
  subtotal: number;
  vatAmount: number;
  total: number;
  pdfPath?: string | null;
  lines: InvoiceLineDto[];
}

export interface PaymentResultDto {
  payment: PaymentDto;
  invoice: InvoiceDto;
}

/** GET /api/public/settings & /api/admin/settings */
export interface GlobalSettingsDto {
  companyName: string;
  contactEmail: string;
  contactPhone: string;
  address: string;
  vatNumber: string;
  openingHoursDescription: string;
  supportEmail: string;
  /** Order economics; null = rule disabled. Mirror for UX only — backend stays authoritative. */
  minimumOrderAmount: number | null;
  deliveryFee: number | null;
  freeDeliveryThreshold: number | null;
}

export interface ApiKeyListItemDto {
  id: number;
  name: string;
  maskedKey: string;
  createdAt: string | null;
  active: boolean;
}

export interface CreateApiKeyResponseDto {
  id: number;
  name: string;
  key: string;
  createdAt: string | null;
}

// ===== Reviews (Phase 5) =====
export interface ReviewPublicDto {
  id: number;
  rating: number;
  comment: string | null;
  /** "Marie D." — derived server-side; never full identity/email. */
  displayName: string;
  createdAt: string | null;
  edited: boolean;
  verified: boolean;
}

/** POST /api/reviews/{id}/translate — machine translation of one published review's comment. */
export interface ReviewTranslationDto {
  reviewId: number;
  /** Site language the text was translated into (fr, en, nl, de). */
  lang: string;
  translatedText: string;
  /** Language DeepL detected on the original, e.g. "FR"; null when it reported none. */
  detectedSourceLang: string | null;
  /** Always true — the UI must label the text as machine-produced and keep the original reachable. */
  machineTranslated: boolean;
}

export interface ReviewSummary {
  average: number;
  count: number;
}

export interface ReviewWallDto {
  content: ReviewPublicDto[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  summary: ReviewSummary;
}

export interface ReviewOwnDto {
  id: number;
  rating: number;
  comment: string | null;
  status: string;
  edited: boolean;
  createdAt: string | null;
  updatedAt: string | null;
}

/** GET /api/reviews/me — own review (null if none) + eligibility. */
export interface MyReviewDto {
  review: ReviewOwnDto | null;
  canReview: boolean;
}

export interface ReviewAdminDto {
  id: number;
  rating: number;
  comment: string | null;
  status: string;
  hiddenReason: string | null;
  hiddenAt: string | null;
  authorName: string;
  authorEmail: string;
  edited: boolean;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface ReviewRequestPayload {
  rating: number;
  comment?: string | null;
}
