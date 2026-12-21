import { useState } from 'react';
import { ArrowUpRight, History, X } from 'lucide-react';
import { AuditLog, Plan, Subscription, Tenant } from '../types';
import { apiRequest, formatDate, formatDateTime, formatUsd } from '../lib/api';
import { StatusBadge } from './StatusBadge';

interface SubscriptionsTabProps {
  tenants: Tenant[];
  subscriptions: Subscription[];
  plans: Plan[];
  isAdmin: boolean;
  onRefresh: () => void;
  onNotify: (msg: string) => void;
}

export function SubscriptionsTab({
  tenants,
  subscriptions,
  plans,
  isAdmin,
  onRefresh,
  onNotify,
}: SubscriptionsTabProps) {
  const [auditModal, setAuditModal] = useState<{ title: string; logs: AuditLog[] } | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function viewAudit(sub: Subscription) {
    try {
      const logs = isAdmin
        ? (await apiRequest<AuditLog[]>('/api/admin/audit-logs')).filter((l) => l.subscriptionId === sub.id)
        : await apiRequest<AuditLog[]>(`/api/subscriptions/${sub.id}/audit-logs`);
      setAuditModal({ title: `Audit Trail — ${sub.tenantId} (${sub.planCode})`, logs });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load audit logs');
    }
  }

  async function upgradeSub(sub: Subscription) {
    const nextPlan = plans.find((p) => p.priceCents > sub.priceCents);
    if (!nextPlan) {
      setError('No higher-priced plan available to upgrade to.');
      return;
    }
    try {
      setError(null);
      const res = await apiRequest<Subscription>(`/api/subscriptions/${sub.id}/upgrade`, {
        method: 'PATCH',
        body: JSON.stringify({ newPlanId: nextPlan.id, reason: 'Dashboard upgrade' }),
      });
      onNotify(`Upgraded to ${res.planCode}. Proration charge: ${formatUsd(res.prorationChargeCents)}.`);
      onRefresh();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Upgrade failed');
    }
  }

  async function cancelSub(sub: Subscription) {
    try {
      setError(null);
      await apiRequest(`/api/subscriptions/${sub.id}/cancel`, {
        method: 'POST',
        body: JSON.stringify({ reason: 'Canceled via console' }),
      });
      onNotify(`Canceled subscription for ${sub.tenantId}.`);
      onRefresh();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Cancel failed');
    }
  }

  return (
    <div className="space-y-6">
      {error && (
        <div className="rounded-lg bg-rose-50 border border-rose-200 px-4 py-3 text-sm text-rose-700">{error}</div>
      )}

      {isAdmin && tenants.length > 0 && (
        <div className="card overflow-hidden">
          <div className="px-5 py-4 border-b border-slate-100">
            <h3 className="text-sm font-bold text-slate-900">Registered Tenants</h3>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-sm text-left">
              <thead className="bg-slate-50 text-xs uppercase text-slate-500">
                <tr>
                  <th className="px-5 py-3">Tenant ID</th>
                  <th className="px-5 py-3">Company</th>
                  <th className="px-5 py-3">Contact</th>
                  <th className="px-5 py-3">Status</th>
                  <th className="px-5 py-3">Created</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {tenants.map((t) => (
                  <tr key={t.id} className="hover:bg-slate-50/70">
                    <td className="px-5 py-3 font-mono text-xs text-slate-600">{t.id}</td>
                    <td className="px-5 py-3 font-semibold text-slate-900">{t.name}</td>
                    <td className="px-5 py-3 text-slate-600">{t.contactEmail}</td>
                    <td className="px-5 py-3"><StatusBadge status={t.status} /></td>
                    <td className="px-5 py-3 text-slate-500">{formatDate(t.createdAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      <div className="card overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-100">
          <h3 className="text-sm font-bold text-slate-900">Subscriptions Lifecycle</h3>
          <p className="text-xs text-slate-500">Manage trials, active accounts, overdue balances, and cancellations</p>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500">
              <tr>
                <th className="px-5 py-3">Tenant</th>
                <th className="px-5 py-3">Plan</th>
                <th className="px-5 py-3">MRR</th>
                <th className="px-5 py-3">Status</th>
                <th className="px-5 py-3">Period End</th>
                <th className="px-5 py-3">Retries</th>
                <th className="px-5 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {subscriptions.map((sub) => (
                <tr key={sub.id} className="hover:bg-slate-50/70">
                  <td className="px-5 py-3 font-semibold text-slate-900">{sub.tenantId}</td>
                  <td className="px-5 py-3">
                    <span className="font-semibold text-slate-800">{sub.planCode}</span>
                    <span className="ml-1.5 text-xs text-slate-400">v{sub.planVersion}</span>
                  </td>
                  <td className="px-5 py-3 text-slate-700">{formatUsd(sub.priceCents)}</td>
                  <td className="px-5 py-3"><StatusBadge status={sub.status} /></td>
                  <td className="px-5 py-3 text-slate-500">{formatDate(sub.currentPeriodEnd)}</td>
                  <td className="px-5 py-3 text-slate-500">{sub.failedPaymentAttempts}/3</td>
                  <td className="px-5 py-3 text-right space-x-2 whitespace-nowrap">
                    <button
                      onClick={() => viewAudit(sub)}
                      className="inline-flex items-center gap-1 rounded-md border border-slate-200 px-2.5 py-1 text-xs font-semibold text-slate-600 hover:bg-slate-50"
                    >
                      <History className="h-3.5 w-3.5" /> Audit
                    </button>
                    {!isAdmin && sub.status !== 'CANCELED' && (
                      <>
                        <button
                          onClick={() => upgradeSub(sub)}
                          className="inline-flex items-center gap-1 rounded-md bg-indigo-50 px-2.5 py-1 text-xs font-semibold text-indigo-700 hover:bg-indigo-100"
                        >
                          <ArrowUpRight className="h-3.5 w-3.5" /> Upgrade
                        </button>
                        <button
                          onClick={() => cancelSub(sub)}
                          className="inline-flex items-center gap-1 rounded-md bg-rose-50 px-2.5 py-1 text-xs font-semibold text-rose-700 hover:bg-rose-100"
                        >
                          Cancel
                        </button>
                      </>
                    )}
                  </td>
                </tr>
              ))}
              {subscriptions.length === 0 && (
                <tr>
                  <td colSpan={7} className="p-8 text-center text-slate-400">
                    No subscriptions found.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {auditModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4">
          <div className="card w-full max-w-2xl max-h-[80vh] overflow-y-auto p-6 space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold text-slate-900">{auditModal.title}</h3>
              <button onClick={() => setAuditModal(null)} className="text-slate-400 hover:text-slate-600">
                <X className="h-5 w-5" />
              </button>
            </div>
            <div className="divide-y divide-slate-100">
              {auditModal.logs.map((log) => (
                <div key={log.id} className="py-3 flex items-start justify-between gap-4 text-sm">
                  <div>
                    <div className="font-semibold text-slate-800">{log.action.replace(/_/g, ' ')}</div>
                    <div className="text-xs text-slate-500 mt-0.5">{log.reason}</div>
                    <div className="text-[11px] text-slate-400 mt-0.5">
                      {log.fromState || 'NEW'} → {log.toState} • actor: {log.triggeredBy}
                      {log.prorationCents > 0 ? ` • proration: ${formatUsd(log.prorationCents)}` : ''}
                    </div>
                  </div>
                  <span className="text-xs text-slate-400 shrink-0">{formatDateTime(log.createdAt)}</span>
                </div>
              ))}
              {auditModal.logs.length === 0 && (
                <div className="py-6 text-center text-sm text-slate-400">No audit entries yet.</div>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
