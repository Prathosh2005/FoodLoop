import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  Clock,
  QrCode,
  RefreshCw,
  ShieldAlert,
  X,
} from 'lucide-react';
import { generateVerificationQr } from '../../services/providerPickupService';
import { formatDisplayDateTime, getQuantityUnitLabel } from '../../utils/donationUtils';
import {
  QR_SECURITY_NOTICE,
  canGenerateVerificationQr,
  classifyProviderPickupError,
  formatQrExpiry,
  getQrRemainingTime,
} from '../../utils/providerPickupUtils';
import { Badge, Button, LoadingIndicator, Modal } from '../ui';

const QR_SVG_SIZE = 240;

export function ProviderQrModal({
  pickup,
  verificationStatus,
  onClose,
  onQrGenerated,
}) {
  const [qrData, setQrData] = useState(null);
  const [isGenerating, setIsGenerating] = useState(false);
  const [error, setError] = useState('');
  const [confirmRegenerate, setConfirmRegenerate] = useState(false);
  const [nowMs, setNowMs] = useState(() => Date.now());
  const [svgError, setSvgError] = useState('');

  const svgContainerRef = useRef(null);
  const mountedRef = useRef(true);
  const requestSeqRef = useRef(0);
  const hasGeneratedRef = useRef(false);

  const pickupId = pickup?.id || null;
  const allowGenerate = canGenerateVerificationQr(pickup, verificationStatus);

  const clearTransientQrState = useCallback(() => {
    setQrData(null);
    setError('');
    setSvgError('');
    setConfirmRegenerate(false);
    if (svgContainerRef.current) {
      svgContainerRef.current.replaceChildren();
    }
  }, []);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      requestSeqRef.current += 1;
      if (svgContainerRef.current) {
        svgContainerRef.current.replaceChildren();
      }
    };
  }, []);

  useEffect(() => {
    requestSeqRef.current += 1;
    hasGeneratedRef.current = false;
    clearTransientQrState();
    setIsGenerating(false);
  }, [pickupId, clearTransientQrState]);

  useEffect(() => {
    if (!qrData?.expiresAt) {
      return undefined;
    }

    setNowMs(Date.now());
    const intervalId = window.setInterval(() => {
      if (!mountedRef.current) {
        return;
      }
      setNowMs(Date.now());
    }, 1000);

    return () => {
      window.clearInterval(intervalId);
    };
  }, [qrData?.expiresAt]);

  useEffect(() => {
    const container = svgContainerRef.current;
    if (!container) {
      return undefined;
    }

    container.replaceChildren();
    setSvgError('');

    if (!qrData?.verificationToken) {
      return undefined;
    }

    let cancelled = false;

    (async () => {
      try {
        const { BrowserQRCodeSvgWriter } = await import('@zxing/browser');
        if (cancelled || !mountedRef.current || !svgContainerRef.current) {
          return;
        }
        const writer = new BrowserQRCodeSvgWriter();
        const svgElement = writer.write(
          qrData.verificationToken,
          QR_SVG_SIZE,
          QR_SVG_SIZE,
        );
        svgElement.setAttribute('role', 'img');
        svgElement.setAttribute(
          'aria-label',
          'One-time collection verification QR code',
        );
        svgElement.setAttribute('class', 'mx-auto h-56 w-56 max-w-full');
        svgContainerRef.current.replaceChildren(svgElement);
      } catch {
        if (cancelled || !mountedRef.current) {
          return;
        }
        if (svgContainerRef.current) {
          svgContainerRef.current.replaceChildren();
        }
        setSvgError(
          'Unable to render QR graphic in this view. Try generating a fresh QR code.',
        );
      }
    })();

    return () => {
      cancelled = true;
      container.replaceChildren();
    };
  }, [qrData?.verificationToken]);

  const handleClose = useCallback(() => {
    requestSeqRef.current += 1;
    const qrGenerated = hasGeneratedRef.current;
    hasGeneratedRef.current = false;
    clearTransientQrState();
    onClose?.({ qrGenerated });
  }, [clearTransientQrState, onClose]);

  const handleGenerate = async () => {
    if (!pickupId || !allowGenerate || isGenerating) {
      return;
    }

    const seq = ++requestSeqRef.current;
    setIsGenerating(true);
    setError('');
    setSvgError('');
    setConfirmRegenerate(false);

    try {
      const result = await generateVerificationQr(pickupId);
      if (!mountedRef.current || requestSeqRef.current !== seq) {
        return;
      }
      hasGeneratedRef.current = true;
      setQrData(result);
      setNowMs(Date.now());
      onQrGenerated?.(result);
    } catch (err) {
      if (!mountedRef.current || requestSeqRef.current !== seq) {
        return;
      }
      const normalized = classifyProviderPickupError(err);
      setError(normalized.message);
    } finally {
      if (mountedRef.current && requestSeqRef.current === seq) {
        setIsGenerating(false);
      }
    }
  };

  if (!pickup) {
    return null;
  }

  const remaining = qrData?.expiresAt
    ? getQrRemainingTime(qrData.expiresAt, new Date(nowMs))
    : null;

  const isExpired = Boolean(remaining?.isExpired);
  const quantityLabel = `${pickup.requestedQuantity ?? '—'} ${getQuantityUnitLabel(pickup.quantityUnit)}`;

  return (
    <Modal
      isOpen={Boolean(pickup)}
      onClose={handleClose}
      closeDisabled={isGenerating}
      labelledBy="provider-qr-modal-title"
      maxWidthClass="max-w-xl"
      zIndexClass="z-[60]"
      backdropClassName="bg-slate-900/60"
      padding="lg"
    >
        <div className="flex items-start justify-between gap-4 border-b border-surface-border pb-4">
          <div className="space-y-1">
            <div className="flex flex-wrap items-center gap-2">
              <Badge variant="brand">On-Site Verification QR</Badge>
              <Badge variant={allowGenerate ? 'success' : 'neutral'}>
                {pickup.status}
              </Badge>
            </div>
            <h2
              id="provider-qr-modal-title"
              className="text-xl font-bold text-slate-900"
            >
              {pickup.donationTitle || 'Collection Verification QR'}
            </h2>
            <p className="text-xs text-slate-600">
              Collecting NGO:{' '}
              <span className="font-semibold text-slate-900">
                {pickup.ngoOrganisationName || 'Verified NGO'}
              </span>{' '}
              • Approved Quantity:{' '}
              <span className="font-semibold text-slate-900">
                {quantityLabel}
              </span>
            </p>
          </div>
          <Button
            variant="ghost"
            size="sm"
            onClick={handleClose}
            aria-label="Close verification QR modal"
            disabled={isGenerating}
          >
            <X className="h-4 w-4" aria-hidden="true" />
          </Button>
        </div>

        <div className="mt-4 space-y-4">
          <div className="flex items-start gap-2 rounded-xl border border-amber-200 bg-amber-50 p-3 text-xs text-amber-900">
            <ShieldAlert
              className="mt-0.5 h-4 w-4 shrink-0 text-amber-700"
              aria-hidden="true"
            />
            <div className="space-y-1">
              <p className="font-semibold">One-Time Security Credential</p>
              <p>{QR_SECURITY_NOTICE}</p>
              <p className="font-medium">
                Generating a new QR token immediately invalidates any previously
                active token for this pickup.
              </p>
            </div>
          </div>

          {!allowGenerate && (
            <div className="flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 p-3 text-xs text-red-700">
              <AlertTriangle
                className="mt-0.5 h-4 w-4 shrink-0"
                aria-hidden="true"
              />
              <span>
                QR verification codes can only be generated by a VERIFIED provider
                while the pickup status is IN_PROGRESS.
              </span>
            </div>
          )}

          {error && (
            <div
              role="alert"
              className="flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700"
            >
              <AlertCircle
                className="mt-0.5 h-4 w-4 shrink-0"
                aria-hidden="true"
              />
              <span>{error}</span>
            </div>
          )}

          {isGenerating ? (
            <div className="rounded-xl border border-surface-border bg-surface-warm py-10">
              <LoadingIndicator label="Generating single-use QR token..." />
            </div>
          ) : qrData ? (
            <div className="space-y-4">
              <div
                className={`rounded-2xl border p-5 text-center ${
                  isExpired
                    ? 'border-red-200 bg-red-50/50'
                    : 'border-emerald-200 bg-white'
                }`}
              >
                <div
                  ref={svgContainerRef}
                  className={`mx-auto inline-flex items-center justify-center rounded-xl border border-surface-border bg-white p-3 ${
                    isExpired ? 'opacity-40 grayscale' : ''
                  }`}
                />

                {svgError && (
                  <p className="mt-3 text-xs text-red-700">{svgError}</p>
                )}

                <div className="mt-4 flex flex-wrap items-center justify-center gap-3 text-xs">
                  <span
                    className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 font-semibold ${
                      isExpired
                        ? 'bg-red-100 text-red-800'
                        : 'bg-emerald-100 text-emerald-800'
                    }`}
                  >
                    <Clock className="h-3.5 w-3.5" aria-hidden="true" />
                    {isExpired
                      ? 'Expired — regenerate manually if NGO still needs to scan'
                      : `Expires in ${remaining?.formatted || '—'}`}
                  </span>
                </div>

                <div className="mt-3 grid gap-2 rounded-xl bg-surface-warm p-3 text-left text-xs text-slate-600 sm:grid-cols-2">
                  <div>
                    <p className="font-semibold text-slate-900">Expires At</p>
                    <p>{formatQrExpiry(qrData.expiresAt)}</p>
                  </div>
                  <div>
                    <p className="font-semibold text-slate-900">
                      Token Lifetime
                    </p>
                    <p>{qrData.expirationMinutes} minutes</p>
                  </div>
                  <div>
                    <p className="font-semibold text-slate-900">
                      Scheduled Pickup
                    </p>
                    <p>{formatDisplayDateTime(pickup.scheduledPickupAt)}</p>
                  </div>
                  <div>
                    <p className="font-semibold text-slate-900">Status</p>
                    <p className="inline-flex items-center gap-1 font-medium text-emerald-700">
                      <CheckCircle2
                        className="h-3.5 w-3.5"
                        aria-hidden="true"
                      />
                      Active transient display only
                    </p>
                  </div>
                </div>
              </div>

              {confirmRegenerate ? (
                <div className="space-y-3 rounded-xl border border-amber-200 bg-amber-50 p-4">
                  <p className="text-sm font-semibold text-amber-900">
                    Regenerate verification QR code?
                  </p>
                  <p className="text-xs text-amber-800">
                    Regenerating creates a new token and immediately invalidates
                    the current QR code. The NGO must scan the new code.
                  </p>
                  <div className="flex flex-wrap justify-end gap-2">
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => setConfirmRegenerate(false)}
                      disabled={isGenerating}
                    >
                      Keep Current QR
                    </Button>
                    <Button
                      variant="primary"
                      size="sm"
                      onClick={handleGenerate}
                      disabled={isGenerating || !allowGenerate}
                    >
                      <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Confirm Regeneration</span>
                    </Button>
                  </div>
                </div>
              ) : (
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <p className="text-xs text-slate-500">
                    Ask the NGO representative to scan this code using their
                    FoodLoop Verify Collection camera scanner.
                  </p>
                  {allowGenerate && (
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => {
                        if (isExpired) {
                          handleGenerate();
                        } else {
                          setConfirmRegenerate(true);
                        }
                      }}
                      disabled={isGenerating}
                    >
                      <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Regenerate QR Code</span>
                    </Button>
                  )}
                </div>
              )}
            </div>
          ) : (
            <div className="space-y-4 rounded-2xl border border-dashed border-surface-border bg-surface-warm/70 p-6 text-center">
              <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-brand-50 text-brand-700">
                <QrCode className="h-6 w-6" aria-hidden="true" />
              </div>
              <div className="space-y-1">
                <p className="text-sm font-semibold text-slate-900">
                  Ready to generate verification QR
                </p>
                <p className="text-xs text-slate-600">
                  Only generate this QR when the collecting NGO is ready at the
                  collection location. Any previous active token for this pickup
                  will be invalidated immediately.
                </p>
              </div>
              <div className="flex justify-center">
                <Button
                  variant="primary"
                  size="sm"
                  onClick={handleGenerate}
                  disabled={!allowGenerate || isGenerating}
                >
                  <QrCode className="h-4 w-4" aria-hidden="true" />
                  <span>Generate QR Code</span>
                </Button>
              </div>
            </div>
          )}
        </div>

        <div className="mt-5 flex justify-end border-t border-surface-border pt-4">
          <Button
            variant="outline"
            size="sm"
            onClick={handleClose}
            disabled={isGenerating}
          >
            Close
          </Button>
        </div>
    </Modal>
  );
}
