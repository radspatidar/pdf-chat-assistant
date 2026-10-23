import React, { useState } from 'react';
import { Outlet, NavLink, useNavigate, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext.jsx';
import {
  FileText,
  FolderOpen,
  MessageSquare,
  LogOut,
  User as UserIcon,
  Menu,
  X,
  ExternalLink,
} from 'lucide-react';
import { Badge } from '../components/ui/Badge.jsx';

export function AppLayout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  const currentTitle = location.pathname.startsWith('/chat')
    ? 'Chat Assistant'
    : 'Document Library';

  const handleSignOut = () => {
    logout();
    navigate('/login');
  };

  const getInitials = (name) => {
    if (!name) return 'U';
    const parts = name.trim().split(' ');
    if (parts.length >= 2) {
      return (parts[0][0] + parts[1][0]).toUpperCase();
    }
    return name.substring(0, 2).toUpperCase();
  };

  return (
    <div style={styles.appShell}>
      {/* Sidebar Navigation */}
      <aside
        style={{
          ...styles.sidebar,
          transform: mobileMenuOpen ? 'translateX(0)' : undefined,
        }}
        className={mobileMenuOpen ? 'sidebar-open' : ''}
      >
        {/* Brand */}
        <div style={styles.sidebarHeader}>
          <div style={styles.brandContainer}>
            <div style={styles.brandIcon}>
              <FileText size={20} color="#ffffff" />
            </div>
            <div style={styles.brandDetails}>
              <span style={styles.brandName}>PDF Chat Assistant</span>
              <span style={styles.brandTag}>Document Intelligence</span>
            </div>
          </div>
          <button
            style={styles.mobileCloseBtn}
            onClick={() => setMobileMenuOpen(false)}
            aria-label="Close navigation"
          >
            <X size={20} />
          </button>
        </div>

        {/* Navigation list */}
        <nav style={styles.navMenu}>
          <div style={styles.navSectionLabel}>Core Features</div>

          <NavLink
            to="/documents"
            onClick={() => setMobileMenuOpen(false)}
            style={({ isActive }) => ({
              ...styles.navItem,
              ...(isActive ? styles.navItemActive : {}),
            })}
          >
            <FolderOpen size={18} />
            <span style={styles.navText}>Document Library</span>
          </NavLink>

          {/* Chat Assistant */}
          <NavLink
            to="/chat"
            onClick={() => setMobileMenuOpen(false)}
            style={({ isActive }) => ({
              ...styles.navItem,
              ...(isActive ? styles.navItemActive : {}),
            })}
          >
            <MessageSquare size={18} />
            <span style={styles.navText}>Chat Assistant</span>
            <Badge variant="warning" size="sm" style={styles.comingSoonBadge}>
              Phase 2
            </Badge>
          </NavLink>
        </nav>

        {/* Account & Sign out footer */}
        <div style={styles.accountArea}>
          <div style={styles.userProfile}>
            <div style={styles.avatar}>
              {getInitials(user?.name)}
            </div>
            <div style={styles.userInfo}>
              <span style={styles.userName} title={user?.name}>
                {user?.name || 'User'}
              </span>
              <span style={styles.userEmail} title={user?.email}>
                {user?.email || ''}
              </span>
            </div>
            <Badge variant="default" size="sm" style={{ flexShrink: 0 }}>
              {user?.role || 'USER'}
            </Badge>
          </div>

          <button
            onClick={handleSignOut}
            style={styles.signOutBtn}
            title="Sign out of your session"
          >
            <LogOut size={16} />
            <span>Sign Out</span>
          </button>
        </div>
      </aside>

      {/* Mobile backdrop overlay */}
      {mobileMenuOpen && (
        <div
          onClick={() => setMobileMenuOpen(false)}
          style={styles.mobileBackdrop}
          aria-hidden="true"
        />
      )}

      {/* Main Workspace Area */}
      <div style={styles.mainWrapper}>
        {/* Top Header bar */}
        <header style={styles.topHeader}>
          <div style={styles.headerLeft}>
            <button
              onClick={() => setMobileMenuOpen(true)}
              style={styles.mobileMenuToggle}
              aria-label="Open navigation menu"
            >
              <Menu size={20} />
            </button>
            <h2 style={styles.pageHeaderTitle}>{currentTitle}</h2>
          </div>

          <div style={styles.headerRight}>
            <div style={styles.systemBadge}>
              <span style={styles.systemStatusDot} />
              <span style={styles.systemStatusText}>Backend Connected</span>
            </div>
          </div>
        </header>

        {/* Page Viewport */}
        <main style={styles.mainContent}>
          <Outlet />
        </main>
      </div>
    </div>
  );
}

const styles = {
  appShell: {
    display: 'flex',
    minHeight: '100vh',
    backgroundColor: 'var(--color-bg-app)',
    width: '100%',
  },
  sidebar: {
    width: '260px',
    backgroundColor: 'var(--color-bg-surface)',
    borderRight: '1px solid var(--color-border)',
    display: 'flex',
    flexDirection: 'column',
    position: 'sticky',
    top: 0,
    height: '100vh',
    zIndex: 100,
    flexShrink: 0,
    transition: 'transform var(--transition-normal)',
  },
  sidebarHeader: {
    padding: '20px 16px',
    borderBottom: '1px solid var(--color-border)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  brandContainer: {
    display: 'flex',
    alignItems: 'center',
    gap: '12px',
  },
  brandIcon: {
    width: '34px',
    height: '34px',
    borderRadius: 'var(--radius-md)',
    backgroundColor: 'var(--color-primary)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
  },
  brandDetails: {
    display: 'flex',
    flexDirection: 'column',
  },
  brandName: {
    fontSize: 'var(--font-size-sm)',
    fontWeight: 700,
    color: 'var(--color-text-primary)',
    lineHeight: 1.2,
  },
  brandTag: {
    fontSize: '11px',
    color: 'var(--color-text-muted)',
  },
  mobileCloseBtn: {
    display: 'none',
    padding: '4px',
    background: 'none',
    border: 'none',
    cursor: 'pointer',
    color: 'var(--color-text-muted)',
  },
  navMenu: {
    padding: '16px 12px',
    display: 'flex',
    flexDirection: 'column',
    gap: '4px',
    flex: 1,
    overflowY: 'auto',
  },
  navSectionLabel: {
    fontSize: '11px',
    fontWeight: 600,
    color: 'var(--color-text-muted)',
    textTransform: 'uppercase',
    letterSpacing: '0.05em',
    padding: '8px 12px 4px',
  },
  navItem: {
    display: 'flex',
    alignItems: 'center',
    gap: '12px',
    padding: '10px 12px',
    borderRadius: 'var(--radius-md)',
    fontSize: 'var(--font-size-sm)',
    fontWeight: 500,
    color: 'var(--color-text-secondary)',
    transition: 'all var(--transition-fast)',
    textDecoration: 'none',
  },
  navItemActive: {
    backgroundColor: 'var(--color-primary-subtle)',
    color: 'var(--color-primary)',
    fontWeight: 600,
  },
  navText: {
    flex: 1,
  },
  comingSoonBadge: {
    marginLeft: 'auto',
    fontSize: '10px',
  },
  accountArea: {
    padding: '16px',
    borderTop: '1px solid var(--color-border)',
    backgroundColor: 'var(--color-bg-subtle)',
    display: 'flex',
    flexDirection: 'column',
    gap: '12px',
  },
  userProfile: {
    display: 'flex',
    alignItems: 'center',
    gap: '10px',
    minWidth: 0,
  },
  avatar: {
    width: '32px',
    height: '32px',
    borderRadius: 'var(--radius-full)',
    backgroundColor: 'var(--color-primary)',
    color: 'var(--color-text-inverted)',
    fontSize: 'var(--font-size-xs)',
    fontWeight: 600,
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    flexShrink: 0,
  },
  userInfo: {
    display: 'flex',
    flexDirection: 'column',
    minWidth: 0,
    flex: 1,
  },
  userName: {
    fontSize: 'var(--font-size-xs)',
    fontWeight: 600,
    color: 'var(--color-text-primary)',
    overflow: 'hidden',
    textOverflow: 'ellipsis',
    whiteSpace: 'nowrap',
  },
  userEmail: {
    fontSize: '11px',
    color: 'var(--color-text-muted)',
    overflow: 'hidden',
    textOverflow: 'ellipsis',
    whiteSpace: 'nowrap',
  },
  signOutBtn: {
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    gap: '8px',
    padding: '8px 12px',
    borderRadius: 'var(--radius-md)',
    backgroundColor: 'var(--color-bg-surface)',
    border: '1px solid var(--color-border)',
    fontSize: 'var(--font-size-xs)',
    fontWeight: 500,
    color: 'var(--color-danger)',
    cursor: 'pointer',
    transition: 'all var(--transition-fast)',
  },
  mainWrapper: {
    flex: 1,
    display: 'flex',
    flexDirection: 'column',
    minWidth: 0,
  },
  topHeader: {
    height: '60px',
    backgroundColor: 'var(--color-bg-surface)',
    borderBottom: '1px solid var(--color-border)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'space-between',
    padding: '0 32px',
    position: 'sticky',
    top: 0,
    zIndex: 90,
  },
  headerLeft: {
    display: 'flex',
    alignItems: 'center',
    gap: '16px',
  },
  mobileMenuToggle: {
    display: 'none',
    padding: '6px',
    background: 'none',
    border: 'none',
    cursor: 'pointer',
    color: 'var(--color-text-secondary)',
  },
  pageHeaderTitle: {
    fontSize: 'var(--font-size-md)',
    fontWeight: 600,
    color: 'var(--color-text-primary)',
  },
  headerRight: {
    display: 'flex',
    alignItems: 'center',
    gap: '12px',
  },
  systemBadge: {
    display: 'flex',
    alignItems: 'center',
    gap: '6px',
    padding: '4px 10px',
    backgroundColor: 'var(--color-bg-subtle)',
    borderRadius: 'var(--radius-full)',
    border: '1px solid var(--color-border)',
  },
  systemStatusDot: {
    width: '6px',
    height: '6px',
    borderRadius: 'var(--radius-full)',
    backgroundColor: 'var(--color-success)',
  },
  systemStatusText: {
    fontSize: '11px',
    color: 'var(--color-text-secondary)',
    fontWeight: 500,
  },
  mainContent: {
    flex: 1,
    padding: '32px',
    maxWidth: '1200px',
    width: '100%',
    margin: '0 auto',
  },
  mobileBackdrop: {
    position: 'fixed',
    inset: 0,
    backgroundColor: 'rgba(15, 23, 42, 0.4)',
    zIndex: 99,
  },
};
