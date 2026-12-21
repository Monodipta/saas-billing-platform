import {
  Activity,
  DollarSign,
  FileCheck2,
  GitBranch,
  Layers,
  TrendingUp,
} from 'lucide-react';
import {
  Area,
  AreaChart,
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { Invoice, NotificationLog, SagaInstance, Subscription, UsageSummary } from '../types';
import { formatDateTime, formatNumber, formatUsd } from '../lib/api';
import { StatusBadge } from './StatusBadge';

interface OverviewTabProps {
  subscriptions: Subscription[];
  invoices: Invoice[];
  sagas: SagaInstance[];
  usage: UsageSummary | null;
  notifications: NotificationLog[];
}

export function OverviewTab({
  subscriptions,
  invoices,
  sagas,
  usage,
  notifications,
}: OverviewTabProps) {
  const activeSubs = subscriptions.filter((s) => s.status === 'ACTIVE' || s.status === 'TRIALING');
  const mrrCents = activeSubs.reduce((sum, s) => sum + (s.billingInterval === 'YEARLY' ? Math.round(s.priceCents / 12) : s.priceCents), 0);
  const paidTotalCents = invoices
    .filter((i) => i.status === 'PAID')
    .reduce((sum, i) => sum + i.totalAmountCents, 0);
  const completedSagas = sagas.filter((s) => s.status === 'COMPLETED').length;
  const compensatedSagas = sagas.filter((s) => s.status === 'FAILED_COMPENSATED').length;

  const revenueMap = new Map<string, number>();
  for (const inv of invoices) {
    const prev = revenueMap.get(inv.billingCycle) || 0;
    revenueMap.set(inv.billingCycle, prev + inv.totalAmountCents / 100);
  }
  const revenueData = Array.from(revenueMap.entries())
    .sort(([a], [b]) => a.localeCompare(b))
    .map(([cycle, amount]) => ({ cycle, amount: Number(amount.toFixed(2)) }));

  const fallbackRevenue = revenueData.length > 0 ? revenueData : [{ cycle: 'Current', amount: mrrCents / 100 }];

  const usageBars = [
    {
      name: 'API Calls (k)',
      used: Math.round((usage?.apiCalls || 0) / 1000),
      quota: Math.round((usage?.apiCallsQuota || 10000) / 1000),
    },
    {
      name: 'Storage (GB)',
      used: usage?.storageGb || 0,
      quota: usage?.storageQuotaGb || 10,
    },
    {
      name: 'Active Seats',
      used: usage?.activeSeats || 0,
      quota: usage?.seatsQuota || 5,
    },
  ];

  const kpis = [
    {
      label: 'Monthly Recurring Revenue',
      value: formatUsd(mrrCents),
      sub: `${activeSubs.length} billable subscription(s)`,
      icon: DollarSign,
      color: 'bg-indigo-50 text-indigo-600',
    },
    {
      label: 'Collected Invoice Revenue',
      value: formatUsd(paidTotalCents),
      sub: `${invoices.filter((i) => i.status === 'PAID').length} paid of ${invoices.length} total`,
      icon: FileCheck2,
      color: 'bg-emerald-50 text-emerald-600',
    },
    {
      label: 'Metered API Calls',
      value: formatNumber(usage?.apiCalls || 0),
      sub: `Quota: ${formatNumber(usage?.apiCallsQuota || 0)} (${usage?.billingCycle || '—'})`,
      icon: Activity,
      color: 'bg-sky-50 text-sky-600',
    },
    {
      label: 'Billing Sagas',
      value: `${completedSagas} OK`,
      sub: `${compensatedSagas} compensated rollback(s)`,
      icon: GitBranch,
      color: 'bg-violet-50 text-violet-600',
    },
  ];

  return (
    <div className="space-y-6">
      {/* KPI Grid */}
      <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
        {kpis.map((kpi) => {
          const Icon = kpi.icon;
          return (
            <div key={kpi.label} className="card p-5 flex items-start justify-between gap-4">
              <div>
                <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">{kpi.label}</p>
                <p className="text-2xl font-bold text-slate-900 mt-1.5 tracking-tight">{kpi.value}</p>
                <p className="text-xs text-slate-500 mt-1">{kpi.sub}</p>
              </div>
              <div className={`h-10 w-10 rounded-xl flex items-center justify-center shrink-0 ${kpi.color}`}>
                <Icon className="h-5 w-5" />
              </div>
            </div>
          );
        })}
      </div>

      {/* Charts */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
        <div className="card p-5 lg:col-span-2">
          <div className="flex items-center justify-between mb-4">
            <div>
              <h3 className="text-sm font-bold text-slate-900 flex items-center gap-2">
                <TrendingUp className="h-4 w-4 text-indigo-600" />
                Invoiced Revenue by Billing Cycle
              </h3>
              <p className="text-xs text-slate-500">Live aggregates from PostgreSQL invoice schema</p>
            </div>
          </div>
          <div className="h-64">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={fallbackRevenue}>
                <defs>
                  <linearGradient id="revGrad" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#6366f1" stopOpacity={0.25} />
                    <stop offset="95%" stopColor="#6366f1" stopOpacity={0.0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                <XAxis dataKey="cycle" tick={{ fontSize: 12, fill: '#64748b' }} />
                <YAxis tick={{ fontSize: 12, fill: '#64748b' }} tickFormatter={(v) => `$${v}`} />
                <Tooltip formatter={(value: number) => [`$${value.toFixed(2)}`, 'Revenue']} />
                <Area type="monotone" dataKey="amount" stroke="#4f46e5" strokeWidth={2.5} fill="url(#revGrad)" />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        </div>

        <div className="card p-5">
          <div className="mb-4">
            <h3 className="text-sm font-bold text-slate-900 flex items-center gap-2">
              <Layers className="h-4 w-4 text-sky-600" />
              Usage vs Plan Quota
            </h3>
            <p className="text-xs text-slate-500">Hot counters from Redis</p>
          </div>
          <div className="h-64">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={usageBars}>
                <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                <XAxis dataKey="name" tick={{ fontSize: 11, fill: '#64748b' }} />
                <YAxis tick={{ fontSize: 11, fill: '#64748b' }} />
                <Tooltip />
                <Bar dataKey="quota" name="Quota" fill="#cbd5e1" radius={[6, 6, 0, 0]} />
                <Bar dataKey="used" name="Used" fill="#0ea5e9" radius={[6, 6, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </div>
      </div>

      {/* Bottom Split: Sagas & Alerts */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
        <div className="card overflow-hidden">
          <div className="px-5 py-4 border-b border-slate-100 flex items-center justify-between">
            <h3 className="text-sm font-bold text-slate-900">Recent Billing Sagas</h3>
            <span className="text-xs text-slate-400">Orchestrated consistency log</span>
          </div>
          <div className="divide-y divide-slate-100">
            {sagas.slice(0, 5).map((saga) => (
              <div key={saga.id} className="px-5 py-3.5 flex items-center justify-between gap-3">
                <div className="min-w-0">
                  <div className="text-sm font-semibold text-slate-800 truncate">
                    {saga.tenantId} • {saga.billingCycle}
                  </div>
                  <div className="text-xs text-slate-500 truncate">
                    Step: {saga.currentStep}
                    {saga.failureReason ? ` — ${saga.failureReason}` : ''}
                  </div>
                </div>
                <StatusBadge status={saga.status} />
              </div>
            ))}
            {sagas.length === 0 && (
              <div className="p-6 text-center text-sm text-slate-400">No saga instances recorded yet.</div>
            )}
          </div>
        </div>

        <div className="card overflow-hidden">
          <div className="px-5 py-4 border-b border-slate-100 flex items-center justify-between">
            <h3 className="text-sm font-bold text-slate-900">Recent Notification Feed</h3>
            <span className="text-xs text-slate-400">Python / FastAPI consumer</span>
          </div>
          <div className="divide-y divide-slate-100">
            {notifications.slice(0, 5).map((n) => (
              <div key={n.id} className="px-5 py-3.5 flex items-start justify-between gap-3">
                <div className="min-w-0">
                  <div className="text-sm font-semibold text-slate-800 truncate">{n.subject}</div>
                  <div className="text-xs text-slate-500 truncate">
                    {n.tenant_id} • {formatDateTime(n.created_at)}
                  </div>
                </div>
                <span className="shrink-0 rounded-md bg-slate-100 px-2 py-0.5 text-[11px] font-semibold text-slate-600">
                  {n.channel}
                </span>
              </div>
            ))}
            {notifications.length === 0 && (
              <div className="p-6 text-center text-sm text-slate-400">No notifications yet.</div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
