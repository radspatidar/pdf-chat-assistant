import React, { forwardRef } from 'react';

export const Input = forwardRef(function Input(
  {
    label,
    id,
    name,
    type = 'text',
    value,
    onChange,
    placeholder,
    error,
    helperText,
    required = false,
    disabled = false,
    icon: Icon,
    className = '',
    ...props
  },
  ref
) {
  const inputId = id || name;
  const errorId = error ? `${inputId}-error` : undefined;
  const helperId = helperText ? `${inputId}-helper` : undefined;

  return (
    <div style={styles.wrapper} className={className}>
      {label && (
        <label htmlFor={inputId} style={styles.label}>
          {label}
          {required && <span style={styles.requiredMark}> *</span>}
        </label>
      )}

      <div style={styles.inputContainer}>
        {Icon && (
          <span style={styles.iconContainer}>
            <Icon size={16} color="var(--color-text-muted)" />
          </span>
        )}
        <input
          ref={ref}
          id={inputId}
          name={name}
          type={type}
          value={value}
          onChange={onChange}
          placeholder={placeholder}
          disabled={disabled}
          required={required}
          aria-invalid={Boolean(error)}
          aria-describedby={errorId || helperId}
          style={{
            ...styles.input,
            paddingLeft: Icon ? '36px' : '12px',
            borderColor: error ? 'var(--color-danger)' : 'var(--color-border)',
            backgroundColor: disabled ? 'var(--color-bg-subtle)' : 'var(--color-bg-surface)',
          }}
          {...props}
        />
      </div>

      {error ? (
        <p id={errorId} style={styles.errorText} role="alert">
          {error}
        </p>
      ) : helperText ? (
        <p id={helperId} style={styles.helperText}>
          {helperText}
        </p>
      ) : null}
    </div>
  );
});

const styles = {
  wrapper: {
    display: 'flex',
    flexDirection: 'column',
    gap: '6px',
    width: '100%',
  },
  label: {
    fontSize: 'var(--font-size-xs)',
    fontWeight: 600,
    color: 'var(--color-text-secondary)',
    textTransform: 'uppercase',
    letterSpacing: '0.025em',
  },
  requiredMark: {
    color: 'var(--color-danger)',
  },
  inputContainer: {
    position: 'relative',
    display: 'flex',
    alignItems: 'center',
    width: '100%',
  },
  iconContainer: {
    position: 'absolute',
    left: '12px',
    display: 'flex',
    alignItems: 'center',
    pointerEvents: 'none',
  },
  input: {
    width: '100%',
    height: '40px',
    padding: '8px 12px',
    fontSize: 'var(--font-size-sm)',
    color: 'var(--color-text-primary)',
    border: '1px solid var(--color-border)',
    borderRadius: 'var(--radius-md)',
    outline: 'none',
    transition: 'border-color var(--transition-fast), box-shadow var(--transition-fast)',
  },
  errorText: {
    fontSize: 'var(--font-size-xs)',
    color: 'var(--color-danger)',
    marginTop: '2px',
  },
  helperText: {
    fontSize: 'var(--font-size-xs)',
    color: 'var(--color-text-muted)',
    marginTop: '2px',
  },
};
