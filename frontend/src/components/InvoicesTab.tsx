import { useState } from 'react';
import { Download, GitBranch, Play } from 'lucide-react';
import { Invoice, SagaInstance, Subscription } from '../types';
import { apiRequest, downloadInvoicePdf, formatDate, formatDateTime, formatUsd } from '../lib/api';
import { StatusBadge } from './StatusBadge';

interface InvoicesTabProps {
  invoices: Invoice[];
  sagas: SagaInstance[];
  subscriptions: Subscription[];
  onRefresh: () => void;
  onNotify: (msg: string) => void;
}

export function InvoicesTab({ invoices, sagas, subscriptions, onRefresh, onNotify }: InvoicesTabProps) {
  const [selectedSubId, setSelectedSubId] = useState('');
  const [cycle, setCycle] = useState('2026-12');
  const [simulateFailure, setSimulateFailure] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function runBillingSaga(e: React.FormEvent) {
    e.preventDefault();
    const sub = subscriptions.find((s) => s.id === selectedSubId) || subscriptions[0];
    if (!sub) {
      setError('No subscription available.');
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const inv = await apiRequest<Invoice>('/api/invoices/generate', {
        method: 'POST',
        body: JSON.stringify({
          tenantId: sub.tenantId,
          subscriptionId: sub.id,
          billingCycle: cycle,
          planCode: sub.planCode,
          basePriceCents: sub.priceCents,
          includedApiCalls: sub.includedApiCalls,
          apiCallOverageCentsPer1k: sub.apiCallOverageCentsPer1k,
          includedStorageGb: sub.includedStorageGb,
          storageOverageCentsPerGb: sub.storageOverageCentsPerGb,
          triggerPayment: true,
          simulatePaymentFailure: simulateFailure,
        }),
      });
      onNotify(`Invoice ${inv.invoiceNumber} processed (idempotent) — Saga triggered.`);
      setTimeout(onRefresh, 800);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to run billing saga');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="space-y-6">
      {/* Live Saga Trigger Card */}
      <form onSubmit={runBillingSaga} className="card p-5 flex flex-wrap items-end gap-4">
        <div className="flex-1 min-w-[200px]">
          <label className="block text-xs font-semibold text-slate-600 mb-1">Subscription</label>
          <select
            value={selectedSubId || subscriptions[0]?.id || ''}
            onChange={(e) => setSelectedSubId(e.target.value)}
            className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm bg-white"
          >
            {subscriptions.map((s) => (
              <option key={s.id} value={s.id}>
                {s.tenantId} — {s.planCode} ({s.status})
              </option>
            ))}
          </select>
        </div>
        <div className="w-36">
          <label className="block text-xs font-semibold text-slate-600 mb-1">Billing Cycle</label>
          <input
            value={cycle}
            onChange={(e) => setCycle(e.target.value)}
            placeholder="YYYY-MM"
            className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        </div>
        <label className="flex items-center gap-2 text-xs font-medium text-slate-700 pb-2.5 cursor-pointer">
          <input
            type="checkbox"
            checked={simulateFailure}
            onChange={(e) => setSimulateFailure(e.target.checked)}
            className="rounded border-slate-300 text-rose-600"
          />
          Simulate payment failure (test Saga rollback)
        </label>
        <button
          type="submit"
          disabled={busy || subscriptions.length === 0}
          className="inline-flex items-center gap-2 rounded-lg bg-indigo-600 hover:bg-indigo-700 text-white px-4 py-2 text-sm font-semibold disabled:opacity-60"
        >
          <Play className="h-4 w-4" />
          {busy ? 'Running...' : 'Run Billing Cycle Saga'}
        </button>
      </form>

      {error && (
        <div className="rounded-lg bg-rose-50 border border-rose-200 px-4 py-3 text-sm text-rose-700">{error}</div>
      )}

      {/* Invoices Table */}
      <div className="card overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-100">
          <h3 className="text-sm font-bold text-slate-900">Invoices</h3>
          <p className="text-xs text-slate-500">Idempotent per (tenant_id, billing_cycle) • OpenPDF export</p>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500">
              <tr>
                <th className="px-5 py-3">Invoice #</th>
                <th className="px-5 py-3">Tenant</th>
                <th className="px-5 py-3">Cycle</th>
                <th className="px-5 py-3">Base</th>
                <th className="px-5 py-3">Overage</th>
                <th className="px-5 py-3">Total</th>
                <th className="px-5 py-3">Status</th>
                <th className="px-5 py-3">Due</th>
                <th className="px-5 py-3 text-right">PDF</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {invoices.map((inv) => (
                <tr key={inv.id} className="hover:bg-slate-50/70">
                  <td className="px-5 py-3 font-mono text-xs font-semibold text-slate-800">{inv.invoiceNumber}</td>
                  <td className="px-5 py-3 text-slate-700">{inv.tenantId}</td>
                  <td className="px-5 py-3 text-slate-600">{inv.billingCycle}</td>
                  <td className="px-5 py-3 text-slate-600">{formatUsd(inv.baseAmountCents)}</td>
                  <td className="px-5 py-3 text-slate-600">
                    {formatUsd(inv.apiOverageCents + inv.storageOverageCents)}
                  </td>
                  <td className="px-5 py-3 font-bold text-slate-900">{formatUsd(inv.totalAmountCents)}</td>
                  <td className="px-5 py-3"><StatusBadge status={inv.status} /></td>
                  <td className="px-5 py-3 text-slate-500">{formatDate(inv.dueDate)}</td>
                  <td className="px-5 py-3 text-right">
                    <button
                      onClick={() => downloadInvoicePdf(inv.id, inv.invoiceNumber).catch((e) => setError(e.message))}
                      className="inline-flex items-center gap-1 rounded-md border border-slate-200 px-2.5 py-1 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                    >
                      <Download className="h-3.5 w-3.5" /> PDF
                    </button>
                  </td>
                </tr>
              ))}
              {invoices.length === 0 && (
                <tr>
                  <td colSpan={9} className="p-8 text-center text-slate-400">No invoices generated yet.</td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Saga Instances Table */}
      <div className="card overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-100 flex items-center gap-2">
          <GitBranch className="h-4 w-4 text-violet-600" />
          <div>
            <h3 className="text-sm font-bold text-slate-900">Orchestrated Billing Sagas</h3>
            <p className="text-xs text-slate-500">Distributed transaction state across invoice, payment &amp; billing services</p>
          </div>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500">
              <tr>
                <th className="px-5 py-3">Tenant</th>
                <th className="px-5 py-3">Cycle</th>
                <th className="px-5 py-3">Current Step</th>
                <th className="px-5 py-3">Status</th>
                <th className="px-5 py-3">Failure / Compensation</th>
                <th className="px-5 py-3">Updated</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {sagas.map((s) => (
                <tr key={s.id} className="hover:bg-slate-50/70">
                  <td className="px-5 py-3 font-semibold text-slate-800">{s.tenantId}</td>
                  <td className="px-5 py-3 text-slate-600">{s.billingCycle}</td>
                  <td className="px-5 py-3 font-mono text-xs text-slate-600">{s.currentStep}</td>
                  <td className="px-5 py-3"><StatusBadge status={s.status} /></td>
                  <td className="px-5 py-3 text-xs text-rose-600">{s.failureReason || '—'}</td>
                  <td className="px-5 py-3 text-xs text-slate-500">{formatDateTime(s.updatedAt)}</td>
                </tr>
              ))}
              {sagas.length === 0 && (
                <tr>
                  <td colSpan={6} className="p-8 text-center text-slate-400">No Sagas recorded yet.</td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
