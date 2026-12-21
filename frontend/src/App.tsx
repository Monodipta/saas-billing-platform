import { useCallback, useEffect, useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import {
  Bell,
  Building2,
  CreditCard,
  FileText,
  Layers,
  LayoutDashboard,
  LogOut,
  Package,
  RefreshCw,
  Server,
} from 'lucide-react';
import { RootState, logout, setCredentials, setUser } from './app/store';
import { apiRequest } from './lib/api';
import {
  Invoice,
  NotificationLog,
  Payment,
  Plan,
  SagaInstance,
  Subscription,
  Tenant,
  UsageSummary,
  UserProfile,
  WebhookEvent,
} from './types';
import { LoginScreen } from './components/LoginScreen';
import { OverviewTab } from './components/OverviewTab';
import { PlansTab } from './components/PlansTab';
import { SubscriptionsTab } from './components/SubscriptionsTab';
import { InvoicesTab } from './components/InvoicesTab';
import { PaymentsTab } from './components/PaymentsTab';
import { NotificationsTab } from './components/NotificationsTab';
import { SystemTab } from './components/SystemTab';

type Tab = 'overview' | 'plans' | 'subscriptions' | 'invoices' | 'payments' | 'notifications' | 'system';

const NAV_ITEMS: { id: Tab; label: string; icon: React.ComponentType<{ className?: string }> }[] = [
  { id: 'overview', label: 'Overview', icon: LayoutDashboard },
  { id: 'plans', label: 'Plans & Pricing', icon: Package },
  { id: 'subscriptions', label: 'Tenants & Subs', icon: Building2 },
  { id: 'invoices', label: 'Invoices & Billing', icon: FileText },
  { id: 'payments', label: 'Payments', icon: CreditCard },
  { id: 'notifications', label: 'Notifications', icon: Bell },
  { id: 'system', label: 'System Health', icon: Server },
];

export function App() {
  const dispatch = useDispatch();
  const { token, user, refreshToken } = useSelector((state: RootState) => state.auth);
  const [activeTab, setActiveTab] = useState<Tab>('overview');
  const [loading, setLoading] = useState(false);
  const [toast, setToast] = useState<string | null>(null);

  const [plans, setPlans] = useState<Plan[]>([]);
  const [tenants, setTenants] = useState<Tenant[]>([]);
  const [subscriptions, setSubscriptions] = useState<Subscription[]>([]);
  const [usage, setUsage] = useState<UsageSummary | null>(null);
  const [invoices, setInvoices] = useState<Invoice[]>([]);
  const [sagas, setSagas] = useState<SagaInstance[]>([]);
  const [payments, setPayments] = useState<Payment[]>([]);
  const [webhooks, setWebhooks] = useState<WebhookEvent[]>([]);
  const [notifications, setNotifications] = useState<NotificationLog[]>([]);

  const isAdmin = user?.role === 'PLATFORM_ADMIN';

  const notify = useCallback((msg: string) => {
    setToast(msg);
    setTimeout(() => setToast(null), 4000);
  }, []);

  const loadData = useCallback(async (profile: UserProfile) => {
    setLoading(true);
    const admin = profile.role === 'PLATFORM_ADMIN';
    try {
      const [planRes, subRes, invRes, sagaRes, payRes, notifRes] = await Promise.allSettled([
        apiRequest<Plan[]>('/api/plans'),
        apiRequest<Subscription[]>(admin ? '/api/admin/subscriptions' : '/api/subscriptions'),
        apiRequest<Invoice[]>(admin ? '/api/invoices?all=true' : '/api/invoices'),
        apiRequest<SagaInstance[]>('/api/sagas'),
        apiRequest<Payment[]>(admin ? '/api/payments?all=true' : '/api/payments'),
        apiRequest<NotificationLog[]>(admin ? '/api/notifications?all=true' : '/api/notifications'),
      ]);

      if (planRes.status === 'fulfilled') setPlans(planRes.value);
      if (subRes.status === 'fulfilled') setSubscriptions(subRes.value);
      if (invRes.status === 'fulfilled') setInvoices(invRes.value);
      if (sagaRes.status === 'fulfilled') setSagas(sagaRes.value);
      if (payRes.status === 'fulfilled') setPayments(payRes.value);
      if (notifRes.status === 'fulfilled') setNotifications(notifRes.value);

      const usageTenant = admin ? 'tenant-acme' : profile.tenantId;
      const usageRes = await apiRequest<UsageSummary>(
        admin ? `/api/usage/current?tenantIdOverride=${usageTenant}` : '/api/usage/current',
      ).catch(() => null);
      setUsage(usageRes);

      if (admin) {
        const [tenantRes, whRes] = await Promise.allSettled([
          apiRequest<Tenant[]>('/api/admin/tenants'),
          apiRequest<WebhookEvent[]>('/api/payments/webhooks'),
        ]);
        if (tenantRes.status === 'fulfilled') setTenants(tenantRes.value);
        if (whRes.status === 'fulfilled') setWebhooks(whRes.value);
      } else {
        setTenants([]);
        setWebhooks([]);
      }
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (!token) return;
    apiRequest<UserProfile>('/api/auth/me')
      .then((profile) => {
        dispatch(setUser(profile));
        loadData(profile);
      })
      .catch(() => {
        dispatch(logout());
      });
  }, [token, dispatch, loadData]);

  async function handleLogout() {
    try {
      if (refreshToken) {
        await apiRequest('/api/auth/logout', {
          method: 'POST',
          body: JSON.stringify({ refreshToken }),
        });
      }
    } catch {
      // clear client session regardless
    }
    dispatch(logout());
  }

  if (!token) {
    return <LoginScreen onSuccess={(tokens) => dispatch(setCredentials(tokens))} />;
  }

  return (
    <div className="min-h-screen flex bg-slate-50">
      {/* Dark Sidebar */}
      <aside className="hidden md:flex w-64 flex-col bg-slate-950 text-slate-300 shrink-0">
        <div className="p-5 flex items-center gap-3 border-b border-white/10">
          <div className="h-9 w-9 rounded-xl bg-indigo-500 flex items-center justify-center shadow-lg shadow-indigo-500/30">
            <Layers className="h-5 w-5 text-white" />
          </div>
          <div>
            <div className="text-sm font-bold text-white tracking-tight">LedgerFlow</div>
            <div className="text-[11px] text-slate-400">SaaS Billing Engine</div>
          </div>
        </div>

        <nav className="flex-1 p-3 space-y-1">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            const active = activeTab === item.id;
            return (
              <button
                key={item.id}
                onClick={() => setActiveTab(item.id)}
                className={`w-full flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition ${
                  active
                    ? 'bg-indigo-600 text-white shadow-sm'
                    : 'text-slate-400 hover:bg-white/5 hover:text-white'
                }`}
              >
                <Icon className="h-4 w-4" />
                {item.label}
              </button>
            );
          })}
        </nav>

        <div className="p-4 border-t border-white/10 space-y-3">
          {user && (
            <div className="rounded-lg bg-white/5 p-3">
              <div className="text-xs font-bold text-white truncate">{user.email}</div>
              <div className="flex items-center justify-between mt-1">
                <span className="text-[10px] font-semibold uppercase tracking-wider text-indigo-300">
                  {user.role}
                </span>
                <span className="text-[10px] text-slate-400 truncate max-w-[90px]">{user.tenantId}</span>
              </div>
            </div>
          )}
          <button
            onClick={handleLogout}
            className="w-full flex items-center justify-center gap-2 rounded-lg border border-white/10 py-2 text-xs font-semibold text-slate-300 hover:bg-white/10 transition"
          >
            <LogOut className="h-3.5 w-3.5" /> Sign out
          </button>
        </div>
      </aside>

      {/* Main Content */}
      <div className="flex-1 flex flex-col min-w-0">
        <header className="h-16 bg-white border-b border-slate-200 px-6 flex items-center justify-between gap-4 sticky top-0 z-20">
          <div className="flex items-center gap-3">
            <h1 className="text-lg font-bold text-slate-900">
              {NAV_ITEMS.find((n) => n.id === activeTab)?.label}
            </h1>
            {user && (
              <span className="hidden sm:inline-flex rounded-full bg-indigo-50 px-2.5 py-0.5 text-xs font-semibold text-indigo-700">
                {isAdmin ? 'Platform Admin View' : `Tenant: ${user.tenantId}`}
              </span>
            )}
          </div>
          <div className="flex items-center gap-2">
            <button
              onClick={() => user && loadData(user)}
              disabled={loading}
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white hover:bg-slate-50 px-3 py-1.5 text-xs font-semibold text-slate-700 transition"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
              Refresh
            </button>
          </div>
        </header>

        {toast && (
          <div className="fixed bottom-5 right-5 z-50 rounded-xl bg-slate-900 text-white px-4 py-3 text-sm font-medium shadow-xl">
            {toast}
          </div>
        )}

        <main className="flex-1 p-6 max-w-7xl w-full mx-auto">
          {activeTab === 'overview' && (
            <OverviewTab
              subscriptions={subscriptions}
              invoices={invoices}
              sagas={sagas}
              usage={usage}
              notifications={notifications}
            />
          )}
          {activeTab === 'plans' && (
            <PlansTab plans={plans} isAdmin={isAdmin} onRefresh={() => user && loadData(user)} onNotify={notify} />
          )}
          {activeTab === 'subscriptions' && (
            <SubscriptionsTab
              tenants={tenants}
              subscriptions={subscriptions}
              plans={plans}
              isAdmin={isAdmin}
              onRefresh={() => user && loadData(user)}
              onNotify={notify}
            />
          )}
          {activeTab === 'invoices' && (
            <InvoicesTab
              invoices={invoices}
              sagas={sagas}
              subscriptions={subscriptions}
              onRefresh={() => user && loadData(user)}
              onNotify={notify}
            />
          )}
          {activeTab === 'payments' && (
            <PaymentsTab payments={payments} webhooks={webhooks} isAdmin={isAdmin} />
          )}
          {activeTab === 'notifications' && <NotificationsTab notifications={notifications} />}
          {activeTab === 'system' && <SystemTab />}
        </main>
      </div>
    </div>
  );
}
export default App;
