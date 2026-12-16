import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import {
  getSidebarItemsForWorkspace,
  resolveWorkspaceActiveTab,
} from '../components/layout/dashboardNavigationUtils.js';

const SRC_ROOT = path.resolve(import.meta.dirname, '..');

function walkFiles(dir) {
  const entries = fs.readdirSync(dir, { withFileTypes: true });
  const results = [];
  for (const entry of entries) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      results.push(...walkFiles(full));
    } else if (/\.(js|jsx)$/.test(entry.name)) {
      results.push(full);
    }
  }
  return results;
}

test('all dashboard modal components use shared accessible Modal and LoadingIndicator inherits current text color', () => {
  const modalFiles = [
    'components/provider/DonationDetailModal.jsx',
    'components/provider/DonationFormModal.jsx',
    'components/provider/IncomingRequestsModal.jsx',
    'components/provider/ProviderPickupDetailModal.jsx',
    'components/provider/ProviderQrModal.jsx',
    'components/ngo/NgoDonationDetailModal.jsx',
    'components/ngo/NgoRequestDetailModal.jsx',
    'components/ngo/SchedulePickupModal.jsx',
    'components/ngo/NgoPickupDetailModal.jsx',
    'components/ngo/NgoCollectionVerificationModal.jsx',
    'components/admin/AdminOrganisationDetailModal.jsx',
  ];

  for (const relPath of modalFiles) {
    const source = fs.readFileSync(path.join(SRC_ROOT, relPath), 'utf8');
    assert.match(source, /<Modal[\s\n]/, `${relPath} must use shared accessible Modal`);
  }

  const loadingIndicatorSource = fs.readFileSync(
    path.join(SRC_ROOT, 'components/ui/LoadingIndicator.jsx'),
    'utf8',
  );
  assert.match(loadingIndicatorSource, /text-current/);
  assert.equal(/\bLoader2[^>]*text-brand-700\b/.test(loadingIndicatorSource), false);
});

test('remainingQuantity is rendered directly from backend DTOs across Provider and NGO workflows without client subtraction', () => {
  const quantityComponents = [
    'components/provider/DonationListItem.jsx',
    'components/provider/DonationDetailModal.jsx',
    'components/provider/IncomingRequestsModal.jsx',
    'components/ngo/DiscoveryDonationCard.jsx',
    'components/ngo/NgoDonationDetailModal.jsx',
  ];

  for (const relPath of quantityComponents) {
    const source = fs.readFileSync(path.join(SRC_ROOT, relPath), 'utf8');
    assert.match(source, /remainingQuantity/, `${relPath} must integrate backend remainingQuantity`);
    assert.equal(
      /donation\.quantity\s*-/.test(source),
      false,
      `${relPath} must not calculate remainingQuantity independently`,
    );
  }
});

test('QR scanner dependencies load lazily and early-decode race + AdminDashboardPage nested state setter bugs remain fixed', () => {
  const qrVerifierSource = fs.readFileSync(
    path.join(SRC_ROOT, 'components/ngo/NgoCollectionVerificationModal.jsx'),
    'utf8',
  );
  const qrGeneratorSource = fs.readFileSync(
    path.join(SRC_ROOT, 'components/provider/ProviderQrModal.jsx'),
    'utf8',
  );
  const ngoDashboardSource = fs.readFileSync(
    path.join(SRC_ROOT, 'pages/ngo/NgoDashboardPage.jsx'),
    'utf8',
  );
  const adminDashboardSource = fs.readFileSync(
    path.join(SRC_ROOT, 'pages/admin/AdminDashboardPage.jsx'),
    'utf8',
  );

  assert.equal(
    /^import\s+.*@zxing\/browser/m.test(qrVerifierSource),
    false,
    'NgoCollectionVerificationModal must dynamically import @zxing/browser',
  );
  assert.match(qrVerifierSource, /import\(['"]@zxing\/browser['"]\)/);
  assert.match(qrVerifierSource, /isSubmittingRef\.current/);
  assert.match(
    qrVerifierSource,
    /if\s*\(cancelled \|\| !mountedRef\.current \|\| scanLockedRef\.current\)/,
  );

  assert.equal(
    /^import\s+.*@zxing\/browser/m.test(qrGeneratorSource),
    false,
    'ProviderQrModal must dynamically import @zxing/browser',
  );
  assert.match(qrGeneratorSource, /import\(['"]@zxing\/browser['"]\)/);

  assert.match(
    ngoDashboardSource,
    /lazy\(\(\) =>\s*\n?\s*import\(['"]\.\.\/\.\.\/components\/ngo\/NgoAnalyticsSection['"]\)/,
  );

  assert.equal(
    /setDraftFilters\(\([^)]*\)\s*=>\s*\{[\s\S]*setAppliedQuery/.test(adminDashboardSource),
    false,
  );
});

test('DashboardSidebar exposes live routes and active tab resolution across workspaces without Planned stubs or invalid Tailwind classes', () => {
  for (const workspace of ['provider', 'ngo', 'admin']) {
    const items = getSidebarItemsForWorkspace(workspace);
    assert.ok(items.length >= 2);
    assert.ok(
      items.some((item) => item.tab === 'notifications' && item.isNotifications),
      `${workspace} sidebar must expose Notifications link`,
    );
    assert.equal(
      items.some((item) => Boolean(item.upcoming)),
      false,
      `${workspace} sidebar must not leave implemented workflows marked Planned`,
    );
  }

  assert.equal(resolveWorkspaceActiveTab('provider', ''), 'donations');
  assert.equal(resolveWorkspaceActiveTab('provider', '?tab=notifications'), 'notifications');
  assert.equal(resolveWorkspaceActiveTab('ngo', '?tab=analytics'), 'analytics');
  assert.equal(resolveWorkspaceActiveTab('ngo', '?tab=unknown'), 'discover');
  assert.equal(resolveWorkspaceActiveTab('admin', '?tab=notifications'), 'notifications');

  const allSourceFiles = walkFiles(SRC_ROOT);
  for (const filePath of allSourceFiles) {
    if (filePath.endsWith('.test.js')) {
      continue;
    }
    const content = fs.readFileSync(filePath, 'utf8');
    assert.equal(
      /\b(ink-primary|ink-secondary|ink-muted|surface-muted|backdrop-blur-xs)\b/.test(content),
      false,
      `Undefined Tailwind token found in ${filePath}`,
    );
  }
});

test('global food-rescue background theme is locally bundled, non-interactive, and integrated across layouts', () => {
  const themeBgSource = fs.readFileSync(
    path.join(SRC_ROOT, 'components/layout/ThemeBackground.jsx'),
    'utf8',
  );
  assert.match(themeBgSource, /aria-hidden="true"/);
  assert.match(themeBgSource, /pointer-events-none/);
  assert.match(themeBgSource, /-z-10/);
  assert.match(themeBgSource, /fresh-harvest-ambient\.jpg/);
  assert.equal(/https?:\/\//.test(themeBgSource), false);

  const publicLayoutSource = fs.readFileSync(
    path.join(SRC_ROOT, 'layouts/PublicLayout.jsx'),
    'utf8',
  );
  assert.match(publicLayoutSource, /relative isolate/);
  assert.match(publicLayoutSource, /<ThemeBackground\b/);

  const dashboardLayoutSource = fs.readFileSync(
    path.join(SRC_ROOT, 'layouts/DashboardLayout.jsx'),
    'utf8',
  );
  assert.match(dashboardLayoutSource, /relative isolate/);
  assert.match(dashboardLayoutSource, /<ThemeBackground\b/);

  const landingSource = fs.readFileSync(
    path.join(SRC_ROOT, 'pages/shared/LandingPage.jsx'),
    'utf8',
  );
  assert.match(landingSource, /HERO_FOOD_RESCUE_MEDIA/);
  assert.match(landingSource, /FEATURED_FOOD_CATEGORIES/);
  assert.match(landingSource, /COMMUNITY_REDISTRIBUTION_MEDIA/);
  assert.equal(/https?:\/\//.test(landingSource), false);
});

test('image-led food category media assets exist locally, cover all categories cleanly, and integrate across dashboards', () => {
  const foodMediaSource = fs.readFileSync(
    path.join(SRC_ROOT, 'constants/foodMedia.js'),
    'utf8',
  );
  assert.equal(/https?:\/\//.test(foodMediaSource), false);

  for (const category of [
    'COOKED_MEALS',
    'BAKERY',
    'FRUITS',
    'VEGETABLES',
    'DAIRY',
    'PACKAGED_FOOD',
    'BEVERAGES',
    'OTHER',
  ]) {
    assert.match(
      foodMediaSource,
      new RegExp(`\\b${category}:`),
      `foodMedia.js must map category ${category}`,
    );
  }

  const assetImports = [...foodMediaSource.matchAll(/from\s+['"]\.\.\/assets\/([^'"]+)['"]/g)];
  assert.ok(assetImports.length >= 9, 'foodMedia.js must import local optimised food photography');
  for (const match of assetImports) {
    const assetPath = path.join(SRC_ROOT, 'assets', match[1]);
    assert.ok(fs.existsSync(assetPath), `Missing local asset file: ${assetPath}`);
  }

  const categoryPhotoSource = fs.readFileSync(
    path.join(SRC_ROOT, 'components/common/CategoryFoodPhoto.jsx'),
    'utf8',
  );
  assert.match(categoryPhotoSource, /Category Visual/);
  assert.match(categoryPhotoSource, /Sample/);

  for (const relPath of [
    'pages/auth/LoginPage.jsx',
    'pages/auth/RegisterPage.jsx',
    'components/provider/DonationListItem.jsx',
    'components/provider/DonationDetailModal.jsx',
    'pages/provider/ProviderDashboardPage.jsx',
    'components/ngo/DiscoveryDonationCard.jsx',
    'components/ngo/NgoDonationDetailModal.jsx',
    'components/ngo/NgoPickupsSection.jsx',
    'components/ngo/NgoAnalyticsSection.jsx',
    'pages/admin/AdminDashboardPage.jsx',
  ]) {
    const src = fs.readFileSync(path.join(SRC_ROOT, relPath), 'utf8');
    assert.match(
      src,
      /(CategoryFoodPhoto|FOOD_CATEGORY_MEDIA|HERO_FOOD_RESCUE_MEDIA|COMMUNITY_REDISTRIBUTION_MEDIA)/,
      `${relPath} must integrate local food-rescue imagery`,
    );
  }
});
