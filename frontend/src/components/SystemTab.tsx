import { ExternalLink, Server, Database, Radio, Compass } from 'lucide-react';

const LINKS = [
  {
    name: 'Eureka Discovery Dashboard',
    url: 'http://localhost:8761',
    desc: 'Live service registry showing all registered Java microservices & LoadBalancer targets.',
    icon: Compass,
    port: '8761',
  },
  {
    name: 'Kafka UI',
    url: 'http://localhost:8090',
    desc: 'Inspect usage-events, billing-events, and payment-events topics, partitions & consumer lag.',
    icon: Radio,
    port: '8090',
  },
  {
    name: 'RedisInsight',
    url: 'http://localhost:5540',
    desc: 'Explore hot usage counters, dedup keys, and JWT blacklist entries in real time.',
    icon: Database,
    port: '5540',
  },
  {
    name: 'API Gateway Health',
    url: '/actuator/health',
    desc: 'Spring Cloud Gateway readiness, Redis connectivity, and Actuator metadata.',
    icon: Server,
    port: '8080',
  },
];

export function SystemTab() {
  return (
    <div className="space-y-5">
      <div>
        <h2 className="text-lg font-bold text-slate-900">Infrastructure &amp; Observability</h2>
        <p className="text-sm text-slate-500">Quick links to local Docker Compose control planes.</p>
      </div>
      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        {LINKS.map((item) => {
          const Icon = item.icon;
          return (
            <a
              key={item.name}
              href={item.url}
              target="_blank"
              rel="noreferrer"
              className="card p-5 hover:border-indigo-300 hover:shadow-md transition flex items-start gap-4 group"
            >
              <div className="h-11 w-11 rounded-xl bg-slate-900 text-white flex items-center justify-center shrink-0">
                <Icon className="h-5 w-5" />
              </div>
              <div className="flex-1">
                <div className="flex items-center justify-between gap-2">
                  <span className="font-bold text-slate-900 group-hover:text-indigo-700 transition">
                    {item.name}
                  </span>
                  <ExternalLink className="h-4 w-4 text-slate-400 group-hover:text-indigo-600" />
                </div>
                <p className="text-xs text-slate-500 mt-1">{item.desc}</p>
                <span className="inline-block mt-3 rounded-md bg-slate-100 px-2 py-0.5 font-mono text-[11px] font-semibold text-slate-600">
                  Port :{item.port}
                </span>
              </div>
            </a>
          );
        })}
      </div>
    </div>
  );
}
