import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  Camera,
  CheckCircle2,
  KeyRound,
  RefreshCw,
  ShieldCheck,
  X,
} from 'lucide-react';
import { MAX_QR_TOKEN_LENGTH } from '../../constants/apiConfig';
import { verifyCollection } from '../../services/ngoVerificationService';
import {
  formatDisplayDateTime,
  getQuantityUnitLabel,
} from '../../utils/donationUtils';
import {
  COLLECTION_VERIFICATION_QUANTITY_NOTE,
  canVerifyCollection,
  classifyCameraError,
  classifyVerificationError,
  validateVerificationToken,
} from '../../utils/ngoVerificationUtils';
import { Badge, Button, Input, LoadingIndicator, Modal } from '../ui';

export function NgoCollectionVerificationModal({
  pickup,
  verificationStatus,
  onClose,
  onVerified,
}) {
  const [mode, setMode] = useState('camera'); // 'camera' | 'manual'
  const [cameraState, setCameraState] = useState('idle'); // 'idle' | 'starting' | 'scanning' | 'paused' | 'unsupported' | 'error'
  const [cameraError, setCameraError] = useState('');
  const [scannerAttempt, setScannerAttempt] = useState(0);

  const [manualToken, setManualToken] = useState('');
  const [tokenError, setTokenError] = useState('');
  const [submitError, setSubmitError] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [verificationResult, setVerificationResult] = useState(null);

  const videoRef = useRef(null);
  const controlsRef = useRef(null);
  const scanLockedRef = useRef(false);
  const isSubmittingRef = useRef(false);
  const mountedRef = useRef(true);
  const verifySeqRef = useRef(0);

  const pickupId = pickup?.id || null;
  const allowVerify = canVerifyCollection(pickup, verificationStatus);

  const stopCameraScanner = useCallback(() => {
    const controls = controlsRef.current;
    controlsRef.current = null;
    if (controls && typeof controls.stop === 'function') {
      try {
        controls.stop();
      } catch {
        // Ignore cleanup failures during scanner teardown
      }
    }

    const videoEl = videoRef.current;
    if (videoEl && videoEl.srcObject) {
      try {
        const tracks = videoEl.srcObject.getTracks?.() || [];
        tracks.forEach((track) => {
          try {
            track.stop();
          } catch {
            // Ignore track cleanup failures
          }
        });
        videoEl.srcObject = null;
      } catch {
        // Ignore media stream cleanup failures
      }
    }
  }, []);

  const clearTransientTokenState = useCallback(() => {
    setManualToken('');
    setTokenError('');
    setSubmitError('');
    scanLockedRef.current = false;
  }, []);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      verifySeqRef.current += 1;
      stopCameraScanner();
    };
  }, [stopCameraScanner]);

  useEffect(() => {
    verifySeqRef.current += 1;
    isSubmittingRef.current = false;
    stopCameraScanner();
    clearTransientTokenState();
    setVerificationResult(null);
    setIsSubmitting(false);
    setMode('camera');
    setCameraState('idle');
    setCameraError('');
    setScannerAttempt(0);
  }, [pickupId, stopCameraScanner, clearTransientTokenState]);

  const submitToken = useCallback(
    async (rawToken) => {
      if (isSubmittingRef.current) {
        return;
      }

      const validation = validateVerificationToken(rawToken);
      if (!validation.valid) {
        setTokenError(validation.error);
        scanLockedRef.current = false;
        return;
      }

      const seq = ++verifySeqRef.current;
      isSubmittingRef.current = true;
      setIsSubmitting(true);
      setTokenError('');
      setSubmitError('');

      try {
        const result = await verifyCollection(validation.normalizedToken);
        if (!mountedRef.current || verifySeqRef.current !== seq) {
          return;
        }
        setManualToken('');
        stopCameraScanner();
        setVerificationResult(result);
        onVerified?.(result);
      } catch (err) {
        if (!mountedRef.current || verifySeqRef.current !== seq) {
          return;
        }
        const normalized = classifyVerificationError(err);
        setSubmitError(normalized.message);
        setCameraState((prev) => (prev === 'scanning' ? 'paused' : prev));
      } finally {
        if (verifySeqRef.current === seq) {
          isSubmittingRef.current = false;
        }
        if (mountedRef.current && verifySeqRef.current === seq) {
          setIsSubmitting(false);
        }
      }
    },
    [stopCameraScanner, onVerified],
  );

  useEffect(() => {
    if (
      !pickupId ||
      !allowVerify ||
      mode !== 'camera' ||
      verificationResult !== null
    ) {
      stopCameraScanner();
      return undefined;
    }

    if (
      typeof navigator === 'undefined' ||
      !navigator.mediaDevices ||
      typeof navigator.mediaDevices.getUserMedia !== 'function' ||
      !videoRef.current
    ) {
      const classified = classifyCameraError({ name: 'UNSUPPORTED' });
      setCameraState('unsupported');
      setCameraError(classified.message);
      return undefined;
    }

    let cancelled = false;
    scanLockedRef.current = false;
    setCameraState('starting');
    setCameraError('');

    (async () => {
      try {
        const { BrowserQRCodeReader } = await import('@zxing/browser');
        if (cancelled || !mountedRef.current || !videoRef.current) {
          return;
        }

        const reader = new BrowserQRCodeReader();
        const controls = await reader.decodeFromConstraints(
          { video: { facingMode: 'environment' } },
          videoRef.current,
          (result) => {
            if (
              cancelled ||
              !mountedRef.current ||
              scanLockedRef.current ||
              isSubmittingRef.current
            ) {
              return;
            }
            const scannedText = result?.getText?.();
            if (!scannedText) {
              return;
            }

            scanLockedRef.current = true;
            stopCameraScanner();
            setCameraState('paused');
            setManualToken('');
            submitToken(scannedText);
          },
        );

        if (cancelled || !mountedRef.current || scanLockedRef.current) {
          if (controls && typeof controls.stop === 'function') {
            try {
              controls.stop();
            } catch {
              // Ignore late stop error after early decode or unmount
            }
          }
          stopCameraScanner();
          return;
        }

        controlsRef.current = controls;
        setCameraState('scanning');
      } catch (err) {
        if (cancelled || !mountedRef.current || scanLockedRef.current) {
          return;
        }
        const classified = classifyCameraError(err);
        setCameraState(
          classified.kind === 'UNSUPPORTED' ? 'unsupported' : 'error',
        );
        setCameraError(classified.message);
      }
    })();

    return () => {
      cancelled = true;
      stopCameraScanner();
    };
  }, [
    pickupId,
    allowVerify,
    mode,
    verificationResult,
    scannerAttempt,
    stopCameraScanner,
    submitToken,
  ]);

  if (!pickup) {
    return null;
  }

  const handleClose = () => {
    if (isSubmittingRef.current) {
      return;
    }
    verifySeqRef.current += 1;
    stopCameraScanner();
    clearTransientTokenState();
    onClose?.();
  };

  const handleModeSwitch = (nextMode) => {
    if (nextMode === mode || isSubmitting) {
      return;
    }
    stopCameraScanner();
    setSubmitError('');
    setTokenError('');
    scanLockedRef.current = false;
    setMode(nextMode);
    if (nextMode === 'camera') {
      setScannerAttempt((n) => n + 1);
    }
  };

  const handleRetryScanner = () => {
    if (isSubmitting) {
      return;
    }
    setSubmitError('');
    setTokenError('');
    scanLockedRef.current = false;
    setScannerAttempt((n) => n + 1);
  };

  const handleManualSubmit = (event) => {
    event.preventDefault();
    if (isSubmitting || !allowVerify) {
      return;
    }
    submitToken(manualToken);
  };

  const quantityLabel = `${pickup.requestedQuantity ?? '—'} ${getQuantityUnitLabel(pickup.quantityUnit)}`;

  return (
    <Modal
      isOpen={Boolean(pickup)}
      onClose={handleClose}
      closeDisabled={isSubmitting}
      labelledBy="ngo-verify-collection-title"
      maxWidthClass="max-w-xl"
      zIndexClass="z-[60]"
      backdropClassName="bg-slate-900/60"
      padding="lg"
    >
        <div className="flex items-start justify-between gap-4 border-b border-surface-border pb-4">
          <div className="space-y-1">
            <div className="flex flex-wrap items-center gap-2">
              <Badge variant={verificationResult ? 'success' : 'brand'}>
                {verificationResult
                  ? 'Collection Verified'
                  : 'QR Collection Verification'}
              </Badge>
              <Badge variant={allowVerify ? 'brand' : 'neutral'}>
                {verificationResult?.pickupStatus || pickup.status}
              </Badge>
            </div>
            <h2
              id="ngo-verify-collection-title"
              className="text-xl font-bold text-slate-900"
            >
              {verificationResult?.donationTitle ||
                pickup.donationTitle ||
                'Verify Food Collection'}
            </h2>
            <p className="text-xs text-slate-600">
              Provider:{' '}
              <span className="font-semibold text-slate-900">
                {verificationResult?.providerOrganisationName ||
                  pickup.providerOrganisationName ||
                  'Verified Provider'}
              </span>{' '}
              • Quantity:{' '}
              <span className="font-semibold text-slate-900">
                {verificationResult
                  ? `${verificationResult.collectedQuantity} ${getQuantityUnitLabel(verificationResult.quantityUnit)}`
                  : quantityLabel}
              </span>
            </p>
          </div>
          <Button
            variant="ghost"
            size="sm"
            onClick={handleClose}
            aria-label="Close collection verification modal"
            disabled={isSubmitting}
          >
            <X className="h-4 w-4" aria-hidden="true" />
          </Button>
        </div>

        <div className="mt-4 space-y-4">
          {verificationResult ? (
            <div className="space-y-4">
              <div
                role="status"
                className="flex items-start gap-2 rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-900"
              >
                <CheckCircle2
                  className="mt-0.5 h-5 w-5 shrink-0 text-emerald-700"
                  aria-hidden="true"
                />
                <div>
                  <p className="font-semibold">
                    Collection verified and pickup completed
                  </p>
                  <p className="mt-0.5 text-xs text-emerald-800">
                    The one-time QR token has been consumed and cannot be
                    reused.
                  </p>
                </div>
              </div>

              <div className="grid gap-3 rounded-xl border border-surface-border bg-surface-warm/70 p-4 text-xs sm:grid-cols-2">
                <div>
                  <p className="font-semibold uppercase tracking-wide text-slate-500">
                    Collected Quantity
                  </p>
                  <p className="mt-1 text-sm font-bold text-slate-900">
                    {verificationResult.collectedQuantity}{' '}
                    {getQuantityUnitLabel(verificationResult.quantityUnit)}
                  </p>
                </div>
                <div>
                  <p className="font-semibold uppercase tracking-wide text-slate-500">
                    Pickup Status
                  </p>
                  <p className="mt-1 font-semibold text-emerald-700">
                    {verificationResult.pickupStatus}
                  </p>
                </div>
                <div>
                  <p className="font-semibold uppercase tracking-wide text-slate-500">
                    Provider
                  </p>
                  <p className="mt-1 font-medium text-slate-900">
                    {verificationResult.providerOrganisationName}
                  </p>
                </div>
                <div>
                  <p className="font-semibold uppercase tracking-wide text-slate-500">
                    Collecting NGO
                  </p>
                  <p className="mt-1 font-medium text-slate-900">
                    {verificationResult.ngoOrganisationName}
                  </p>
                </div>
                <div>
                  <p className="font-semibold uppercase tracking-wide text-slate-500">
                    Actual Collected At
                  </p>
                  <p className="mt-1 text-slate-900">
                    {formatDisplayDateTime(
                      verificationResult.actualCollectedAt,
                    )}
                  </p>
                </div>
                <div>
                  <p className="font-semibold uppercase tracking-wide text-slate-500">
                    Verified At
                  </p>
                  <p className="mt-1 text-slate-900">
                    {formatDisplayDateTime(verificationResult.verifiedAt)}
                  </p>
                </div>
                <div>
                  <p className="font-semibold uppercase tracking-wide text-slate-500">
                    Verification Method
                  </p>
                  <p className="mt-1 text-slate-900">
                    {verificationResult.verificationMethod}
                  </p>
                </div>
                <div>
                  <p className="font-semibold uppercase tracking-wide text-slate-500">
                    Token Status
                  </p>
                  <p className="mt-1 inline-flex items-center gap-1 font-medium text-emerald-700">
                    <ShieldCheck className="h-3.5 w-3.5" aria-hidden="true" />
                    {verificationResult.tokenConsumed
                      ? 'Consumed (single-use)'
                      : 'Verified'}
                  </p>
                </div>
              </div>

              <div className="rounded-xl border border-amber-200 bg-amber-50 p-3 text-xs text-amber-900">
                {COLLECTION_VERIFICATION_QUANTITY_NOTE}
              </div>
            </div>
          ) : !allowVerify ? (
            <div className="flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 p-3 text-xs text-red-700">
              <AlertTriangle
                className="mt-0.5 h-4 w-4 shrink-0"
                aria-hidden="true"
              />
              <span>
                Collection verification is only available to VERIFIED NGO
                organisations while the pickup status is IN_PROGRESS.
              </span>
            </div>
          ) : (
            <>
              <div className="flex flex-wrap gap-2">
                <Button
                  type="button"
                  variant={mode === 'camera' ? 'primary' : 'outline'}
                  size="sm"
                  onClick={() => handleModeSwitch('camera')}
                  disabled={isSubmitting}
                >
                  <Camera className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>Camera Scanner</span>
                </Button>
                <Button
                  type="button"
                  variant={mode === 'manual' ? 'primary' : 'outline'}
                  size="sm"
                  onClick={() => handleModeSwitch('manual')}
                  disabled={isSubmitting}
                >
                  <KeyRound className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>Manual Token Entry</span>
                </Button>
              </div>

              {submitError && (
                <div
                  role="alert"
                  className="flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700"
                >
                  <AlertCircle
                    className="mt-0.5 h-4 w-4 shrink-0"
                    aria-hidden="true"
                  />
                  <span>{submitError}</span>
                </div>
              )}

              {isSubmitting && (
                <div className="rounded-xl border border-surface-border bg-surface-warm py-6">
                  <LoadingIndicator label="Verifying collection token..." />
                </div>
              )}

              {mode === 'camera' ? (
                <div className="space-y-3">
                  {(cameraState === 'error' || cameraState === 'unsupported') && (
                    <div className="flex items-start gap-2 rounded-xl border border-amber-200 bg-amber-50 p-3 text-xs text-amber-900">
                      <AlertTriangle
                        className="mt-0.5 h-4 w-4 shrink-0 text-amber-700"
                        aria-hidden="true"
                      />
                      <div className="space-y-2">
                        <p>{cameraError}</p>
                        <div className="flex flex-wrap gap-2">
                          <Button
                            type="button"
                            variant="outline"
                            size="sm"
                            onClick={() => handleModeSwitch('manual')}
                            disabled={isSubmitting}
                          >
                            Switch to Manual Entry
                          </Button>
                          {cameraState !== 'unsupported' && (
                            <Button
                              type="button"
                              variant="outline"
                              size="sm"
                              onClick={handleRetryScanner}
                              disabled={isSubmitting}
                            >
                              <RefreshCw
                                className="h-3.5 w-3.5"
                                aria-hidden="true"
                              />
                              <span>Retry Camera</span>
                            </Button>
                          )}
                        </div>
                      </div>
                    </div>
                  )}

                  {cameraState !== 'unsupported' && (
                    <div className="overflow-hidden rounded-2xl border border-surface-border bg-slate-950">
                      <div className="relative aspect-video w-full">
                        <video
                          ref={videoRef}
                          className="h-full w-full object-cover"
                          muted
                          playsInline
                          aria-label="QR code camera scanner preview"
                        />
                        {cameraState === 'starting' && !isSubmitting && (
                          <div className="absolute inset-0 flex items-center justify-center bg-slate-950/75 text-white">
                            <LoadingIndicator
                              label="Starting camera scanner..."
                              className="text-white"
                            />
                          </div>
                        )}
                      </div>
                    </div>
                  )}

                  {cameraState === 'paused' && !isSubmitting && (
                    <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-surface-border bg-surface-warm p-3 text-xs text-slate-700">
                      <span>Scanner paused after reading QR code.</span>
                      <div className="flex gap-2">
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={handleRetryScanner}
                        >
                          <RefreshCw
                            className="h-3.5 w-3.5"
                            aria-hidden="true"
                          />
                          <span>Scan Again</span>
                        </Button>
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() => handleModeSwitch('manual')}
                        >
                          Manual Entry
                        </Button>
                      </div>
                    </div>
                  )}

                  <p className="text-xs text-slate-500">
                    Point your camera at the provider&apos;s on-site
                    verification QR code. You do not need to enter or confirm a
                    pickup ID — the token identifies the active collection.
                  </p>
                </div>
              ) : (
                <form
                  onSubmit={handleManualSubmit}
                  className="space-y-4"
                  noValidate
                >
                  <p className="text-xs text-slate-600">
                    If camera access is unavailable on this device, enter the
                    verification token provided for this pickup. The token is
                    masked and never stored in browser storage.
                  </p>

                  <Input
                    id="ngo-verification-token-input"
                    name="verificationToken"
                    type="password"
                    label="Verification Token *"
                    value={manualToken}
                    maxLength={MAX_QR_TOKEN_LENGTH}
                    autoComplete="off"
                    spellCheck={false}
                    onChange={(e) => {
                      setManualToken(e.target.value);
                      if (tokenError) {
                        setTokenError('');
                      }
                      if (submitError) {
                        setSubmitError('');
                      }
                    }}
                    placeholder="Enter verification token"
                    error={tokenError}
                    disabled={isSubmitting}
                  />

                  <div className="flex justify-end gap-2">
                    <Button
                      type="submit"
                      variant="primary"
                      size="sm"
                      disabled={isSubmitting}
                    >
                      <ShieldCheck
                        className="h-3.5 w-3.5"
                        aria-hidden="true"
                      />
                      <span>
                        {isSubmitting ? 'Verifying...' : 'Verify Collection'}
                      </span>
                    </Button>
                  </div>
                </form>
              )}
            </>
          )}
        </div>

        <div className="mt-5 flex justify-end border-t border-surface-border pt-4">
          <Button
            variant="outline"
            size="sm"
            onClick={handleClose}
            disabled={isSubmitting}
          >
            {verificationResult ? 'Done' : 'Close'}
          </Button>
        </div>
    </Modal>
  );
}
