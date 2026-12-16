import { Link } from 'react-router-dom';
import {
  ArrowRight,
  BarChart3,
  Building2,
  CheckCircle2,
  Clock,
  HeartHandshake,
  Leaf,
  MapPin,
  PackageCheck,
  QrCode,
  ShieldCheck,
  Truck,
} from 'lucide-react';
import { Badge, Button, Card } from '../../components/ui';
import { ROUTE_PATHS } from '../../constants/routes';

const WORKFLOW_STEPS = [
  {
    step: '01',
    title: 'List Surplus Food',
    description:
      'Verified providers publish available food batches with category, quantity and unit, preparation timestamp, pickup address, and food safety confirmation.',
    icon: PackageCheck,
  },
  {
    step: '02',
    title: 'NGO Discovery & Request',
    description:
      'Verified charitable NGOs browse active non-expired donations, request needed quantities, and receive provider approval or feedback.',
    icon: MapPin,
  },
  {
    step: '03',
    title: 'Coordinated Pickup',
    description:
      'NGOs schedule pickup windows, providers confirm availability, and both sides track pickup progress transparently through handover.',
    icon: Truck,
  },
  {
    step: '04',
    title: 'QR-Verified Collection',
    description:
      'On-site collection uses a single-use QR verification token so every completed pickup is auditable and reflected in impact analytics.',
    icon: QrCode,
  },
];

const PROVIDER_BENEFITS = [
  'Structured donation publishing with clear safety confirmation and collection deadlines.',
  'Full control over incoming NGO requests and partial quantity reservations.',
  'Scheduled pickup confirmation and single-use QR handover verification.',
  'Auditable collection records and unit-accurate impact reporting.',
];

const NGO_BENEFITS = [
  'Reliable access to surplus food listings from verified local food providers.',
  'Clear pickup windows, collection instructions, and status updates at every stage.',
  'In-app notifications when requests are approved or pickup schedules change.',
  'Verified rescue history grouped accurately by food category, unit, and date.',
];

const PLATFORM_PILLARS = [
  {
    label: 'Accountability',
    title: 'Verified Organisations',
    detail: 'Only verified providers and charitable NGOs participate in workflows.',
    icon: ShieldCheck,
  },
  {
    label: 'Handover Integrity',
    title: 'One-Time QR Proof',
    detail: 'Single-use cryptographic QR tokens confirm physical collection completion.',
    icon: QrCode,
  },
  {
    label: 'Transparency',
    title: 'Unit-Safe Analytics',
    detail: 'Impact metrics count only QR-verified collections without mixing incompatible units.',
    icon: BarChart3,
  },
];

export function LandingPage() {
  return (
    <div>
      {/* Hero Section */}
      <section className="border-b border-surface-border bg-white">
        <div className="mx-auto grid max-w-7xl gap-10 px-4 py-16 sm:px-6 lg:grid-cols-12 lg:items-center lg:px-8 lg:py-24">
          <div className="space-y-6 lg:col-span-7">
            <Badge variant="brand">
              <Leaf className="h-3.5 w-3.5" aria-hidden="true" />
              Structured Surplus Food Redistribution
            </Badge>

            <h1 className="text-3xl font-bold tracking-tight text-slate-900 sm:text-5xl sm:leading-tight">
              Turn surplus food into{' '}
              <span className="text-brand-700">verified community meals</span>
            </h1>

            <p className="max-w-2xl text-base leading-relaxed text-slate-600 sm:text-lg">
              FoodLoop connects restaurants, caterers, hotels, and food businesses with verified
              NGOs through accountable request approval, scheduled pickup coordination, and
              QR-verified handover tracking.
            </p>

            <div className="flex flex-wrap items-center gap-3.5 pt-1">
              <Link to={ROUTE_PATHS.REGISTER}>
                <Button variant="primary" size="lg">
                  Register Your Organisation
                  <ArrowRight className="h-4 w-4" aria-hidden="true" />
                </Button>
              </Link>
              <Link to={ROUTE_PATHS.LOGIN}>
                <Button variant="secondary" size="lg">
                  Sign In to Workspace
                </Button>
              </Link>
            </div>

            <div className="grid gap-3 pt-4 sm:grid-cols-3">
              {PLATFORM_PILLARS.map((pillar) => {
                const Icon = pillar.icon;
                return (
                  <div
                    key={pillar.title}
                    className="rounded-xl border border-surface-border bg-surface-warm p-3.5"
                  >
                    <div className="flex items-center gap-2 text-brand-700">
                      <Icon className="h-4 w-4 shrink-0" aria-hidden="true" />
                      <span className="text-[11px] font-semibold uppercase tracking-wider">
                        {pillar.label}
                      </span>
                    </div>
                    <p className="mt-1.5 text-sm font-semibold text-slate-900">{pillar.title}</p>
                    <p className="mt-0.5 text-xs leading-relaxed text-slate-600">{pillar.detail}</p>
                  </div>
                );
              })}
            </div>
          </div>

          {/* Provider & NGO Entry Point Cards */}
          <div className="grid gap-4 lg:col-span-5">
            <Card className="border-brand-200 bg-brand-50/40" padding="lg">
              <div className="flex items-start justify-between gap-4">
                <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-brand-700 text-white">
                  <Building2 className="h-5 w-5" aria-hidden="true" />
                </div>
                <Badge variant="brand">Food Providers</Badge>
              </div>
              <h2 className="mt-4 text-xl font-bold text-slate-900">For Food Providers</h2>
              <p className="mt-2 text-sm leading-relaxed text-slate-600">
                Publish surplus batches from kitchens, bakeries, or events, approve NGO requests,
                and verify collections with one-time QR tokens.
              </p>
              <div className="mt-5 flex flex-wrap gap-3">
                <Link to={ROUTE_PATHS.PROVIDER_DASHBOARD}>
                  <Button variant="primary" size="sm">
                    Provider Workspace
                    <ArrowRight className="h-4 w-4" aria-hidden="true" />
                  </Button>
                </Link>
                <Link to={ROUTE_PATHS.REGISTER}>
                  <Button variant="secondary" size="sm">
                    Apply as Provider
                  </Button>
                </Link>
              </div>
            </Card>

            <Card padding="lg">
              <div className="flex items-start justify-between gap-4">
                <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-brand-100 text-brand-800">
                  <HeartHandshake className="h-5 w-5" aria-hidden="true" />
                </div>
                <Badge variant="neutral">Charitable NGOs</Badge>
              </div>
              <h2 className="mt-4 text-xl font-bold text-slate-900">For Verified NGOs</h2>
              <p className="mt-2 text-sm leading-relaxed text-slate-600">
                Discover available surplus donations, coordinate reliable pickup schedules, scan QR
                verification tokens on arrival, and track verified collections.
              </p>
              <div className="mt-5 flex flex-wrap gap-3">
                <Link to={ROUTE_PATHS.NGO_DASHBOARD}>
                  <Button variant="primary" size="sm">
                    NGO Workspace
                    <ArrowRight className="h-4 w-4" aria-hidden="true" />
                  </Button>
                </Link>
                <Link to={ROUTE_PATHS.REGISTER}>
                  <Button variant="outline" size="sm">
                    Apply as NGO
                  </Button>
                </Link>
              </div>
            </Card>
          </div>
        </div>
      </section>

      {/* How It Works */}
      <section id="how-it-works" className="mx-auto max-w-7xl px-4 py-16 sm:px-6 lg:px-8 lg:py-20">
        <div className="max-w-2xl space-y-2">
          <p className="text-xs font-semibold uppercase tracking-wider text-brand-700">
            End-to-End Lifecycle
          </p>
          <h2 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
            How FoodLoop coordinates every rescue
          </h2>
          <p className="text-sm text-slate-600 sm:text-base">
            Every donation moves through explicit status checks, reservation locks, and collection
            verification so nothing is lost between listing and delivery.
          </p>
        </div>

        <div className="mt-10 grid gap-6 sm:grid-cols-2 lg:grid-cols-4">
          {WORKFLOW_STEPS.map((item) => {
            const Icon = item.icon;
            return (
              <Card key={item.step} className="flex flex-col justify-between" padding="md">
                <div>
                  <div className="flex items-center justify-between">
                    <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
                      <Icon className="h-5 w-5" aria-hidden="true" />
                    </span>
                    <span className="text-xs font-bold tracking-widest text-brand-700/70">
                      STEP {item.step}
                    </span>
                  </div>
                  <h3 className="mt-4 text-lg font-semibold text-slate-900">{item.title}</h3>
                  <p className="mt-2 text-sm leading-relaxed text-slate-600">{item.description}</p>
                </div>
              </Card>
            );
          })}
        </div>
      </section>

      {/* Platform Benefits */}
      <section id="benefits" className="border-t border-surface-border bg-white">
        <div className="mx-auto max-w-7xl px-4 py-16 sm:px-6 lg:px-8 lg:py-20">
          <div className="max-w-2xl space-y-2">
            <p className="text-xs font-semibold uppercase tracking-wider text-brand-700">
              Built for Reliability
            </p>
            <h2 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
              Designed for both donors and relief teams
            </h2>
          </div>

          <div className="mt-10 grid gap-6 lg:grid-cols-2">
            <Card padding="lg" className="bg-surface-warm">
              <div className="flex items-center gap-3">
                <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-brand-700 text-white">
                  <Building2 className="h-5 w-5" aria-hidden="true" />
                </span>
                <div>
                  <h3 className="text-lg font-bold text-slate-900">Provider Advantages</h3>
                  <p className="text-xs text-slate-500">Restaurants, caterers, grocers &amp; kitchens</p>
                </div>
              </div>
              <ul className="mt-6 space-y-3.5">
                {PROVIDER_BENEFITS.map((benefit) => (
                  <li key={benefit} className="flex items-start gap-3 text-sm text-slate-700">
                    <CheckCircle2
                      className="mt-0.5 h-4 w-4 shrink-0 text-brand-700"
                      aria-hidden="true"
                    />
                    <span>{benefit}</span>
                  </li>
                ))}
              </ul>
            </Card>

            <Card padding="lg" className="bg-surface-warm">
              <div className="flex items-center gap-3">
                <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-brand-700 text-white">
                  <Clock className="h-5 w-5" aria-hidden="true" />
                </span>
                <div>
                  <h3 className="text-lg font-bold text-slate-900">NGO Advantages</h3>
                  <p className="text-xs text-slate-500">Charities, shelters &amp; food banks</p>
                </div>
              </div>
              <ul className="mt-6 space-y-3.5">
                {NGO_BENEFITS.map((benefit) => (
                  <li key={benefit} className="flex items-start gap-3 text-sm text-slate-700">
                    <CheckCircle2
                      className="mt-0.5 h-4 w-4 shrink-0 text-brand-700"
                      aria-hidden="true"
                    />
                    <span>{benefit}</span>
                  </li>
                ))}
              </ul>
            </Card>
          </div>
        </div>
      </section>
    </div>
  );
}
