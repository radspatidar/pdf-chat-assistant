import React from 'react';
import { AlertCircle, CheckCircle2, Info, AlertTriangle, X } from 'lucide-react';

export function Alert({
  variant = 'info',
  title,
  children,
  onClose,
  className = '',
  style = {},
}) {
  const icons = {
    info: <Info size={18} color="var(--color-info)" />,
    success: <CheckCircle2 size={18} color="var(--color-success)" />,
    warning: <AlertTriangle size={18} color="var(--color-warning)" />,
    danger: <AlertCircle size={18} color="var(--color-danger)" />,
  };

  const variantStyles = {
    info: {
      backgroundColor: 'var(--color-info-bg)',
      borderColor: 'var(--color-info-border)',
      color: 'var(--color-info)',
    },
    success: {
      backgroundColor: 'var(--color-success-bg)',
      borderColor: 'var(--color-success-border)',
      color: 'var(--color-success)',
    },
    warning: {
      backgroundColor: 'var(--color-warning-bg)',
      borderColor: 'var(--color-warning-border)',
      color: 'var(--color-warning)',
    },
    danger: {
      backgroundColor: 'var(--color-danger-bg)',
      borderColor: 'var(--color-danger-border)',
      color: 'var(--color-danger)',
    },
  };

  return (
    <div
      role="alert"
      className={className}
      style={{
        display: 'flex',
        alignItems: 'flex-start',
        gap: '12px',
        padding: '12px 16px',
        borderRadius: 'var(--radius-md)',
        border: '1px solid',
        fontSize: 'var(--font-size-sm)',
        lineHeight: 1.5,
        ...variantStyles[variant],
        ...style,
      }}
    >
      <div style={{ flexShrink: 0, marginTop: '1px' }}>{icons[variant]}</div>
      <div style={{ flex: 1, minWidth: 0 }}>
        {title && (
          <div style={{ fontWeight: 600, marginBottom: children ? '4px' : 0 }}>
            {title}
          </div>
        )}
        {children && <div style={{ color: 'var(--color-text-secondary)' }}>{children}</div>}
      </div>
      {onClose && (
        <button
          onClick={onClose}
          aria-label="Close alert"
          style={{
            cursor: 'pointer',
            padding: '2px',
            background: 'none',
            border: 'none',
            opacity: 0.7,
            display: 'flex',
            alignItems: 'center',
          }}
        >
          <X size={16} />
        </button>
      )}
    </div>
  );
}
