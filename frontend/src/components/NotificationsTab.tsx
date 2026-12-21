import { Bell, Mail, Terminal } from 'lucide-react';
import { NotificationLog } from '../types';
import { formatDateTime } from '../lib/api';
import { StatusBadge } from './StatusBadge';

export function NotificationsTab({ notifications }: { notifications: NotificationLog[] }) {
  return (
    <div className="card overflow-hidden">
      <div className="px-5 py-4 border-b border-slate-100 flex items-center gap-2">
        <Bell className="h-4 w-4 text-indigo-600" />
        <div>
          <h3 className="text-sm font-bold text-slate-900">Notification Log</h3>
          <p className="text-xs text-slate-500">
            Consumed from Kafka by Python/FastAPI service (idempotent by event_id)
          </p>
        </div>
      </div>
      <div className="divide-y divide-slate-100">
        {notifications.map((n) => (
          <div key={n.id} className="p-5 flex items-start gap-4 hover:bg-slate-50/70">
            <div className="h-9 w-9 rounded-lg bg-indigo-50 text-indigo-600 flex items-center justify-center shrink-0">
              {n.channel === 'EMAIL' ? <Mail className="h-4 w-4" /> : <Terminal className="h-4 w-4" />}
            </div>
            <div className="flex-1 min-w-0">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className="text-sm font-bold text-slate-900">{n.subject}</span>
                <StatusBadge status={n.status} />
              </div>
              <p className="text-sm text-slate-600 mt-1">{n.body}</p>
              <div className="flex flex-wrap items-center gap-3 mt-2 text-xs text-slate-400">
                <span>Tenant: {n.tenant_id}</span>
                <span>Event: {n.event_type}</span>
                <span>{formatDateTime(n.created_at)}</span>
              </div>
            </div>
          </div>
        ))}
        {notifications.length === 0 && (
          <div className="p-10 text-center text-sm text-slate-400">
            No notifications delivered yet.
          </div>
        )}
      </div>
    </div>
  );
}
