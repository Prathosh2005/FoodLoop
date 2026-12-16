export const FOCUSABLE_ELEMENT_SELECTOR =
  'a[href], area[href], button:not([disabled]), input:not([disabled]):not([type="hidden"]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

export function shouldCloseModalOnEscape(key, { closeDisabled = false, isTopMost = true } = {}) {
  return key === 'Escape' && !closeDisabled && isTopMost;
}

export function getCycleFocusTarget({
  focusableElements = [],
  activeElement = null,
  shiftKey = false,
  dialogElement = null,
}) {
  if (!Array.isArray(focusableElements) || focusableElements.length === 0) {
    return dialogElement || null;
  }

  const first = focusableElements[0];
  const last = focusableElements[focusableElements.length - 1];
  const activeIndex = focusableElements.indexOf(activeElement);

  if (activeIndex === -1) {
    return shiftKey ? last : first;
  }

  if (shiftKey && activeElement === first) {
    return last;
  }

  if (!shiftKey && activeElement === last) {
    return first;
  }

  return null;
}

export function createModalCoordinator(doc = typeof document !== 'undefined' ? document : null) {
  let lockCount = 0;
  let savedOverflow = '';
  const stack = [];

  return {
    registerModal(modalId) {
      if (!stack.includes(modalId)) {
        stack.push(modalId);
      }
      if (lockCount === 0 && doc?.body?.style) {
        savedOverflow = doc.body.style.overflow || '';
        doc.body.style.overflow = 'hidden';
      }
      lockCount += 1;
    },

    unregisterModal(modalId) {
      const idx = stack.lastIndexOf(modalId);
      if (idx !== -1) {
        stack.splice(idx, 1);
      }
      if (lockCount > 0) {
        lockCount -= 1;
        if (lockCount === 0 && doc?.body?.style) {
          doc.body.style.overflow = savedOverflow;
          savedOverflow = '';
        }
      }
    },

    isTopMost(modalId) {
      return stack.length > 0 && stack[stack.length - 1] === modalId;
    },

    getLockCount() {
      return lockCount;
    },

    getStackDepth() {
      return stack.length;
    },
  };
}

export const sharedModalCoordinator = createModalCoordinator();
