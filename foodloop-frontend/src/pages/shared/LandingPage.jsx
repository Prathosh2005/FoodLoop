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
import {
  COMMUNITY_REDISTRIBUTION_MEDIA,
  FEATURED_FOOD_CATEGORIES,
  FOOD_CATEGORY_MEDIA,
  HERO_FOOD_RESCUE_MEDIA,
} from '../../constants/foodMedia';
import { Badge, Button, Card } from '../../components/ui';
import { ROUTE_PATHS } from '../../constants/routes';

const WORKFLOW_STEPS = [
  {
    step: '01',
    title: 'List Surplus Food',
    description:
      'Verified providers publish available food batches with category, quantity and unit, preparation timestamp, pickup address, and food safety confirmation.',
    icon: PackageCheck,
    media: FOOD_CATEGORY_MEDIA.COOKED_MEALS,
  },
  {
    step: '02',
    title: 'NGO Discovery & Request',
    description:
      'Verified charitable NGOs browse active non-expired donations, request needed quantities, and receive provider approval or feedback.',
    icon: MapPin,
    media: FOOD_CATEGORY_MEDIA.VEGETABLES,
  },
  {
    step: '03',
    title: 'Coordinated Pickup',
    description:
      'NGOs schedule pickup windows, providers confirm availability, and both sides track pickup progress transparently through handover.',
    icon: Truck,
    media: COMMUNITY_REDISTRIBUTION_MEDIA,
  },
  {
    step: '04',
    title: 'QR-Verified Collection',
    description:
      'On-site collection uses a single-use QR verification token so every completed pickup is auditable and reflected in impact analytics.',
    icon: QrCode,
    media: FOOD_CATEGORY_MEDIA.PACKAGED_FOOD,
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
      <section className="border-b border-surface-border bg-white/95 backdrop-blur-sm">
        <div className="mx-auto grid max-w-7xl gap-10 px-4 py-14 sm:px-6 lg:grid-cols-12 lg:items-center lg:px-8 lg:py-20">
          <div className="space-y-6 lg:col-span-6">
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

          {/* Prominent Food Photography & Provider/NGO Quick Access */}
          <div className="space-y-4 lg:col-span-6">
            <div className="relative overflow-hidden rounded-3xl border border-surface-border bg-surface-sand shadow-elevated">
              <img
                src={HERO_FOOD_RESCUE_MEDIA.src}
                alt={HERO_FOOD_RESCUE_MEDIA.alt}
                decoding="async"
                className="aspect-[16/10] w-full object-cover object-center sm:aspect-[16/9]"
              />
              <div className="flex flex-wrap items-center justify-between gap-2 border-t border-surface-border bg-white/95 px-5 py-3 text-xs">
                <span className="font-semibold text-slate-900">
                  Fresh Vegetables, Fruits, Bread &amp; Donation Crates
                </span>
                <span className="rounded-full bg-brand-50 px-2.5 py-0.5 font-semibold text-brand-800">
                  Verified Rescue Network
                </span>
              </div>
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <Card className="border-brand-200 bg-brand-50/70" padding="md">
                <div className="flex items-start justify-between gap-3">
                  <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-brand-700 text-white">
                    <Building2 className="h-5 w-5" aria-hidden="true" />
                  </div>
                  <Badge variant="brand">Food Providers</Badge>
                </div>
                <h2 className="mt-3 text-lg font-bold text-slate-900">For Food Providers</h2>
                <p className="mt-1.5 text-xs leading-relaxed text-slate-600">
                  Publish surplus batches from kitchens, bakeries, or events, approve NGO requests,
                  and verify collections with one-time QR tokens.
                </p>
                <div className="mt-4 flex flex-wrap gap-2">
                  <Link to={ROUTE_PATHS.PROVIDER_DASHBOARD}>
                    <Button variant="primary" size="sm">
                      Provider Workspace
                      <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
                    </Button>
                  </Link>
                  <Link to={ROUTE_PATHS.REGISTER}>
                    <Button variant="secondary" size="sm">
                      Apply as Provider
                    </Button>
                  </Link>
                </div>
              </Card>

              <Card padding="md">
                <div className="flex items-start justify-between gap-3">
                  <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-brand-100 text-brand-800">
                    <HeartHandshake className="h-5 w-5" aria-hidden="true" />
                  </div>
                  <Badge variant="neutral">Charitable NGOs</Badge>
                </div>
                <h2 className="mt-3 text-lg font-bold text-slate-900">For Verified NGOs</h2>
                <p className="mt-1.5 text-xs leading-relaxed text-slate-600">
                  Discover available surplus donations, coordinate reliable pickup schedules, scan
                  QR verification tokens on arrival, and track collections.
                </p>
                <div className="mt-4 flex flex-wrap gap-2">
                  <Link to={ROUTE_PATHS.NGO_DASHBOARD}>
                    <Button variant="primary" size="sm">
                      NGO Workspace
                      <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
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
        </div>
      </section>

      {/* Food Categories Visual Showcase */}
      <section id="categories" className="mx-auto max-w-7xl px-4 py-14 sm:px-6 lg:px-8 lg:py-18">
        <div className="max-w-2xl space-y-2 rounded-2xl border border-surface-border/80 bg-white/90 px-5 py-4 shadow-card backdrop-blur-sm sm:px-6 sm:py-5">
          <p className="text-xs font-semibold uppercase tracking-wider text-brand-700">
            Surplus Food Categories
          </p>
          <h2 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
            From warm kitchen meals to farm harvest crates
          </h2>
          <p className="text-sm text-slate-600 sm:text-base">
            FoodLoop structures donations across clear food categories with safety confirmation,
            preparation times, and unit-accurate quantities.
          </p>
        </div>

        <div className="mt-8 grid gap-5 sm:grid-cols-2 lg:grid-cols-4">
          {FEATURED_FOOD_CATEGORIES.map((category) => (
            <Card
              key={category.key}
              padding="none"
              className="overflow-hidden transition-shadow hover:shadow-elevated"
            >
              <div className="aspect-[4/3] w-full overflow-hidden bg-surface-sand">
                <img
                  src={category.src}
                  alt={category.alt}
                  loading="lazy"
                  decoding="async"
                  className="h-full w-full object-cover object-center"
                />
              </div>
              <div className="space-y-1 p-4">
                <h3 className="text-base font-bold text-slate-900">{category.label}</h3>
                <p className="text-xs leading-relaxed text-slate-600">{category.subtitle}</p>
              </div>
            </Card>
          ))}
        </div>
      </section>

      {/* How It Works */}
      <section id="how-it-works" className="border-y border-surface-border bg-white/95 backdrop-blur-sm">
        <div className="mx-auto max-w-7xl px-4 py-16 sm:px-6 lg:px-8 lg:py-20">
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
                <Card key={item.step} padding="none" className="flex flex-col overflow-hidden">
                  <div className="aspect-[16/10] w-full overflow-hidden bg-surface-sand">
                    <img
                      src={item.media.src}
                      alt={item.media.alt}
                      loading="lazy"
                      decoding="async"
                      className="h-full w-full object-cover object-center"
                    />
                  </div>
                  <div className="flex flex-1 flex-col p-5">
                    <div className="flex items-center justify-between">
                      <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-brand-50 text-brand-700">
                        <Icon className="h-4 w-4" aria-hidden="true" />
                      </span>
                      <span className="text-xs font-bold tracking-widest text-brand-700/80">
                        STEP {item.step}
                      </span>
                    </div>
                    <h3 className="mt-3.5 text-lg font-semibold text-slate-900">{item.title}</h3>
                    <p className="mt-1.5 text-sm leading-relaxed text-slate-600">
                      {item.description}
                    </p>
                  </div>
                </Card>
              );
            })}
          </div>
        </div>
      </section>

      {/* Community Food Redistribution Split Section */}
      <section id="redistribution" className="mx-auto max-w-7xl px-4 py-16 sm:px-6 lg:px-8 lg:py-20">
        <Card padding="none" className="overflow-hidden shadow-elevated">
          <div className="grid items-center lg:grid-cols-12">
            <div className="lg:col-span-6">
              <img
                src={COMMUNITY_REDISTRIBUTION_MEDIA.src}
                alt={COMMUNITY_REDISTRIBUTION_MEDIA.alt}
                loading="lazy"
                decoding="async"
                className="aspect-[16/10] h-full w-full object-cover object-center lg:aspect-[4/3]"
              />
            </div>
            <div className="space-y-4 bg-white p-6 sm:p-10 lg:col-span-6">
              <Badge variant="brand">
                <HeartHandshake className="h-3.5 w-3.5" aria-hidden="true" />
                Community Food Redistribution
              </Badge>
              <h2 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-3xl">
                Helping food reach community tables instead of landfill
              </h2>
              <p className="text-sm leading-relaxed text-slate-600 sm:text-base">
                Coordinated pickup scheduling and live request tracking keep perishable groceries,
                baked goods, and prepared meals moving reliably between verified donor kitchens and
                local relief volunteers.
              </p>
              <div className="flex flex-wrap gap-3 pt-2">
                <Link to={ROUTE_PATHS.REGISTER}>
                  <Button variant="primary">
                    Partner With FoodLoop
                    <ArrowRight className="h-4 w-4" aria-hidden="true" />
                  </Button>
                </Link>
                <a href="/#benefits">
                  <Button variant="outline">Explore Platform Benefits</Button>
                </a>
              </div>
            </div>
          </div>
        </Card>
      </section>

      {/* Platform Benefits */}
      <section id="benefits" className="border-t border-surface-border bg-white/90 backdrop-blur-sm">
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
            <Card padding="lg" className="bg-surface-warm/95">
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

            <Card padding="lg" className="bg-surface-warm/95">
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
