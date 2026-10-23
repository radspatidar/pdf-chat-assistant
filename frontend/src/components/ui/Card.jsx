import React from 'react';

export function Card({
  children,
  className = '',
  style = {},
  onClick,
  hoverable = false,
  ...props
}) {
  return (
    <div
      onClick={onClick}
      className={className}
      style={{
        backgroundColor: 'var(--color-bg-surface)',
        border: '1px solid var(--color-border)',
        borderRadius: 'var(--radius-lg)',
        boxShadow: 'var(--shadow-xs)',
        transition: 'box-shadow var(--transition-fast), border-color var(--transition-fast)',
        cursor: onClick ? 'pointer' : 'default',
        ...(hoverable
          ? {
              ':hover': {
                boxShadow: 'var(--shadow-md)',
                borderColor: 'var(--color-border-subtle)',
              },
            }
          : {}),
        ...style,
      }}
      {...props}
    >
      {children}
    </div>
  );
}

export function CardHeader({ title, description, action, style = {} }) {
  return (
    <div
      style={{
        display: 'flex',
        alignItems: 'flex-start',
        justifyContent: 'space-between',
        padding: '20px 24px 16px',
        borderBottom: '1px solid var(--color-border)',
        ...style,
      }}
    >
      <div>
        {title && (
          <h3
            style={{
              fontSize: 'var(--font-size-base)',
              fontWeight: 600,
              color: 'var(--color-text-primary)',
            }}
          >
            {title}
          </h3>
        )}
        {description && (
          <p
            style={{
              fontSize: 'var(--font-size-xs)',
              color: 'var(--color-text-muted)',
              marginTop: '4px',
            }}
          >
            {description}
          </p>
        )}
      </div>
      {action && <div>{action}</div>}
    </div>
  );
}

export function CardBody({ children, style = {} }) {
  return <div style={{ padding: '20px 24px', ...style }}>{children}</div>;
}

export function CardFooter({ children, style = {} }) {
  return (
    <div
      style={{
        padding: '16px 24px',
        borderTop: '1px solid var(--color-border)',
        backgroundColor: 'var(--color-bg-subtle)',
        borderBottomLeftRadius: 'var(--radius-lg)',
        borderBottomRightRadius: 'var(--radius-lg)',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'flex-end',
        gap: '12px',
        ...style,
      }}
    >
      {children}
    </div>
  );
}
