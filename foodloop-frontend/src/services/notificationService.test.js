import assert from 'node:assert/strict';
import test from 'node:test';
import { NOTIFICATION_ENDPOINTS } from '../constants/apiConfig.js';
import { ApiClientError } from '../utils/errorUtils.js';
import {
  getMyNotifications,
  getMyUnreadCount,
  markAllNotificationsAsRead,
  markNotificationAsRead,
} from './notificationService.js';

test('getMyNotifications sends read filter and pagination params and unwraps PagedResponse', async () => {
  const calls = [];
  const client = {
    async get(url, config) {
      calls.push({ url, params: config?.params });
      return {
        status: 200,
        data: {
          success: true,
          message: 'OK',
          data: {
            content: [
              {
                id: 'notif-1',
                type: 'PICKUP_SCHEDULED',
                title: 'Pickup Scheduled',
                message: 'An NGO scheduled a pickup.',
                read: false,
                createdAt: '2026-12-11T09:00:00',
              },
            ],
            page: 1,
            size: 20,
            totalElements: 21,
            totalPages: 2,
            first: false,
            last: true,
            empty: false,
          },
        },
      };
    },
  };

  const unreadPage = await getMyNotifications({ read: false, page: 1, size: 20 }, client);
  assert.equal(calls[0].url, NOTIFICATION_ENDPOINTS.MY);
  assert.deepEqual(calls[0].params, { page: 1, size: 20, read: false });
  assert.equal(unreadPage.content.length, 1);
  assert.equal(unreadPage.totalElements, 21);

  await getMyNotifications({ page: 0, size: 20 }, client);
  assert.deepEqual(calls[1].params, { page: 0, size: 20 });

  await assert.rejects(
    () => getMyNotifications({ page: -1, size: 20 }, client),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => getMyNotifications({ page: 0, size: 51 }, client),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
  await assert.rejects(
    () => getMyNotifications({ read: 'invalid' }, client),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
});

test('getMyUnreadCount, markNotificationAsRead, and markAllNotificationsAsRead follow backend contracts', async () => {
  const calls = [];
  const client = {
    async get(url) {
      calls.push({ method: 'GET', url });
      return { status: 200, data: { success: true, data: { unreadCount: 4 } } };
    },
    async patch(url) {
      calls.push({ method: 'PATCH', url });
      if (url === NOTIFICATION_ENDPOINTS.READ_ALL) {
        return { status: 200, data: { success: true, data: { updatedCount: 4 } } };
      }
      return {
        status: 200,
        data: {
          success: true,
          data: {
            id: 'notif-1',
            read: true,
            readAt: '2026-12-11T10:00:00',
          },
        },
      };
    },
  };

  const count = await getMyUnreadCount(client);
  assert.equal(count, 4);

  const single = await markNotificationAsRead('notif-1', client);
  assert.equal(single.id, 'notif-1');
  assert.equal(single.read, true);

  const markAll = await markAllNotificationsAsRead(client);
  assert.equal(markAll.updatedCount, 4);

  assert.deepEqual(calls, [
    { method: 'GET', url: NOTIFICATION_ENDPOINTS.UNREAD_COUNT },
    { method: 'PATCH', url: NOTIFICATION_ENDPOINTS.MARK_READ('notif-1') },
    { method: 'PATCH', url: NOTIFICATION_ENDPOINTS.READ_ALL },
  ]);

  await assert.rejects(
    () => markNotificationAsRead('   ', client),
    (err) => err instanceof ApiClientError && err.status === 400,
  );
});
