import { useEffect, useId, useRef } from 'react';
import { cn } from '../../utils/cn';
import {
  FOCUSABLE_ELEMENT_SELECTOR,
  getCycleFocusTarget,
  sharedModalCoordinator,
  shouldCloseModalOnEscape,
} from '../../utils/modalUtils';
import { Card } from './Card';

export function Modal({
  isOpen = true,
  onClose,
  closeDisabled = false,
  labelledBy,
  ariaLabel,
  maxWidthClass = 'max-w-2xl',
  zIndexClass = 'z-50',
  backdropClassName = '',
  cardClassName = '',
  padding = 'none',
  children,
}) {
  const modalId = useId();
  const dialogRef = useRef(null);
  const previousFocusRef = useRef(null);
  const onCloseRef = useRef(onClose);
  const closeDisabledRef = useRef(closeDisabled);

  onCloseRef.current = onClose;
  closeDisabledRef.current = closeDisabled;

  useEffect(() => {
    if (!isOpen) {
      return undefined;
    }

    previousFocusRef.current =
      typeof document !== 'undefined' ? document.activeElement : null;
    sharedModalCoordinator.registerModal(modalId);

    const dialogEl = dialogRef.current;
    if (dialogEl) {
      const activeInside =
        typeof document !== 'undefined' && dialogEl.contains(document.activeElement);
      if (!activeInside) {
        const focusable = Array.from(
          dialogEl.querySelectorAll(FOCUSABLE_ELEMENT_SELECTOR),
        );
        const initialTarget = focusable[0] || dialogEl;
        if (typeof initialTarget.focus === 'function') {
          initialTarget.focus({ preventScroll: true });
        }
      }
    }

    const handleKeyDown = (event) => {
      if (!sharedModalCoordinator.isTopMost(modalId)) {
        return;
      }

      if (
        shouldCloseModalOnEscape(event.key, {
          closeDisabled: closeDisabledRef.current,
          isTopMost: true,
        })
      ) {
        event.preventDefault();
        event.stopPropagation();
        onCloseRef.current?.();
        return;
      }

      if (event.key === 'Tab' && dialogRef.current) {
        const focusable = Array.from(
          dialogRef.current.querySelectorAll(FOCUSABLE_ELEMENT_SELECTOR),
        );
        const nextTarget = getCycleFocusTarget({
          focusableElements: focusable,
          activeElement: document.activeElement,
          shiftKey: event.shiftKey,
          dialogElement: dialogRef.current,
        });
        if (nextTarget && typeof nextTarget.focus === 'function') {
          event.preventDefault();
          nextTarget.focus();
        }
      }
    };

    if (typeof document !== 'undefined') {
      document.addEventListener('keydown', handleKeyDown, true);
    }

    return () => {
      if (typeof document !== 'undefined') {
        document.removeEventListener('keydown', handleKeyDown, true);
      }
      sharedModalCoordinator.unregisterModal(modalId);
      const returnTarget = previousFocusRef.current;
      previousFocusRef.current = null;
      if (
        returnTarget &&
        typeof returnTarget.focus === 'function' &&
        (typeof document === 'undefined' || document.contains(returnTarget))
      ) {
        try {
          returnTarget.focus({ preventScroll: true });
        } catch {
          // Ignore focus restoration errors if element is no longer focusable
        }
      }
    };
  }, [isOpen, modalId]);

  if (!isOpen) {
    return null;
  }

  return (
    <div
      className={cn(
        'fixed inset-0 flex items-center justify-center bg-slate-900/55 p-4 backdrop-blur-sm',
        zIndexClass,
        backdropClassName,
      )}
      onMouseDown={(event) => {
        if (event.target === event.currentTarget && !closeDisabled) {
          onClose?.();
        }
      }}
    >
      <Card
        ref={dialogRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={labelledBy}
        aria-label={labelledBy ? undefined : ariaLabel}
        tabIndex={-1}
        padding={padding}
        className={cn(
          'max-h-[92vh] w-full overflow-y-auto shadow-elevated focus:outline-none',
          maxWidthClass,
          cardClassName,
        )}
      >
        {children}
      </Card>
    </div>
  );
}
