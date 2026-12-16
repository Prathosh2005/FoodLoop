import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertCircle,
  BarChart3,
  CalendarRange,
  RefreshCw,
  ShieldAlert,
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
import { ORGANISATION_TYPES } from '../../constants/apiConfig';
import { HERO_FOOD_RESCUE_MEDIA } from '../../constants/foodMedia';
import {
  getMyCategoryBreakdown,
  getMyImpactOverview,
  getMyTrends,
  shouldFetchAnalyticsOverview,
} from '../../services/analyticsService';
import {
  ANALYTICS_PRESET_RANGES,
  ANALYTICS_QUANTITY_SEMANTICS_NOTE,
  buildCategoryChartData,
  buildTrendChartData,
  createDefaultTrendRange,
  formatLocalIsoDate,
  validateTrendDateRange,
} from '../../utils/analyticsUtils';
import { getFoodCategoryLabel, getQuantityUnitLabel } from '../../utils/donationUtils';
import { normalizeApiError } from '../../utils/errorUtils';
import { AnalyticsSummaryCards } from '../provider/AnalyticsSummaryCards';
import { Badge, Button, Card, Input, LoadingIndicator } from '../ui';

export function NgoAnalyticsSection({
  verificationStatus,
  externalRefreshTick = 0,
}) {
  const isVerifiedNgo = shouldFetchAnalyticsOverview(verificationStatus);

  const [overview, setOverview] = useState(null);
  const [overviewLoading, setOverviewLoading] = useState(isVerifiedNgo);
  const [overviewError, setOverviewError] = useState('');

  const [breakdown, setBreakdown] = useState(null);
  const [breakdownLoading, setBreakdownLoading] = useState(isVerifiedNgo);
  const [breakdownError, setBreakdownError] = useState('');
  const [selectedCategoryUnit, setSelectedCategoryUnit] = useState('');

  const [draftRange, setDraftRange] = useState(() => createDefaultTrendRange(30));
  const [appliedRange, setAppliedRange] = useState(() => ({
    ...createDefaultTrendRange(30),
    refreshTick: 0,
  }));
  const [rangeErrors, setRangeErrors] = useState({});

  const [trendsResponse, setTrendsResponse] = useState(null);
  const [trendsLoading, setTrendsLoading] = useState(isVerifiedNgo);
  const [trendsError, setTrendsError] = useState('');
  const [selectedTrendUnit, setSelectedTrendUnit] = useState('');

  const mountedRef = useRef(true);
  const overviewSeqRef = useRef(0);
  const breakdownSeqRef = useRef(0);
  const trendsSeqRef = useRef(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      overviewSeqRef.current += 1;
      breakdownSeqRef.current += 1;
      trendsSeqRef.current += 1;
    };
  }, []);

  const loadOverviewAndBreakdown = useCallback(async () => {
    if (!isVerifiedNgo) {
      return;
    }

    const overviewSeq = ++overviewSeqRef.current;
    const breakdownSeq = ++breakdownSeqRef.current;
    setOverviewLoading(true);
    setOverviewError('');
    setBreakdownLoading(true);
    setBreakdownError('');

    const [overviewResult, breakdownResult] = await Promise.allSettled([
      getMyImpactOverview(),
      getMyCategoryBreakdown(),
    ]);

    if (mountedRef.current && overviewSeqRef.current === overviewSeq) {
      if (overviewResult.status === 'fulfilled') {
        setOverview(overviewResult.value);
      } else {
        setOverviewError(normalizeApiError(overviewResult.reason).message);
      }
      setOverviewLoading(false);
    }

    if (mountedRef.current && breakdownSeqRef.current === breakdownSeq) {
      if (breakdownResult.status === 'fulfilled') {
        setBreakdown(breakdownResult.value);
      } else {
        setBreakdownError(normalizeApiError(breakdownResult.reason).message);
      }
      setBreakdownLoading(false);
    }
  }, [isVerifiedNgo]);

  const loadTrends = useCallback(
    async (from, to) => {
      if (!isVerifiedNgo) {
        return;
      }

      const trendsSeq = ++trendsSeqRef.current;
      setTrendsLoading(true);
      setTrendsError('');

      try {
        const result = await getMyTrends({ from, to });
        if (mountedRef.current && trendsSeqRef.current === trendsSeq) {
          setTrendsResponse(result);
        }
      } catch (err) {
        if (mountedRef.current && trendsSeqRef.current === trendsSeq) {
          setTrendsError(normalizeApiError(err).message);
        }
      } finally {
        if (mountedRef.current && trendsSeqRef.current === trendsSeq) {
          setTrendsLoading(false);
        }
      }
    },
    [isVerifiedNgo],
  );

  useEffect(() => {
    if (!isVerifiedNgo) {
      overviewSeqRef.current += 1;
      breakdownSeqRef.current += 1;
      trendsSeqRef.current += 1;
      setOverview(null);
      setBreakdown(null);
      setTrendsResponse(null);
      setOverviewLoading(false);
      setBreakdownLoading(false);
      setTrendsLoading(false);
      setOverviewError('');
      setBreakdownError('');
      setTrendsError('');
      return;
    }

    loadOverviewAndBreakdown();
  }, [isVerifiedNgo, externalRefreshTick, loadOverviewAndBreakdown]);

  useEffect(() => {
    if (!isVerifiedNgo) {
      return;
    }
    loadTrends(appliedRange.from, appliedRange.to);
  }, [
    isVerifiedNgo,
    appliedRange.from,
    appliedRange.to,
    appliedRange.refreshTick,
    externalRefreshTick,
    loadTrends,
  ]);

  const handleApplyDateFilter = (event) => {
    event.preventDefault();
    const validation = validateTrendDateRange(draftRange);
    if (!validation.valid) {
      setRangeErrors(validation.fieldErrors);
      return;
    }
    setRangeErrors({});
    setAppliedRange((prev) => ({
      from: validation.normalizedFrom,
      to: validation.normalizedTo,
      refreshTick: prev.refreshTick + 1,
    }));
  };

  const handleSelectPreset = (days) => {
    const nextRange = createDefaultTrendRange(days);
    setDraftRange(nextRange);
    setRangeErrors({});
    setAppliedRange((prev) => ({
      from: nextRange.from,
      to: nextRange.to,
      refreshTick: prev.refreshTick + 1,
    }));
  };

  const categoryChart = useMemo(
    () => buildCategoryChartData(breakdown?.categories || [], selectedCategoryUnit),
    [breakdown, selectedCategoryUnit],
  );

  const trendChart = useMemo(
    () => buildTrendChartData(trendsResponse?.trends || [], selectedTrendUnit),
    [trendsResponse, selectedTrendUnit],
  );

  const todayIso = formatLocalIsoDate();

  if (!isVerifiedNgo) {
    return (
      <Card className="border-amber-200 bg-amber-50/70" padding="lg">
        <div className="flex items-start gap-3">
          <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0 text-amber-700" aria-hidden="true" />
          <div className="space-y-1">
            <h2 className="text-base font-semibold text-amber-950">
              NGO Impact Analytics Available After Verification
            </h2>
            <p className="text-sm leading-relaxed text-amber-900">
              Your NGO organisation currently has{' '}
              <strong>{verificationStatus || 'UNKNOWN'}</strong> status. Once verified, you can
              track verified food collections, food category breakdowns, and daily rescue trends.
            </p>
          </div>
        </div>
      </Card>
    );
  }

  const categories = breakdown?.categories || [];
  const trends = trendsResponse?.trends || [];

  return (
    <div className="space-y-6">
      <Card padding="md" className="flex flex-wrap items-center justify-between gap-4 border-brand-200/80">
        <div className="flex items-center gap-4">
          <img
            src={HERO_FOOD_RESCUE_MEDIA.src}
            alt={HERO_FOOD_RESCUE_MEDIA.alt}
            loading="lazy"
            decoding="async"
            className="hidden h-16 w-28 shrink-0 rounded-xl border border-surface-border object-cover object-center sm:block"
          />
          <div>
            <h2 className="text-lg font-bold text-slate-900">
              Organisation Verified Rescue Impact
            </h2>
            <p className="text-xs text-slate-600">
              Scoped exclusively to collections QR-verified by{' '}
              <strong className="text-slate-800">
                {overview?.organisationName || breakdown?.organisationName || 'your NGO'}
              </strong>
              .
            </p>
          </div>
        </div>

        <Button
          variant="outline"
          size="sm"
          onClick={() => {
            loadOverviewAndBreakdown();
            setAppliedRange((prev) => ({ ...prev, refreshTick: prev.refreshTick + 1 }));
          }}
          disabled={overviewLoading || breakdownLoading || trendsLoading}
        >
          <RefreshCw
            className={`h-3.5 w-3.5 ${
              overviewLoading || breakdownLoading || trendsLoading ? 'animate-spin' : ''
            }`}
            aria-hidden="true"
          />
          <span>Refresh Analytics</span>
        </Button>
      </Card>

      <AnalyticsSummaryCards
        verificationStatus={verificationStatus}
        organisationType={ORGANISATION_TYPES.NGO}
        overview={overview}
        isLoading={overviewLoading}
        error={overviewError}
        onRetry={loadOverviewAndBreakdown}
      />

      {/* Category Breakdown */}
      <Card padding="md" className="space-y-4">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <div className="flex items-center gap-2">
              <BarChart3 className="h-4 w-4 text-brand-700" aria-hidden="true" />
              <h3 className="text-base font-bold text-slate-900">
                Verified Rescue by Food Category
              </h3>
            </div>
            <p className="mt-0.5 text-xs text-slate-600">
              {ANALYTICS_QUANTITY_SEMANTICS_NOTE}
            </p>
          </div>

          {categoryChart.units.length > 1 && (
            <div className="flex flex-wrap items-center gap-1.5" role="group" aria-label="Select quantity unit for category chart">
              <span className="text-xs font-medium text-slate-500">Chart unit:</span>
              {categoryChart.units.map((unit) => (
                <Button
                  key={unit}
                  type="button"
                  size="sm"
                  variant={categoryChart.activeUnit === unit ? 'primary' : 'outline'}
                  onClick={() => setSelectedCategoryUnit(unit)}
                >
                  {getQuantityUnitLabel(unit)}
                </Button>
              ))}
            </div>
          )}
        </div>

        {breakdownLoading ? (
          <div className="flex justify-center py-10">
            <LoadingIndicator label="Loading category breakdown..." />
          </div>
        ) : breakdownError ? (
          <div
            role="alert"
            className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-900"
          >
            <div className="flex items-start gap-2">
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-700" aria-hidden="true" />
              <span>{breakdownError}</span>
            </div>
            <Button variant="secondary" size="sm" onClick={loadOverviewAndBreakdown}>
              Retry
            </Button>
          </div>
        ) : categories.length === 0 ? (
          <div className="rounded-xl border border-dashed border-surface-border bg-surface-warm/60 px-4 py-8 text-center">
            <p className="text-sm font-semibold text-slate-800">No verified collections recorded yet</p>
            <p className="mt-1 text-xs text-slate-600">
              Complete a QR collection verification on an in-progress pickup to populate category analytics.
            </p>
          </div>
        ) : (
          <div className="space-y-4">
            <div className="h-64 w-full" aria-label="Category breakdown bar chart">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart
                  data={categoryChart.data}
                  margin={{ top: 8, right: 16, left: 0, bottom: 8 }}
                >
                  <CartesianGrid strokeDasharray="3 3" stroke="#e4e2d8" />
                  <XAxis dataKey="categoryLabel" tick={{ fontSize: 12, fill: '#334155' }} />
                  <YAxis tick={{ fontSize: 12, fill: '#334155' }} />
                  <Tooltip
                    formatter={(value) => [
                      `${value} ${getQuantityUnitLabel(categoryChart.activeUnit)}`,
                      'Recorded Quantity',
                    ]}
                  />
                  <Bar
                    dataKey="recordedCollectedQuantity"
                    name={`Recorded Quantity (${getQuantityUnitLabel(categoryChart.activeUnit)})`}
                    fill="#1c533a"
                    radius={[6, 6, 0, 0]}
                  />
                </BarChart>
              </ResponsiveContainer>
            </div>

            <div className="overflow-x-auto rounded-xl border border-surface-border">
              <table className="min-w-full divide-y divide-surface-border text-left text-xs">
                <thead className="bg-surface-warm font-semibold uppercase tracking-wider text-slate-600">
                  <tr>
                    <th className="px-4 py-2.5">Food Category</th>
                    <th className="px-4 py-2.5">Verified Pickups</th>
                    <th className="px-4 py-2.5">Recorded Approved Quantity</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-surface-border bg-white text-slate-800">
                  {categories.map((row) => (
                    <tr key={`${row.foodCategory}-${row.quantityUnit}`}>
                      <td className="px-4 py-2.5 font-medium">
                        {getFoodCategoryLabel(row.foodCategory)}
                      </td>
                      <td className="px-4 py-2.5">{row.verifiedCollectionCount}</td>
                      <td className="px-4 py-2.5 font-semibold text-brand-800">
                        {row.recordedCollectedQuantity} {getQuantityUnitLabel(row.quantityUnit)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}
      </Card>

      {/* Daily Historical Trends */}
      <Card padding="md" className="space-y-4">
        <div className="flex flex-col gap-4 lg:flex-row lg:items-start lg:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <TrendingUp className="h-4 w-4 text-brand-700" aria-hidden="true" />
              <h3 className="text-base font-bold text-slate-900">
                Historical Verified Collection Trends
              </h3>
            </div>
            <p className="mt-0.5 text-xs text-slate-600">
              {trendsResponse?.from && trendsResponse?.to
                ? `Showing QR-verified collections from ${trendsResponse.from} to ${trendsResponse.to} (${trendsResponse.totalVerifiedCollections ?? 0} verified).`
                : 'Filter daily QR-verified collection trends up to 365 days.'}
            </p>
          </div>

          <div className="flex flex-wrap gap-1.5">
            {ANALYTICS_PRESET_RANGES.map((preset) => (
              <Button
                key={preset.days}
                type="button"
                variant="outline"
                size="sm"
                onClick={() => handleSelectPreset(preset.days)}
                disabled={trendsLoading}
              >
                {preset.label}
              </Button>
            ))}
          </div>
        </div>

        <form
          onSubmit={handleApplyDateFilter}
          noValidate
          className="grid gap-3 rounded-xl border border-surface-border bg-surface-warm/60 p-3.5 sm:grid-cols-[1fr_1fr_auto] sm:items-end"
        >
          <Input
            label="From Date"
            id="ngo-analytics-from"
            name="from"
            type="date"
            max={todayIso}
            value={draftRange.from}
            onChange={(e) => {
              setDraftRange((prev) => ({ ...prev, from: e.target.value }));
              if (rangeErrors.from) {
                setRangeErrors((prev) => ({ ...prev, from: undefined }));
              }
            }}
            error={rangeErrors.from}
            disabled={trendsLoading}
          />
          <Input
            label="To Date"
            id="ngo-analytics-to"
            name="to"
            type="date"
            max={todayIso}
            value={draftRange.to}
            onChange={(e) => {
              setDraftRange((prev) => ({ ...prev, to: e.target.value }));
              if (rangeErrors.to) {
                setRangeErrors((prev) => ({ ...prev, to: undefined }));
              }
            }}
            error={rangeErrors.to}
            disabled={trendsLoading}
          />
          <Button type="submit" variant="primary" size="sm" disabled={trendsLoading}>
            <CalendarRange className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Apply Range</span>
          </Button>
        </form>

        {trendChart.units.length > 1 && (
          <div className="flex flex-wrap items-center gap-1.5" role="group" aria-label="Select quantity unit for trend chart">
            <span className="text-xs font-medium text-slate-500">Chart unit:</span>
            {trendChart.units.map((unit) => (
              <Button
                key={unit}
                type="button"
                size="sm"
                variant={trendChart.activeUnit === unit ? 'primary' : 'outline'}
                onClick={() => setSelectedTrendUnit(unit)}
              >
                {getQuantityUnitLabel(unit)}
              </Button>
            ))}
          </div>
        )}

        {trendsLoading ? (
          <div className="flex justify-center py-10">
            <LoadingIndicator label="Loading collection trends..." />
          </div>
        ) : trendsError ? (
          <div
            role="alert"
            className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-900"
          >
            <div className="flex items-start gap-2">
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-700" aria-hidden="true" />
              <span>{trendsError}</span>
            </div>
            <Button
              variant="secondary"
              size="sm"
              onClick={() => loadTrends(appliedRange.from, appliedRange.to)}
            >
              Retry
            </Button>
          </div>
        ) : trends.length === 0 ? (
          <div className="rounded-xl border border-dashed border-surface-border bg-surface-warm/60 px-4 py-8 text-center">
            <p className="text-sm font-semibold text-slate-800">
              No verified collections in this date window
            </p>
            <p className="mt-1 text-xs text-slate-600">
              Try expanding the date range up to 365 days or completing a verified pickup.
            </p>
          </div>
        ) : (
          <div className="space-y-4">
            <div className="h-64 w-full" aria-label="Daily verified collection trends chart">
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart
                  data={trendChart.data}
                  margin={{ top: 8, right: 16, left: 0, bottom: 8 }}
                >
                  <CartesianGrid strokeDasharray="3 3" stroke="#e4e2d8" />
                  <XAxis dataKey="date" tick={{ fontSize: 12, fill: '#334155' }} />
                  <YAxis tick={{ fontSize: 12, fill: '#334155' }} />
                  <Tooltip
                    formatter={(value) => [
                      `${value} ${getQuantityUnitLabel(trendChart.activeUnit)}`,
                      'Recorded Quantity',
                    ]}
                  />
                  <Area
                    type="monotone"
                    dataKey="recordedCollectedQuantity"
                    name={`Recorded Quantity (${getQuantityUnitLabel(trendChart.activeUnit)})`}
                    stroke="#1c533a"
                    fill="#bbddc8"
                    strokeWidth={2}
                  />
                </AreaChart>
              </ResponsiveContainer>
            </div>

            <div className="overflow-x-auto rounded-xl border border-surface-border">
              <table className="min-w-full divide-y divide-surface-border text-left text-xs">
                <thead className="bg-surface-warm font-semibold uppercase tracking-wider text-slate-600">
                  <tr>
                    <th className="px-4 py-2.5">Date</th>
                    <th className="px-4 py-2.5">Verified Pickups</th>
                    <th className="px-4 py-2.5">Recorded Approved Quantity</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-surface-border bg-white text-slate-800">
                  {trends.map((point) => (
                    <tr key={`${point.date}-${point.quantityUnit}`}>
                      <td className="px-4 py-2.5 font-medium">{point.date}</td>
                      <td className="px-4 py-2.5">{point.verifiedCollectionCount}</td>
                      <td className="px-4 py-2.5 font-semibold text-brand-800">
                        {point.recordedCollectedQuantity} {getQuantityUnitLabel(point.quantityUnit)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}

        <div className="flex items-center justify-between border-t border-surface-border pt-3 text-[11px] text-slate-500">
          <span>Quantity semantics: {trendsResponse?.quantitySemantics || overview?.quantitySemantics || 'RECORDED_COLLECTED_QUANTITY'}</span>
          <Badge variant="neutral">Unit-Safe Aggregation</Badge>
        </div>
      </Card>
    </div>
  );
}
