import assert from 'node:assert/strict';
import test from 'node:test';
import {
  createModalCoordinator,
  getCycleFocusTarget,
  shouldCloseModalOnEscape,
} from './modalUtils.js';

test('shouldCloseModalOnEscape closes only active topmost non-disabled dialog', () => {
  assert.equal(shouldCloseModalOnEscape('Escape', { closeDisabled: false, isTopMost: true }), true);
  assert.equal(shouldCloseModalOnEscape('Escape', { closeDisabled: true, isTopMost: true }), false);
  assert.equal(shouldCloseModalOnEscape('Escape', { closeDisabled: false, isTopMost: false }), false);
  assert.equal(shouldCloseModalOnEscape('Enter', { closeDisabled: false, isTopMost: true }), false);
});

test('getCycleFocusTarget wraps Tab and Shift+Tab within modal focusables cleanly', () => {
  const btn1 = { id: 'first' };
  const btn2 = { id: 'middle' };
  const btn3 = { id: 'last' };
  const dialog = { id: 'dialog' };

  assert.equal(
    getCycleFocusTarget({
      focusableElements: [btn1, btn2, btn3],
      activeElement: btn3,
      shiftKey: false,
      dialogElement: dialog,
    }),
    btn1,
  );
  assert.equal(
    getCycleFocusTarget({
      focusableElements: [btn1, btn2, btn3],
      activeElement: btn1,
      shiftKey: true,
      dialogElement: dialog,
    }),
    btn3,
  );
  assert.equal(
    getCycleFocusTarget({
      focusableElements: [btn1, btn2, btn3],
      activeElement: btn2,
      shiftKey: false,
      dialogElement: dialog,
    }),
    null,
  );
  assert.equal(
    getCycleFocusTarget({
      focusableElements: [],
      activeElement: null,
      shiftKey: false,
      dialogElement: dialog,
    }),
    dialog,
  );
});

test('createModalCoordinator reference-counts body scroll lock and tracks topmost dialog across nested modals', () => {
  const fakeDoc = { body: { style: { overflow: 'auto' } } };
  const coordinator = createModalCoordinator(fakeDoc);

  coordinator.registerModal('modal-outer');
  assert.equal(fakeDoc.body.style.overflow, 'hidden');
  assert.equal(coordinator.getLockCount(), 1);
  assert.equal(coordinator.isTopMost('modal-outer'), true);

  coordinator.registerModal('modal-inner');
  assert.equal(fakeDoc.body.style.overflow, 'hidden');
  assert.equal(coordinator.getLockCount(), 2);
  assert.equal(coordinator.isTopMost('modal-outer'), false);
  assert.equal(coordinator.isTopMost('modal-inner'), true);

  coordinator.unregisterModal('modal-inner');
  assert.equal(fakeDoc.body.style.overflow, 'hidden'); // preserved while outer remains open
  assert.equal(coordinator.isTopMost('modal-outer'), true);

  coordinator.unregisterModal('modal-outer');
  assert.equal(fakeDoc.body.style.overflow, 'auto'); // restored when stack empties
  assert.equal(coordinator.getLockCount(), 0);
});
