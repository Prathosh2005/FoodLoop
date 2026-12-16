import assert from 'node:assert/strict';
import test from 'node:test';
import {
  NOTIFICATION_ENTITY_TYPES,
  NOTIFICATION_TYPES,
  ORGANISATION_TYPES,
} from '../constants/apiConfig.js';
import {
  NOTIFICATION_READ_FILTER_VALUES,
  applyMarkAllReadToPage,
  applyNotificationReadUpdate,
  formatUnreadBadgeCount,
  getNotificationTypeMeta,
  getNotificationWorkspaceTab,
  resolveNotificationReadParam,
} from './notificationUtils.js';

test('notification unread badge, read filters, and optimistic page updates work consistently', () => {
  assert.equal(formatUnreadBadgeCount(0), '');
  assert.equal(formatUnreadBadgeCount(-1), '');
  assert.equal(formatUnreadBadgeCount(7), '7');
  assert.equal(formatUnreadBadgeCount(99), '99');
  assert.equal(formatUnreadBadgeCount(120), '99+');

  assert.equal(resolveNotificationReadParam(NOTIFICATION_READ_FILTER_VALUES.ALL), undefined);
  assert.equal(resolveNotificationReadParam(NOTIFICATION_READ_FILTER_VALUES.UNREAD), false);
  assert.equal(resolveNotificationReadParam(NOTIFICATION_READ_FILTER_VALUES.READ), true);

  const initialPage = {
    content: [
      { id: 'n1', read: false, readAt: null },
      { id: 'n2', read: true, readAt: '2026-12-10T10:00:00' },
    ],
    totalElements: 2,
  };

  const singleUpdated = applyNotificationReadUpdate(initialPage, {
    id: 'n1',
    read: true,
    readAt: '2026-12-11T10:00:00',
  });
  assert.equal(singleUpdated.content[0].read, true);
  assert.equal(singleUpdated.content[0].readAt, '2026-12-11T10:00:00');
  assert.equal(initialPage.content[0].read, false); // non-mutating

  const allUpdated = applyMarkAllReadToPage(initialPage, '2026-12-11T11:00:00');
  assert.equal(allUpdated.content[0].read, true);
  assert.equal(allUpdated.content[0].readAt, '2026-12-11T11:00:00');
  assert.equal(allUpdated.content[1].readAt, '2026-12-10T10:00:00');
});

test('getNotificationTypeMeta and getNotificationWorkspaceTab map every notification domain cleanly', () => {
  for (const type of Object.values(NOTIFICATION_TYPES)) {
    const meta = getNotificationTypeMeta(type);
    assert.ok(meta.label);
    assert.ok(meta.variant);
  }

  assert.deepEqual(
    getNotificationWorkspaceTab(
      { relatedEntityType: NOTIFICATION_ENTITY_TYPES.PICKUP },
      ORGANISATION_TYPES.PROVIDER,
    ),
    { tab: 'pickups', label: 'View Incoming Pickups' },
  );
  assert.deepEqual(
    getNotificationWorkspaceTab(
      { relatedEntityType: NOTIFICATION_ENTITY_TYPES.DONATION_REQUEST },
      ORGANISATION_TYPES.NGO,
    ),
    { tab: 'requests', label: 'View My Requests' },
  );
  assert.equal(
    getNotificationWorkspaceTab(
      { relatedEntityType: NOTIFICATION_ENTITY_TYPES.ORGANISATION },
      null,
    ),
    null,
  );
});
