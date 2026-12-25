import React, { useEffect, useState } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import {
  Bell,
  Building2,
  Calendar,
  CreditCard,
  FileCheck2,
  FileText,
  LayoutDashboard,
  LogOut,
  Menu,
  Search,
  Settings,
  ShieldCheck,
  Users,
  X,
  type LucideIcon,
} from 'lucide-react';
import { MediLinkLogo } from '../brand/MediLinkLogo';
import { defaultRouteForRole, useAuthStore } from '../../store/authStore';
import { apiRequest } from '../../lib/api';
import type { NotificationDto, SystemRole } from '../../types/api';

interface NavItem {
  to: string;
  label: string;
  icon: LucideIcon;
}

const ROLE_LABELS: Record<SystemRole, string> = {
  PATIENT: 'Espace patient',
  DOCTOR: 'Espace praticien',
  SECRETARY: 'Poste secrétariat',
  CLINIC_ADMIN: 'Administration clinique',
  SUPER_ADMIN: 'Supervision réseau',
};

function navForRole(role: SystemRole): NavItem[] {
  switch (role) {
    case 'PATIENT':
      return [
        { to: '/patient', label: 'Tableau de bord', icon: LayoutDashboard },
        { to: '/recherche', label: 'Prendre rendez-vous', icon: Search },
        { to: '/dossiers', label: 'Dossier médical', icon: FileText },
        { to: '/ordonnances', label: 'Ordonnances', icon: FileCheck2 },
        { to: '/transactions', label: 'Paiements et reçus', icon: CreditCard },
        { to: '/parametres', label: 'Notifications et sécurité', icon: Settings },
      ];
    case 'DOCTOR':
      return [
        { to: '/medecin', label: 'Ma journée clinique', icon: LayoutDashboard },
        { to: '/agenda', label: 'Agenda interactif', icon: Calendar },
        { to: '/dossiers', label: 'Dossiers patients', icon: FileText },
        { to: '/ordonnances', label: 'Prescriptions', icon: FileCheck2 },
        { to: '/parametres', label: 'Notifications et sécurité', icon: Settings },
      ];
    case 'SECRETARY':
      return [
        { to: '/secretaire', label: 'Accueil et arrivées', icon: LayoutDashboard },
        { to: '/agenda', label: 'Agenda clinique', icon: Calendar },
        { to: '/recherche', label: 'Nouvelle réservation', icon: Search },
        { to: '/transactions', label: 'Encaissements et factures', icon: CreditCard },
        { to: '/parametres', label: 'Paramètres du compte', icon: Settings },
      ];
    case 'CLINIC_ADMIN':
      return [
        { to: '/admin-clinique', label: 'Pilotage clinique', icon: LayoutDashboard },
        { to: '/agenda', label: 'Occupation agendas', icon: Calendar },
        { to: '/administration', label: 'Personnel et modèles', icon: Users },
        { to: '/transactions', label: 'Transactions MAD', icon: CreditCard },
        { to: '/parametres', label: 'Sécurité et 2FA', icon: Settings },
      ];
    case 'SUPER_ADMIN':
      return [
        { to: '/super-admin', label: 'Réseau multi-cliniques', icon: Building2 },
        { to: '/administration', label: 'Annuaire et conformité', icon: ShieldCheck },
        { to: '/transactions', label: 'Flux financiers MAD', icon: CreditCard },
        { to: '/parametres', label: 'Sécurité et sessions', icon: Settings },
      ];
  }
}

export function WorkspaceLayout({
  title,
  subtitle,
  actions,
  children,
}: {
  title: string;
  subtitle?: string;
  actions?: React.ReactNode;
  children: React.ReactNode;
}) {
  const { user, clearSession } = useAuthStore();
  const navigate = useNavigate();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [unreadCount, setUnreadCount] = useState(0);

  useEffect(() => {
    if (!user) return;
    let active = true;
    const refreshUnread = () => {
      apiRequest<NotificationDto[]>('/api/v1/notifications')
        .then((list) => {
          if (active) {
            setUnreadCount(list.filter((n) => !n.readAt).length);
          }
        })
        .catch(() => {});
    };
    refreshUnread();
    const timer = window.setInterval(refreshUnread, 30_000);
    window.addEventListener('focus', refreshUnread);
    return () => {
      active = false;
      window.clearInterval(timer);
      window.removeEventListener('focus', refreshUnread);
    };
  }, [user]);

  if (!user) {
    return null;
  }

  const items = navForRole(user.primaryRole);
  const primaryClinic = user.clinicMemberships?.[0]?.clinicName;

  async function handleLogout() {
    try {
      await apiRequest('/api/v1/auth/logout', { method: 'POST' });
    } catch {
      // Ignore logout network error and clear local state
    }
    clearSession();
    navigate('/connexion');
  }

  return (
    <div className="min-h-screen bg-mist text-ink flex">
      {/* Desktop Sidebar */}
      <aside className="hidden lg:flex lg:w-64 lg:shrink-0 lg:flex-col bg-paper border-r border-rule">
        <div className="flex h-16 items-center justify-between px-6 border-b border-rule">
          <Link to="/" aria-label="Retour à l'accueil MediLink">
            <MediLinkLogo />
          </Link>
        </div>

        <div className="px-5 py-4 border-b border-rule">
          <p className="text-xs font-medium text-cobalt">{ROLE_LABELS[user.primaryRole]}</p>
          <p className="mt-0.5 text-sm font-semibold text-ink truncate">
            {user.primaryRole === 'DOCTOR' ? `Dr ${user.firstName} ${user.lastName}` : `${user.firstName} ${user.lastName}`}
          </p>
          {primaryClinic && (
            <p className="mt-0.5 text-xs text-muted truncate">{primaryClinic}</p>
          )}
        </div>

        <nav aria-label="Menu de travail" className="flex-1 px-3 py-4 space-y-1">
          {items.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                className={({ isActive }) =>
                  `flex items-center gap-3 rounded-control px-3 py-2.5 text-sm transition-colors duration-150 ${
                    isActive
                      ? 'bg-cobalt text-paper font-medium'
                      : 'text-ink hover:bg-mist'
                  }`
                }
              >
                <Icon className="h-4 w-4 shrink-0" strokeWidth={1.75} />
                <span>{item.label}</span>
              </NavLink>
            );
          })}
        </nav>

        <div className="p-3 border-t border-rule">
          <button
            type="button"
            onClick={handleLogout}
            className="flex w-full items-center gap-3 rounded-control px-3 py-2.5 text-sm text-muted transition-colors duration-150 hover:bg-mist hover:text-ink"
          >
            <LogOut className="h-4 w-4 shrink-0" strokeWidth={1.75} />
            <span>Se déconnecter</span>
          </button>
        </div>
      </aside>

      {/* Mobile Drawer */}
      {mobileOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden" role="dialog" aria-modal="true">
          <div
            className="fixed inset-0 bg-night/50"
            onClick={() => setMobileOpen(false)}
          />
          <div className="relative z-10 flex w-72 max-w-[85vw] flex-col bg-paper">
            <div className="flex h-16 items-center justify-between px-5 border-b border-rule">
              <MediLinkLogo />
              <button
                type="button"
                aria-label="Fermer la navigation"
                onClick={() => setMobileOpen(false)}
                className="h-10 w-10 inline-flex items-center justify-center rounded-control text-ink"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            <nav className="flex-1 px-3 py-4 space-y-1">
              {items.map((item) => {
                const Icon = item.icon;
                return (
                  <NavLink
                    key={item.to}
                    to={item.to}
                    onClick={() => setMobileOpen(false)}
                    className={({ isActive }) =>
                      `flex items-center gap-3 rounded-control px-3 py-3 text-sm ${
                        isActive ? 'bg-cobalt text-paper font-medium' : 'text-ink hover:bg-mist'
                      }`
                    }
                  >
                    <Icon className="h-4 w-4 shrink-0" strokeWidth={1.75} />
                    <span>{item.label}</span>
                  </NavLink>
                );
              })}
            </nav>
            <div className="p-3 border-t border-rule">
              <button
                type="button"
                onClick={handleLogout}
                className="flex w-full items-center gap-3 rounded-control px-3 py-3 text-sm text-ink hover:bg-mist"
              >
                <LogOut className="h-4 w-4" strokeWidth={1.75} />
                <span>Se déconnecter</span>
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Main Content Area */}
      <div className="flex-1 min-w-0 flex flex-col">
        <header className="sticky top-0 z-30 flex h-16 items-center justify-between gap-4 border-b border-rule bg-paper px-4 sm:px-8">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              aria-label="Ouvrir le menu"
              onClick={() => setMobileOpen(true)}
              className="inline-flex h-10 w-10 items-center justify-center rounded-control text-ink hover:bg-mist lg:hidden"
            >
              <Menu className="h-5 w-5" />
            </button>
            <Link
              to={defaultRouteForRole(user.primaryRole)}
              className="text-sm font-medium text-muted hover:text-ink truncate hidden sm:inline"
            >
              {ROLE_LABELS[user.primaryRole]}
            </Link>
          </div>

          <div className="flex items-center gap-3">
            <Link
              to="/parametres"
              aria-label="Notifications"
              className="relative inline-flex h-10 w-10 items-center justify-center rounded-control text-ink transition-colors duration-150 hover:bg-mist"
            >
              <Bell className="h-4 w-4" strokeWidth={1.75} />
              {unreadCount > 0 && (
                <span className="absolute top-1.5 right-1.5 inline-flex h-4 min-w-[16px] items-center justify-center rounded-full bg-cobalt px-1 text-[10px] font-semibold text-paper tabular-nums">
                  {unreadCount}
                </span>
              )}
            </Link>
          </div>
        </header>

        <main className="flex-1 px-4 py-6 sm:px-8 sm:py-8 max-w-[1440px] w-full mx-auto">
          <div className="mb-6 flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
            <div>
              <h1 className="text-2xl sm:text-3xl font-bold text-ink">{title}</h1>
              {subtitle && <p className="mt-1 text-sm text-muted">{subtitle}</p>}
            </div>
            {actions && <div className="flex flex-wrap items-center gap-2.5">{actions}</div>}
          </div>
          {children}
        </main>
      </div>
    </div>
  );
}
