import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { useAuth } from '../hooks/useAuth';
import { getMyUnreadCount } from '../services/notificationService';
import { classifyNotificationError } from '../utils/notificationUtils';

const NotificationContext = createContext({
  unreadCount: 0,
  isLoadingUnreadCount: false,
  unreadError: '',
  notificationsRefreshTick: 0,
  refreshUnreadCount: async () => 0,
  setUnreadCountExact: () => {},
  decrementUnreadCount: () => {},
  triggerNotificationsRefresh: () => {},
});

export function NotificationProvider({ children }) {
  const { isAuthenticated, user } = useAuth();

  const [unreadCount, setUnreadCount] = useState(0);
  const [isLoadingUnreadCount, setIsLoadingUnreadCount] = useState(false);
  const [unreadError, setUnreadError] = useState('');
  const [notificationsRefreshTick, setNotificationsRefreshTick] = useState(0);

  const mountedRef = useRef(true);
  const countSeqRef = useRef(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      countSeqRef.current += 1;
    };
  }, []);

  const refreshUnreadCount = useCallback(async () => {
    if (!isAuthenticated || !user?.id) {
      countSeqRef.current += 1;
      setUnreadCount(0);
      setUnreadError('');
      setIsLoadingUnreadCount(false);
      return 0;
    }

    const seq = ++countSeqRef.current;
    setIsLoadingUnreadCount(true);
    setUnreadError('');

    try {
      const nextCount = await getMyUnreadCount();
      if (mountedRef.current && countSeqRef.current === seq) {
        setUnreadCount(nextCount);
      }
      return nextCount;
    } catch (err) {
      if (mountedRef.current && countSeqRef.current === seq) {
        setUnreadError(classifyNotificationError(err).message);
      }
      return null;
    } finally {
      if (mountedRef.current && countSeqRef.current === seq) {
        setIsLoadingUnreadCount(false);
      }
    }
  }, [isAuthenticated, user?.id]);

  useEffect(() => {
    refreshUnreadCount();
  }, [refreshUnreadCount]);

  useEffect(() => {
    if (!isAuthenticated || typeof window === 'undefined') {
      return undefined;
    }
    const handleFocus = () => {
      refreshUnreadCount();
    };
    window.addEventListener('focus', handleFocus);
    return () => {
      window.removeEventListener('focus', handleFocus);
    };
  }, [isAuthenticated, refreshUnreadCount]);

  const setUnreadCountExact = useCallback((nextValue) => {
    setUnreadCount(Math.max(0, Number(nextValue) || 0));
  }, []);

  const decrementUnreadCount = useCallback((delta = 1) => {
    setUnreadCount((prev) => Math.max(0, prev - Math.max(0, delta)));
  }, []);

  const triggerNotificationsRefresh = useCallback(() => {
    setNotificationsRefreshTick((t) => t + 1);
    refreshUnreadCount();
  }, [refreshUnreadCount]);

  const value = useMemo(
    () => ({
      unreadCount,
      isLoadingUnreadCount,
      unreadError,
      notificationsRefreshTick,
      refreshUnreadCount,
      setUnreadCountExact,
      decrementUnreadCount,
      triggerNotificationsRefresh,
    }),
    [
      unreadCount,
      isLoadingUnreadCount,
      unreadError,
      notificationsRefreshTick,
      refreshUnreadCount,
      setUnreadCountExact,
      decrementUnreadCount,
      triggerNotificationsRefresh,
    ],
  );

  return (
    <NotificationContext.Provider value={value}>
      {children}
    </NotificationContext.Provider>
  );
}

export function useNotifications() {
  return useContext(NotificationContext);
}
