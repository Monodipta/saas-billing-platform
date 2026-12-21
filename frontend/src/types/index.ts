export interface UserProfile {
  id: string;
  username: string;
  email: string;
  tenantId: string;
  role: 'PLATFORM_ADMIN' | 'TENANT_ADMIN' | string;
  emailVerified: boolean;
  active: boolean;
}

export interface Plan {
  id: string;
  code: string;
  name: string;
  description: string;
  currentVersion: number;
  active: boolean;
  priceCents: number;
  billingInterval: 'MONTHLY' | 'YEARLY';
  includedApiCalls: number;
  apiCallOverageCentsPer1k: number;
  includedStorageGb: number;
  storageOverageCentsPerGb: number;
  includedSeats: number;
  effectiveFrom: string;
}

export interface Tenant {
  id: string;
  name: string;
  slug: string;
  contactEmail: string;
  status: string;
  createdAt: string;
}

export interface Subscription {
  id: string;
  tenantId: string;
  planId: string;
  planCode: string;
  planName: string;
  planVersion: number;
  status: 'TRIALING' | 'ACTIVE' | 'PAST_DUE' | 'CANCELED';
  priceCents: number;
  billingInterval: 'MONTHLY' | 'YEARLY';
  includedApiCalls: number;
  apiCallOverageCentsPer1k: number;
  includedStorageGb: number;
  storageOverageCentsPerGb: number;
  pendingPlanId: string | null;
  pendingPlanVersion: number | null;
  currentPeriodStart: string;
  currentPeriodEnd: string;
  trialEnd: string | null;
  canceledAt: string | null;
  failedPaymentAttempts: number;
  prorationChargeCents: number;
}

export interface AuditLog {
  id: string;
  tenantId: string;
  subscriptionId: string;
  fromState: string | null;
  toState: string;
  action: string;
  reason: string;
  triggeredBy: string;
  prorationCents: number;
  correlationId: string | null;
  createdAt: string;
}

export interface UsageSummary {
  tenantId: string;
  billingCycle: string;
  apiCalls: number;
  apiCallsQuota: number;
  apiCallsOverage: number;
  storageGb: number;
  storageQuotaGb: number;
  storageOverageGb: number;
  activeSeats: number;
  seatsQuota: number;
}

export interface InvoiceLineItem {
  id: string;
  description: string;
  quantity: number;
  unitPriceCents: number;
  amountCents: number;
}

export interface Invoice {
  id: string;
  invoiceNumber: string;
  tenantId: string;
  subscriptionId: string;
  billingCycle: string;
  planCode: string;
  baseAmountCents: number;
  apiOverageCents: number;
  storageOverageCents: number;
  totalAmountCents: number;
  apiCallsUsed: number;
  storageGbUsed: number;
  status: 'OPEN' | 'PAID' | 'PAYMENT_FAILED' | 'VOID';
  dueDate: string;
  paidAt: string | null;
  createdAt: string;
  lineItems: InvoiceLineItem[];
}

export interface SagaInstance {
  id: string;
  sagaType: string;
  tenantId: string;
  subscriptionId: string;
  invoiceId: string | null;
  billingCycle: string;
  status: string;
  currentStep: string;
  failureReason: string | null;
  correlationId: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface Payment {
  id: string;
  invoiceId: string;
  tenantId: string;
  subscriptionId: string;
  amountCents: number;
  currency: string;
  status: 'PENDING' | 'SUCCEEDED' | 'FAILED';
  idempotencyKey: string;
  gatewayRef: string;
  failureReason: string | null;
  attemptNumber: number;
  createdAt: string;
}

export interface WebhookEvent {
  id: string;
  webhookEventId: string;
  eventType: string;
  payload: string;
  signatureValid: boolean;
  processed: boolean;
  receivedAt: string;
}

export interface NotificationLog {
  id: string;
  event_id: string;
  event_type: string;
  tenant_id: string;
  channel: string;
  subject: string;
  body: string;
  status: string;
  correlation_id: string | null;
  created_at: string;
}
