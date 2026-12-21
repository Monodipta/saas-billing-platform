import { useState } from 'react';
import { Layers, ShieldCheck, ArrowRight, Building2 } from 'lucide-react';
import { apiRequest } from '../lib/api';

interface LoginScreenProps {
  onSuccess: (tokens: { accessToken: string; refreshToken: string }) => void;
}

export function LoginScreen({ onSuccess }: LoginScreenProps) {
  const [mode, setMode] = useState<'login' | 'register'>('login');
  const [email, setEmail] = useState('admin@ledgerflow.io');
  const [password, setPassword] = useState('Admin@1234');
  const [username, setUsername] = useState('');
  const [tenantId, setTenantId] = useState('tenant-acme');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setLoading(true);
    setError(null);
    setNotice(null);
    try {
      if (mode === 'login') {
        const res = await apiRequest<{ accessToken: string; refreshToken: string }>('/api/auth/login', {
          method: 'POST',
          body: JSON.stringify({ email, password }),
        });
        onSuccess(res);
      } else {
        await apiRequest<string>('/api/auth/register', {
          method: 'POST',
          body: JSON.stringify({
            username,
            email,
            password,
            tenantId,
            role: 'TENANT_ADMIN',
          }),
        });
        setNotice('Account created! You can now sign in.');
        setMode('login');
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Authentication failed');
    } finally {
      setLoading(false);
    }
  }

  async function quickDemoLogin(demoEmail: string, demoPassword: string) {
    setEmail(demoEmail);
    setPassword(demoPassword);
    setLoading(true);
    setError(null);
    try {
      const res = await apiRequest<{ accessToken: string; refreshToken: string }>('/api/auth/login', {
        method: 'POST',
        body: JSON.stringify({ email: demoEmail, password: demoPassword }),
      });
      onSuccess(res);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Demo login failed');
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="min-h-screen grid lg:grid-cols-2 bg-slate-950">
      {/* Left Brand Panel */}
      <div className="hidden lg:flex flex-col justify-between p-12 bg-gradient-to-br from-slate-950 via-indigo-950 to-slate-900 text-white relative overflow-hidden">
        <div className="absolute -top-24 -right-24 w-96 h-96 bg-indigo-500/20 rounded-full blur-3xl" />
        <div className="absolute -bottom-24 -left-24 w-96 h-96 bg-sky-500/10 rounded-full blur-3xl" />

        <div className="relative flex items-center gap-3">
          <div className="h-10 w-10 rounded-xl bg-indigo-500 flex items-center justify-center shadow-lg shadow-indigo-500/30">
            <Layers className="h-5 w-5 text-white" />
          </div>
          <div>
            <div className="text-lg font-bold tracking-tight">LedgerFlow</div>
            <div className="text-xs text-slate-400">Multi-Tenant SaaS Billing Engine</div>
          </div>
        </div>

        <div className="relative space-y-6 max-w-md">
          <h1 className="text-4xl font-extrabold leading-tight tracking-tight">
            Production-grade billing, usage metering &amp; Saga consistency.
          </h1>
          <p className="text-slate-300 text-base leading-relaxed">
            Built with Spring Cloud Gateway, Netflix Eureka, LoadBalancer, Kafka, Redis,
            PostgreSQL schema isolation, OpenPDF invoicing, FastAPI notifications, and React 19.
          </p>
          <div className="grid grid-cols-2 gap-3 pt-2">
            {[
              ['Zero Double Charges', 'Idempotent webhooks & jobs'],
              ['Saga Orchestration', 'Auto compensation on failure'],
              ['Multi-Tenant RBAC', 'Query-level tenant isolation'],
              ['Event Streaming', 'Kafka + Redis atomic metering'],
            ].map(([title, sub]) => (
              <div key={title} className="rounded-xl bg-white/5 border border-white/10 p-3.5">
                <div className="text-sm font-semibold text-white">{title}</div>
                <div className="text-xs text-slate-400 mt-0.5">{sub}</div>
              </div>
            ))}
          </div>
        </div>

        <div className="relative text-xs text-slate-500">
          Monorepo Architecture • Java 21 • Spring Boot 3.3 • Python FastAPI • React 19
        </div>
      </div>

      {/* Right Auth Form Panel */}
      <div className="flex items-center justify-center p-6 sm:p-12 bg-slate-50">
        <div className="w-full max-w-md space-y-6">
          <div className="lg:hidden flex items-center gap-2.5 mb-2">
            <div className="h-9 w-9 rounded-lg bg-indigo-600 flex items-center justify-center">
              <Layers className="h-5 w-5 text-white" />
            </div>
            <span className="text-lg font-bold">LedgerFlow</span>
          </div>

          <div>
            <h2 className="text-2xl font-bold tracking-tight text-slate-900">
              {mode === 'login' ? 'Sign in to console' : 'Create tenant account'}
            </h2>
            <p className="text-sm text-slate-500 mt-1">
              {mode === 'login'
                ? 'Access billing operations, usage telemetry, invoices, and live Sagas.'
                : 'Register a new tenant admin account.'}
            </p>
          </div>

          <div className="card p-6 sm:p-8 space-y-5">
            {error && (
              <div className="rounded-lg bg-rose-50 border border-rose-200 px-3.5 py-2.5 text-sm text-rose-700">
                {error}
              </div>
            )}
            {notice && (
              <div className="rounded-lg bg-emerald-50 border border-emerald-200 px-3.5 py-2.5 text-sm text-emerald-700">
                {notice}
              </div>
            )}

            <form onSubmit={submit} className="space-y-4">
              {mode === 'register' && (
                <>
                  <div>
                    <label className="block text-xs font-semibold text-slate-700 mb-1.5">Username</label>
                    <input
                      required
                      value={username}
                      onChange={(e) => setUsername(e.target.value)}
                      placeholder="jane.doe"
                      className="w-full rounded-lg border border-slate-300 px-3.5 py-2.5 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-semibold text-slate-700 mb-1.5">Tenant ID</label>
                    <input
                      required
                      value={tenantId}
                      onChange={(e) => setTenantId(e.target.value)}
                      placeholder="tenant-yourcompany"
                      className="w-full rounded-lg border border-slate-300 px-3.5 py-2.5 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                    />
                  </div>
                </>
              )}

              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1.5">Email address</label>
                <input
                  type="email"
                  required
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  className="w-full rounded-lg border border-slate-300 px-3.5 py-2.5 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1.5">Password</label>
                <input
                  type="password"
                  required
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  className="w-full rounded-lg border border-slate-300 px-3.5 py-2.5 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-500/20"
                />
              </div>

              <button
                type="submit"
                disabled={loading}
                className="w-full flex items-center justify-center gap-2 rounded-lg bg-indigo-600 hover:bg-indigo-700 text-white font-semibold py-2.5 px-4 text-sm transition disabled:opacity-60"
              >
                {loading ? 'Authenticating...' : mode === 'login' ? 'Sign in' : 'Create account'}
                <ArrowRight className="h-4 w-4" />
              </button>
            </form>

            <div className="text-center text-xs text-slate-500">
              {mode === 'login' ? (
                <>
                  New here?{' '}
                  <button
                    type="button"
                    onClick={() => setMode('register')}
                    className="font-semibold text-indigo-600 hover:text-indigo-700"
                  >
                    Create tenant account
                  </button>
                </>
              ) : (
                <>
                  Already have an account?{' '}
                  <button
                    type="button"
                    onClick={() => setMode('login')}
                    className="font-semibold text-indigo-600 hover:text-indigo-700"
                  >
                    Sign in
                  </button>
                </>
              )}
            </div>
          </div>

          {mode === 'login' && (
            <div className="space-y-2.5">
              <div className="text-xs font-semibold uppercase tracking-wider text-slate-400 text-center">
                One-Click Demo Access (Seeded Accounts)
              </div>
              <div className="grid grid-cols-2 gap-3">
                <button
                  type="button"
                  disabled={loading}
                  onClick={() => quickDemoLogin('admin@ledgerflow.io', 'Admin@1234')}
                  className="card p-3 flex items-center gap-2.5 hover:border-indigo-300 hover:bg-indigo-50/40 transition text-left"
                >
                  <ShieldCheck className="h-5 w-5 text-indigo-600 shrink-0" />
                  <div>
                    <div className="text-xs font-bold text-slate-900">Platform Admin</div>
                    <div className="text-[11px] text-slate-500">Full platform access</div>
                  </div>
                </button>
                <button
                  type="button"
                  disabled={loading}
                  onClick={() => quickDemoLogin('billing@acme.io', 'Tenant@1234')}
                  className="card p-3 flex items-center gap-2.5 hover:border-sky-300 hover:bg-sky-50/40 transition text-left"
                >
                  <Building2 className="h-5 w-5 text-sky-600 shrink-0" />
                  <div>
                    <div className="text-xs font-bold text-slate-900">Acme Tenant</div>
                    <div className="text-[11px] text-slate-500">Scoped tenant view</div>
                  </div>
                </button>
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
