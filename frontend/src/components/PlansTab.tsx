import { useState } from 'react';
import { Check, Plus, RefreshCw } from 'lucide-react';
import { Plan } from '../types';
import { apiRequest, formatNumber, formatUsd } from '../lib/api';

interface PlansTabProps {
  plans: Plan[];
  isAdmin: boolean;
  onRefresh: () => void;
  onNotify: (msg: string) => void;
}

export function PlansTab({ plans, isAdmin, onRefresh, onNotify }: PlansTabProps) {
  const [showModal, setShowModal] = useState(false);
  const [editing, setEditing] = useState<Plan | null>(null);
  const [code, setCode] = useState('');
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [priceUsd, setPriceUsd] = useState('49');
  const [includedApiCalls, setIncludedApiCalls] = useState('50000');
  const [apiOverageCents, setApiOverageCents] = useState('50');
  const [includedStorageGb, setIncludedStorageGb] = useState('50');
  const [storageOverageCents, setStorageOverageCents] = useState('100');
  const [includedSeats, setIncludedSeats] = useState('10');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  function openCreate() {
    setEditing(null);
    setCode('');
    setName('');
    setDescription('');
    setPriceUsd('49');
    setIncludedApiCalls('50000');
    setApiOverageCents('50');
    setIncludedStorageGb('50');
    setStorageOverageCents('100');
    setIncludedSeats('10');
    setError(null);
    setShowModal(true);
  }

  function openBumpVersion(plan: Plan) {
    setEditing(plan);
    setCode(plan.code);
    setName(plan.name);
    setDescription(plan.description || '');
    setPriceUsd(String(plan.priceCents / 100));
    setIncludedApiCalls(String(plan.includedApiCalls));
    setApiOverageCents(String(plan.apiCallOverageCentsPer1k));
    setIncludedStorageGb(String(plan.includedStorageGb));
    setStorageOverageCents(String(plan.storageOverageCentsPerGb));
    setIncludedSeats(String(plan.includedSeats));
    setError(null);
    setShowModal(true);
  }

  async function save(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const payload = {
        code,
        name,
        description,
        priceCents: Math.round(Number(priceUsd) * 100),
        billingInterval: 'MONTHLY',
        includedApiCalls: Number(includedApiCalls),
        apiCallOverageCentsPer1k: Number(apiOverageCents),
        includedStorageGb: Number(includedStorageGb),
        storageOverageCentsPerGb: Number(storageOverageCents),
        includedSeats: Number(includedSeats),
      };
      if (editing) {
        await apiRequest(`/api/admin/plans/${editing.id}`, {
          method: 'PUT',
          body: JSON.stringify(payload),
        });
        onNotify(`Created immutable version v${editing.currentVersion + 1} for ${editing.code}.`);
      } else {
        await apiRequest('/api/admin/plans', {
          method: 'POST',
          body: JSON.stringify(payload),
        });
        onNotify(`Created plan ${code.toUpperCase()} v1.`);
      }
      setShowModal(false);
      onRefresh();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed saving plan');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-slate-900">Plan Catalog</h2>
          <p className="text-sm text-slate-500">
            Immutable versioning: updating a plan creates a new version without changing active subscribers.
          </p>
        </div>
        {isAdmin && (
          <button
            onClick={openCreate}
            className="inline-flex items-center gap-2 rounded-lg bg-indigo-600 hover:bg-indigo-700 text-white px-4 py-2 text-sm font-semibold transition"
          >
            <Plus className="h-4 w-4" />
            New Plan
          </button>
        )}
      </div>

      <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
        {plans.map((plan) => (
          <div
            key={plan.id}
            className={`card p-6 flex flex-col justify-between ${
              plan.code === 'PRO' ? 'ring-2 ring-indigo-500/80' : ''
            }`}
          >
            <div>
              <div className="flex items-center justify-between gap-2">
                <span className="text-xs font-bold uppercase tracking-wider text-indigo-600">{plan.code}</span>
                <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-600">
                  v{plan.currentVersion}
                </span>
              </div>
              <h3 className="text-xl font-bold text-slate-900 mt-2">{plan.name}</h3>
              <p className="text-sm text-slate-500 mt-1 min-h-[40px]">{plan.description}</p>

              <div className="mt-5 flex items-baseline gap-1">
                <span className="text-3xl font-extrabold tracking-tight text-slate-900">
                  {formatUsd(plan.priceCents)}
                </span>
                <span className="text-sm text-slate-500">/ {plan.billingInterval.toLowerCase()}</span>
              </div>

              <ul className="mt-6 space-y-2.5 text-sm text-slate-600">
                <li className="flex items-center gap-2">
                  <Check className="h-4 w-4 text-emerald-500 shrink-0" />
                  {formatNumber(plan.includedApiCalls)} API calls included
                </li>
                <li className="flex items-center gap-2">
                  <Check className="h-4 w-4 text-emerald-500 shrink-0" />
                  {formatUsd(plan.apiCallOverageCentsPer1k)} per extra 1k calls
                </li>
                <li className="flex items-center gap-2">
                  <Check className="h-4 w-4 text-emerald-500 shrink-0" />
                  {plan.includedStorageGb} GB storage ({formatUsd(plan.storageOverageCentsPerGb)}/GB overage)
                </li>
                <li className="flex items-center gap-2">
                  <Check className="h-4 w-4 text-emerald-500 shrink-0" />
                  Up to {plan.includedSeats} seats
                </li>
              </ul>
            </div>

            {isAdmin && (
              <button
                onClick={() => openBumpVersion(plan)}
                className="mt-6 w-full inline-flex items-center justify-center gap-2 rounded-lg border border-slate-200 hover:bg-slate-50 px-3 py-2 text-xs font-semibold text-slate-700 transition"
              >
                <RefreshCw className="h-3.5 w-3.5" />
                Publish New Version (v{plan.currentVersion + 1})
              </button>
            )}
          </div>
        ))}
      </div>

      {showModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4">
          <div className="card w-full max-w-lg p-6 space-y-4">
            <h3 className="text-lg font-bold text-slate-900">
              {editing ? `Publish ${editing.code} v${editing.currentVersion + 1}` : 'Create New Plan'}
            </h3>
            {error && <div className="rounded-lg bg-rose-50 text-rose-700 text-sm p-3">{error}</div>}
            <form onSubmit={save} className="grid grid-cols-2 gap-3">
              {!editing && (
                <div>
                  <label className="text-xs font-semibold text-slate-600">Code</label>
                  <input required value={code} onChange={(e) => setCode(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" placeholder="SCALE" />
                </div>
              )}
              <div className={editing ? 'col-span-2' : ''}>
                <label className="text-xs font-semibold text-slate-600">Name</label>
                <input required value={name} onChange={(e) => setName(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" />
              </div>
              <div className="col-span-2">
                <label className="text-xs font-semibold text-slate-600">Description</label>
                <input value={description} onChange={(e) => setDescription(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" />
              </div>
              <div>
                <label className="text-xs font-semibold text-slate-600">Monthly Price (USD)</label>
                <input type="number" step="0.01" required value={priceUsd} onChange={(e) => setPriceUsd(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" />
              </div>
              <div>
                <label className="text-xs font-semibold text-slate-600">Included Seats</label>
                <input type="number" required value={includedSeats} onChange={(e) => setIncludedSeats(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" />
              </div>
              <div>
                <label className="text-xs font-semibold text-slate-600">Included API Calls</label>
                <input type="number" required value={includedApiCalls} onChange={(e) => setIncludedApiCalls(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" />
              </div>
              <div>
                <label className="text-xs font-semibold text-slate-600">API Overage (cents/1k)</label>
                <input type="number" required value={apiOverageCents} onChange={(e) => setApiOverageCents(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" />
              </div>
              <div>
                <label className="text-xs font-semibold text-slate-600">Included Storage (GB)</label>
                <input type="number" required value={includedStorageGb} onChange={(e) => setIncludedStorageGb(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" />
              </div>
              <div>
                <label className="text-xs font-semibold text-slate-600">Storage Overage (cents/GB)</label>
                <input type="number" required value={storageOverageCents} onChange={(e) => setStorageOverageCents(e.target.value)} className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" />
              </div>
              <div className="col-span-2 flex justify-end gap-2 pt-2">
                <button type="button" onClick={() => setShowModal(false)} className="rounded-lg border border-slate-200 px-4 py-2 text-sm font-semibold text-slate-700">
                  Cancel
                </button>
                <button type="submit" disabled={busy} className="rounded-lg bg-indigo-600 hover:bg-indigo-700 text-white px-4 py-2 text-sm font-semibold">
                  {busy ? 'Saving...' : editing ? 'Publish Version' : 'Create Plan'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
