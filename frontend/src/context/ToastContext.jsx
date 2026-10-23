import React, { createContext, useContext, useState, useCallback, useMemo } from 'react';
import { AlertCircle, CheckCircle2, Info, X, AlertTriangle } from 'lucide-react';

const ToastContext = createContext(null);

export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([]);

  const removeToast = useCallback((id) => {
    setToasts((prev) => prev.filter((toast) => toast.id !== id));
  }, []);

  const addToast = useCallback((message, type = 'info', duration = 4000) => {
    const id = Date.now() + Math.random().toString(36).substring(2, 9);
    const newToast = { id, message, type };

    setToasts((prev) => [...prev, newToast]);

    if (duration > 0) {
      setTimeout(() => {
        removeToast(id);
      }, duration);
    }

    return id;
  }, [removeToast]);

  const toast = useMemo(() => ({
    success: (msg, duration) => addToast(msg, 'success', duration),
    error: (msg, duration) => addToast(msg, 'error', duration || 6000),
    warning: (msg, duration) => addToast(msg, 'warning', duration),
    info: (msg, duration) => addToast(msg, 'info', duration),
  }), [addToast]);

  return (
    <ToastContext.Provider value={toast}>
      {children}
      <div style={styles.container} aria-live="polite" role="region" aria-label="Notifications">
        {toasts.map((item) => (
          <div key={item.id} style={{ ...styles.toast, ...styles[item.type] }}>
            <span style={styles.icon}>
              {item.type === 'success' && <CheckCircle2 size={18} color="var(--color-success)" />}
              {item.type === 'error' && <AlertCircle size={18} color="var(--color-danger)" />}
              {item.type === 'warning' && <AlertTriangle size={18} color="var(--color-warning)" />}
              {item.type === 'info' && <Info size={18} color="var(--color-info)" />}
            </span>
            <span style={styles.message}>{item.message}</span>
            <button
              onClick={() => removeToast(item.id)}
              style={styles.closeBtn}
              aria-label="Dismiss notification"
            >
              <X size={15} color="var(--color-text-muted)" />
            </button>
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  );
}

export function useToast() {
  const context = useContext(ToastContext);
  if (!context) {
    throw new Error('useToast must be used within a ToastProvider');
  }
  return context;
}

const styles = {
  container: {
    position: 'fixed',
    bottom: '24px',
    right: '24px',
    zIndex: 9999,
    display: 'flex',
    flexDirection: 'column',
    gap: '8px',
    maxWidth: '420px',
    width: 'calc(100% - 48px)',
    pointerEvents: 'none',
  },
  toast: {
    pointerEvents: 'auto',
    display: 'flex',
    alignItems: 'center',
    gap: '12px',
    padding: '12px 16px',
    borderRadius: 'var(--radius-md)',
    backgroundColor: 'var(--color-bg-surface)',
    border: '1px solid var(--color-border)',
    boxShadow: 'var(--shadow-lg)',
    fontSize: 'var(--font-size-sm)',
    color: 'var(--color-text-primary)',
    transition: 'transform var(--transition-fast), opacity var(--transition-fast)',
  },
  success: {
    borderLeft: '4px solid var(--color-success)',
  },
  error: {
    borderLeft: '4px solid var(--color-danger)',
  },
  warning: {
    borderLeft: '4px solid var(--color-warning)',
  },
  info: {
    borderLeft: '4px solid var(--color-info)',
  },
  icon: {
    display: 'flex',
    alignItems: 'center',
    flexShrink: 0,
  },
  message: {
    flex: 1,
    lineHeight: 1.4,
  },
  closeBtn: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    padding: '4px',
    borderRadius: 'var(--radius-sm)',
    cursor: 'pointer',
    background: 'transparent',
    border: 'none',
  },
};
