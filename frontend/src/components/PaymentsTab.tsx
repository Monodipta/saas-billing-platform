import { ShieldCheck } from 'lucide-react';
import { Payment, WebhookEvent } from '../types';
import { formatDateTime, formatUsd } from '../lib/api';
import { StatusBadge } from './StatusBadge';

interface PaymentsTabProps {
  payments: Payment[];
  webhooks: WebhookEvent[];
  isAdmin: boolean;
}

export function PaymentsTab({ payments, webhooks, isAdmin }: PaymentsTabProps) {
  return (
    <div className="space-y-6">
      <div className="card overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-100">
          <h3 className="text-sm font-bold text-slate-900">Payment Attempts</h3>
          <p className="text-xs text-slate-500">Every charge protected by UNIQUE idempotency_key</p>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500">
              <tr>
                <th className="px-5 py-3">Gateway Ref</th>
                <th className="px-5 py-3">Tenant</th>
                <th className="px-5 py-3">Amount</th>
                <th className="px-5 py-3">Status</th>
                <th className="px-5 py-3">Idempotency Key</th>
                <th className="px-5 py-3">Note</th>
                <th className="px-5 py-3">Created</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {payments.map((p) => (
                <tr key={p.id} className="hover:bg-slate-50/70">
                  <td className="px-5 py-3 font-mono text-xs text-slate-700">{p.gatewayRef}</td>
                  <td className="px-5 py-3 text-slate-700">{p.tenantId}</td>
                  <td className="px-5 py-3 font-bold text-slate-900">{formatUsd(p.amountCents)}</td>
                  <td className="px-5 py-3"><StatusBadge status={p.status} /></td>
                  <td className="px-5 py-3 font-mono text-[11px] text-slate-500 max-w-[180px] truncate">{p.idempotencyKey}</td>
                  <td className="px-5 py-3 text-xs text-rose-600">{p.failureReason || '—'}</td>
                  <td className="px-5 py-3 text-xs text-slate-500">{formatDateTime(p.createdAt)}</td>
                </tr>
              ))}
              {payments.length === 0 && (
                <tr>
                  <td colSpan={7} className="p-8 text-center text-slate-400">No payments yet.</td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {isAdmin && (
        <div className="card overflow-hidden">
          <div className="px-5 py-4 border-b border-slate-100 flex items-center gap-2">
            <ShieldCheck className="h-4 w-4 text-emerald-600" />
            <div>
              <h3 className="text-sm font-bold text-slate-900">Webhook Audit Log (HMAC-SHA256)</h3>
              <p className="text-xs text-slate-500">Constant-time signature verified &amp; deduplicated by webhook_event_id</p>
            </div>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-sm text-left">
              <thead className="bg-slate-50 text-xs uppercase text-slate-500">
                <tr>
                  <th className="px-5 py-3">Webhook Event ID</th>
                  <th className="px-5 py-3">Type</th>
                  <th className="px-5 py-3">Signature</th>
                  <th className="px-5 py-3">Processed</th>
                  <th className="px-5 py-3">Received</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {webhooks.map((w) => (
                  <tr key={w.id} className="hover:bg-slate-50/70">
                    <td className="px-5 py-3 font-mono text-xs text-slate-700">{w.webhookEventId}</td>
                    <td className="px-5 py-3 text-slate-700">{w.eventType}</td>
                    <td className="px-5 py-3">
                      <span className={`text-xs font-semibold ${w.signatureValid ? 'text-emerald-600' : 'text-rose-600'}`}>
                        {w.signatureValid ? 'VALID' : 'INVALID'}
                      </span>
                    </td>
                    <td className="px-5 py-3 text-xs text-slate-600">{w.processed ? 'Yes' : 'No'}</td>
                    <td className="px-5 py-3 text-xs text-slate-500">{formatDateTime(w.receivedAt)}</td>
                  </tr>
                ))}
                {webhooks.length === 0 && (
                  <tr>
                    <td colSpan={5} className="p-8 text-center text-slate-400">No webhook deliveries yet.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
