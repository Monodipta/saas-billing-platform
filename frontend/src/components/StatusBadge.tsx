const STATUS_STYLES: Record<string, string> = {
  ACTIVE: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  PAID: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  SUCCEEDED: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  COMPLETED: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  SENT: 'bg-emerald-50 text-emerald-700 ring-emerald-600/20',
  TRIALING: 'bg-sky-50 text-sky-700 ring-sky-600/20',
  OPEN: 'bg-amber-50 text-amber-700 ring-amber-600/20',
  STARTED: 'bg-indigo-50 text-indigo-700 ring-indigo-600/20',
  INVOICE_CREATED: 'bg-indigo-50 text-indigo-700 ring-indigo-600/20',
  PAYMENT_REQUESTED: 'bg-violet-50 text-violet-700 ring-violet-600/20',
  PAST_DUE: 'bg-orange-50 text-orange-700 ring-orange-600/20',
  PAYMENT_FAILED: 'bg-rose-50 text-rose-700 ring-rose-600/20',
  FAILED: 'bg-rose-50 text-rose-700 ring-rose-600/20',
  FAILED_COMPENSATED: 'bg-rose-50 text-rose-700 ring-rose-600/20',
  CANCELED: 'bg-slate-100 text-slate-600 ring-slate-500/20',
  VOID: 'bg-slate-100 text-slate-600 ring-slate-500/20',
};

export function StatusBadge({ status }: { status: string }) {
  const style = STATUS_STYLES[status] || 'bg-slate-100 text-slate-700 ring-slate-500/20';
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-semibold ring-1 ring-inset ${style}`}
    >
      <span className="h-1.5 w-1.5 rounded-full bg-current opacity-80" />
      {status.replace(/_/g, ' ')}
    </span>
  );
}
