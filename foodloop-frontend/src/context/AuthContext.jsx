import { createContext, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { ROUTE_PATHS } from '../constants/routes';
import { setAuthTokenProvider, setUnauthorizedHandler } from '../services/apiClient';
import { fetchCurrentUser, loginUser, registerOrganisation } from '../services/authService';
import { getToken, removeToken } from '../utils/tokenStorage';
import {
  EMPTY_SESSION,
  deriveSessionFromProfile,
  executeLogin,
  executeRegister,
  restoreSessionFromStorage,
  shouldHandleUnauthorizedResponse,
} from './authSession';
import { normalizeApiError } from '../utils/errorUtils';

export const AuthContext = createContext({
  user: null,
  organisation: null,
  userRole: null,
  organisationType: null,
  organisationVerificationStatus: null,
  reviewReason: null,
  isAuthenticated: false,
  isLoading: false,
  isAuthReady: false,
  login: async () => {},
  register: async () => {},
  logout: () => {},
  refreshSession: async () => null,
});

export function AuthProvider({ children }) {
  const navigate = useNavigate();
  const location = useLocation();

  const [session, setSession] = useState(EMPTY_SESSION);
  const [isLoading, setIsLoading] = useState(true);
  const [isAuthReady, setIsAuthReady] = useState(false);

  const navigateRef = useRef(navigate);
  navigateRef.current = navigate;

  const locationRef = useRef(location);
  locationRef.current = location;

  const isAuthenticatedRef = useRef(false);
  isAuthenticatedRef.current = session.isAuthenticated;

  const isInitializingRef = useRef(true);
  const isHandlingUnauthorizedRef = useRef(false);
  const refreshInFlightRef = useRef(null);

  const clearSessionState = useCallback(() => {
    removeToken();
    setSession(EMPTY_SESSION);
    setIsLoading(false);
    setIsAuthReady(true);
  }, []);

  const logout = useCallback(
    (redirectPath = ROUTE_PATHS.LOGIN) => {
      clearSessionState();
      if (redirectPath && locationRef.current.pathname !== redirectPath) {
        navigateRef.current(redirectPath, { replace: true });
      }
    },
    [clearSessionState],
  );

  useEffect(() => {
    let active = true;

    setAuthTokenProvider(() => getToken());
    setUnauthorizedHandler((normalizedError) => {
      if (
        !shouldHandleUnauthorizedResponse(normalizedError, {
          hasToken: Boolean(getToken()),
          isAuthenticated: isAuthenticatedRef.current,
          isInitializing: isInitializingRef.current,
          isHandlingUnauthorized: isHandlingUnauthorizedRef.current,
        })
      ) {
        return;
      }

      isHandlingUnauthorizedRef.current = true;
      try {
        clearSessionState();
        const currentPath = locationRef.current.pathname;
        if (currentPath !== ROUTE_PATHS.LOGIN && currentPath !== ROUTE_PATHS.REGISTER) {
          navigateRef.current(ROUTE_PATHS.LOGIN, {
            replace: true,
            state: { sessionExpired: true },
          });
        }
      } finally {
        isHandlingUnauthorizedRef.current = false;
      }
    });

    async function initializeAuth() {
      isInitializingRef.current = true;
      setIsLoading(true);
      setIsAuthReady(false);

      try {
        const result = await restoreSessionFromStorage({
          fetchProfileFn: () => fetchCurrentUser(),
        });
        if (!active) {
          return;
        }
        setSession(result.session);
      } finally {
        if (active) {
          isInitializingRef.current = false;
          setIsLoading(false);
          setIsAuthReady(true);
        }
      }
    }

    initializeAuth();

    return () => {
      active = false;
      setAuthTokenProvider(null);
      setUnauthorizedHandler(null);
    };
  }, [clearSessionState]);

  const login = useCallback(async (credentials) => {
    setIsLoading(true);
    try {
      const nextSession = await executeLogin({
        credentials,
        loginFn: (creds) => loginUser(creds),
        fetchProfileFn: () => fetchCurrentUser(),
      });
      setSession(nextSession);
      setIsAuthReady(true);
      return nextSession;
    } catch (error) {
      setSession(EMPTY_SESSION);
      throw error;
    } finally {
      setIsLoading(false);
    }
  }, []);

  const register = useCallback(async (payload) => {
    return executeRegister({
      payload,
      registerFn: (body) => registerOrganisation(body),
    });
  }, []);

  const refreshSession = useCallback(async () => {
    if (refreshInFlightRef.current) {
      return refreshInFlightRef.current;
    }

    const promise = (async () => {
      try {
        const profile = await fetchCurrentUser();
        const nextSession = deriveSessionFromProfile(profile);
        if (!nextSession.isAuthenticated) {
          clearSessionState();
          return EMPTY_SESSION;
        }
        setSession(nextSession);
        setIsAuthReady(true);
        return nextSession;
      } catch (error) {
        const normalized = normalizeApiError(error);
        if (normalized.status === 401) {
          clearSessionState();
        }
        throw normalized;
      } finally {
        refreshInFlightRef.current = null;
      }
    })();

    refreshInFlightRef.current = promise;
    return promise;
  }, [clearSessionState]);

  const value = useMemo(
    () => ({
      user: session.user,
      organisation: session.organisation,
      userRole: session.userRole,
      organisationType: session.organisationType,
      organisationVerificationStatus: session.organisationVerificationStatus,
      reviewReason: session.reviewReason ?? null,
      isAuthenticated: session.isAuthenticated,
      isLoading,
      isAuthReady,
      login,
      register,
      logout,
      refreshSession,
    }),
    [session, isLoading, isAuthReady, login, register, logout, refreshSession],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
