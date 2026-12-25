import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { QRCodeSVG } from 'qrcode.react';
import {
  Bell,
  Download,
  KeyRound,
  Laptop,
  Plus,
  Search,
  ShieldCheck,
  Trash2,
} from 'lucide-react';
import { WorkspaceLayout } from '../components/layout/WorkspaceLayout';
import { DataStateView } from '../components/ui/DataStateView';
import { apiRequest, formatDateTimeFr } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import type { ClinicDto, NotificationDto, SystemRole } from '../types/api';

export function AdministrationPage() {
  const { user } = useAuthStore();
  const [clinics, setClinics] = useState<ClinicDto[]>([]);
  const [staff, setStaff] = useState<any[]>([]);
  const [templates, setTemplates] = useState<any[]>([]);
  const [clinicFilter, setClinicFilter] = useState('');
  const [roleFilter, setRoleFilter] = useState('');
  const [query, setQuery] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [showAddStaff, setShowAddStaff] = useState(false);
  const [newClinicId, setNewClinicId] = useState('');
  const [newRole, setNewRole] = useState<SystemRole>('DOCTOR');
  const [newFirst, setNewFirst] = useState('');
  const [newLast, setNewLast] = useState('');
  const [newEmail, setNewEmail] = useState('');
  const [newPassword, setNewPassword] = useState('MediLink2026!');
  const [newSpecialty, setNewSpecialty] = useState('Médecine générale');
  const [newLicense, setNewLicense] = useState('');

  const [tplLang, setTplLang] = useState('fr');
  const [tplChannel, setTplChannel] = useState('EMAIL');
  const [tplSubject, setTplSubject] = useState('Rappel de votre consultation MediLink');
  const [tplBody, setTplBody] = useState(
    'Bonjour {{patientName}}, rappel de votre rendez-vous avec {{doctorName}} ({{clinicName}}) le {{dateTime}}.'
  );

  async function loadAll() {
    setLoading(true);
    setError(null);
    try {
      const cid =
        clinicFilter ||
        (user?.primaryRole !== 'SUPER_ADMIN' ? user?.clinicMemberships?.[0]?.clinicId : '') ||
        '';
      const qs = cid ? `?clinicId=${cid}` : '';
      const [cl, st, tpls] = await Promise.all([
        apiRequest<ClinicDto[]>('/api/v1/public/clinics'),
        apiRequest<any[]>(`/api/v1/admin/staff${qs}`),
        apiRequest<any[]>(`/api/v1/notification-templates${qs}`),
      ]);
      setClinics(cl);
      setStaff(st);
      setTemplates(tpls);
      if (!newClinicId && cl.length > 0) {
        setNewClinicId(user?.clinicMemberships?.[0]?.clinicId || cl[0].id);
      }
    } catch (err: any) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadAll();
  }, [clinicFilter]);

  async function handleCreateStaff(e: React.FormEvent) {
    e.preventDefault();
    try {
      await apiRequest('/api/v1/admin/staff', {
        method: 'POST',
        body: JSON.stringify({
          clinicId: newClinicId,
          email: newEmail,
          password: newPassword,
          firstName: newFirst,
          lastName: newLast,
          role: newRole,
          specialtyCode: 'SPEC',
          specialtyName: newRole === 'DOCTOR' ? newSpecialty : null,
          licenseNumber: newRole === 'DOCTOR' ? newLicense : null,
        }),
      });
      setShowAddStaff(false);
      setNewFirst('');
      setNewLast('');
      setNewEmail('');
      loadAll();
    } catch (err: any) {
      alert(err.message);
    }
  }

  async function handleSaveTemplate(e: React.FormEvent) {
    e.preventDefault();
    try {
      await apiRequest('/api/v1/notification-templates', {
        method: 'POST',
        body: JSON.stringify({
          clinicId: user?.clinicMemberships?.[0]?.clinicId || null,
          templateCode: 'APPOINTMENT_REMINDER',
          channel: tplChannel,
          language: tplLang,
          subjectTemplate: tplSubject,
          bodyTemplate: tplBody,
        }),
      });
      loadAll();
    } catch (err: any) {
      alert(err.message);
    }
  }

  const visibleStaff = staff.filter((s) => {
    if (roleFilter && s.role !== roleFilter) return false;
    if (
      query &&
      !s.fullName.toLowerCase().includes(query.toLowerCase()) &&
      !s.specialtyName.toLowerCase().includes(query.toLowerCase())
    ) {
      return false;
    }
    return true;
  });

  return (
    <WorkspaceLayout
      title="Administration du personnel et des communications"
      subtitle="Organisation par établissement, spécialité et rôle, sans exposition d’aucune donnée clinique."
      actions={
        <button
          type="button"
          onClick={() => setShowAddStaff((v) => !v)}
          className="inline-flex h-10 items-center gap-2 rounded-control bg-cobalt px-4 text-sm font-medium text-paper hover:bg-deep"
        >
          <Plus className="h-4 w-4" />
          <span>Affecter un collaborateur</span>
        </button>
      }
    >
      {showAddStaff && (
        <form
          onSubmit={handleCreateStaff}
          className="mb-6 rounded-card border border-rule bg-paper p-6 space-y-4"
        >
          <h2 className="font-display text-lg font-bold text-ink">
            Nouveau compte professionnel (2FA activée automatiquement pour médecins et admins)
          </h2>
          <div className="grid gap-3 sm:grid-cols-3">
            <select
              value={newClinicId}
              onChange={(e) => setNewClinicId(e.target.value)}
              className="h-10 rounded-control border border-rule bg-paper px-3 text-sm"
            >
              {clinics.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </select>
            <select
              value={newRole}
              onChange={(e) => setNewRole(e.target.value as SystemRole)}
              className="h-10 rounded-control border border-rule bg-paper px-3 text-sm"
            >
              <option value="DOCTOR">Médecin</option>
              <option value="SECRETARY">Secrétaire</option>
              <option value="CLINIC_ADMIN">Administrateur clinique</option>
            </select>
            <input
              type="email"
              required
              placeholder="Adresse e-mail professionnelle"
              value={newEmail}
              onChange={(e) => setNewEmail(e.target.value)}
              className="h-10 rounded-control border border-rule px-3 text-sm"
            />
          </div>
          <div className="grid gap-3 sm:grid-cols-3">
            <input
              type="text"
              required
              placeholder="Prénom"
              value={newFirst}
              onChange={(e) => setNewFirst(e.target.value)}
              className="h-10 rounded-control border border-rule px-3 text-sm"
            />
            <input
              type="text"
              required
              placeholder="Nom"
              value={newLast}
              onChange={(e) => setNewLast(e.target.value)}
              className="h-10 rounded-control border border-rule px-3 text-sm"
            />
            <input
              type="password"
              required
              placeholder="Mot de passe initial"
              value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)}
              className="h-10 rounded-control border border-rule px-3 text-sm"
            />
          </div>
          {newRole === 'DOCTOR' && (
            <div className="grid gap-3 sm:grid-cols-2">
              <input
                type="text"
                placeholder="Spécialité médicale"
                value={newSpecialty}
                onChange={(e) => setNewSpecialty(e.target.value)}
                className="h-10 rounded-control border border-rule px-3 text-sm"
              />
              <input
                type="text"
                placeholder="Numéro d’Ordre (ex. ORD-MA-61200)"
                value={newLicense}
                onChange={(e) => setNewLicense(e.target.value)}
                className="h-10 rounded-control border border-rule px-3 text-sm"
              />
            </div>
          )}
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setShowAddStaff(false)}
              className="h-10 px-4 text-sm text-muted"
            >
              Annuler
            </button>
            <button
              type="submit"
              className="h-10 rounded-control bg-cobalt px-5 text-sm font-medium text-paper"
            >
              Enregistrer l’affectation
            </button>
          </div>
        </form>
      )}

      {/* Filtres personnel (WellNest / Medux 13-Administration) */}
      <div className="mb-5 rounded-card border border-rule bg-paper p-4 flex flex-wrap items-center gap-3">
        <div className="relative flex-1 min-w-[220px]">
          <Search className="absolute left-3 top-2.5 h-4 w-4 text-muted" />
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Rechercher un nom ou une spécialité…"
            className="h-9 w-full rounded-control border border-rule pl-9 pr-3 text-xs"
          />
        </div>

        {user?.primaryRole === 'SUPER_ADMIN' && (
          <select
            value={clinicFilter}
            onChange={(e) => setClinicFilter(e.target.value)}
            className="h-9 rounded-control border border-rule bg-paper px-3 text-xs"
          >
            <option value="">Tous les établissements</option>
            {clinics.map((c) => (
              <option key={c.id} value={c.id}>
                {c.name}
              </option>
            ))}
          </select>
        )}

        <select
          value={roleFilter}
          onChange={(e) => setRoleFilter(e.target.value)}
          className="h-9 rounded-control border border-rule bg-paper px-3 text-xs"
        >
          <option value="">Tous les rôles</option>
          <option value="DOCTOR">Médecins</option>
          <option value="SECRETARY">Secrétariat</option>
          <option value="CLINIC_ADMIN">Administrateurs</option>
        </select>
      </div>

      {loading || error ? (
        <DataStateView loading={loading} error={error} onRetry={loadAll} />
      ) : (
        <div className="space-y-8">
          <section className="rounded-card border border-rule bg-paper overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-rule bg-mist text-xs font-medium text-muted">
                  <tr>
                    <th className="px-6 py-3">Collaborateur</th>
                    <th className="px-4 py-3">Établissement</th>
                    <th className="px-4 py-3">Spécialité / Service</th>
                    <th className="px-4 py-3">Rôle</th>
                    <th className="px-6 py-3 text-right">Sécurité 2FA</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-rule">
                  {visibleStaff.map((member) => (
                    <tr key={member.membershipId} className="hover:bg-mist/50">
                      <td className="px-6 py-3.5">
                        <p className="font-semibold text-ink">{member.fullName}</p>
                        <p className="text-xs text-muted">{member.email}</p>
                      </td>
                      <td className="px-4 py-3.5 text-ink">{member.clinicName}</td>
                      <td className="px-4 py-3.5 text-muted">
                        {member.specialtyName}
                        {member.licenseNumber && !['—', ': ', '-'].includes(member.licenseNumber) && (
                          <span className="ml-1.5 font-mono text-xs">({member.licenseNumber})</span>
                        )}
                      </td>
                      <td className="px-4 py-3.5">
                        <span className="rounded-full bg-mist px-2.5 py-0.5 text-xs font-medium text-cobalt">
                          {member.role === 'CLINIC_ADMIN'
                            ? 'Admin clinique'
                            : member.role === 'SUPER_ADMIN'
                            ? 'Super-administrateur'
                            : member.role === 'DOCTOR'
                            ? 'Médecin'
                            : member.role === 'SECRETARY'
                            ? 'Secrétaire'
                            : 'Patient'}
                        </span>
                      </td>
                      <td className="px-6 py-3.5 text-right text-xs">
                        {member.twoFactorEnabled ? (
                          <span className="font-semibold text-status-ok">TOTP actif</span>
                        ) : (
                          <span className="text-muted">Standard</span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>

          {/* MODELES DE MESSAGES MULTILINGUES FR / AR / EN (Exigence E5) */}
          <section className="rounded-card border border-rule bg-paper p-6 grid gap-6 lg:grid-cols-12">
            <div className="lg:col-span-6 space-y-3">
              <h2 className="font-display text-lg font-bold text-ink">
                Modèles de rappels multilingues (Français, Arabe, Anglais)
              </h2>
              <div className="space-y-2.5 max-h-64 overflow-y-auto">
                {templates.map((t) => (
                  <div
                    key={t.id}
                    dir={t.language === 'ar' ? 'rtl' : 'ltr'}
                    className="rounded-control bg-mist p-3.5 text-xs space-y-1"
                  >
                    <p className="font-semibold text-cobalt">
                      [
                      {t.language === 'fr' ? 'Français' : t.language === 'ar' ? 'Arabe' : 'Anglais'} ·{' '}
                      {t.channel === 'EMAIL' ? 'E-mail' : t.channel === 'SMS' ? 'SMS' : 'Portail Web'}
                      ] {t.templateCode === 'APPOINTMENT_REMINDER' ? 'Rappel de consultation' : t.templateCode}
                    </p>
                    <p className="text-ink">{t.bodyTemplate}</p>
                  </div>
                ))}
              </div>
            </div>

            <form onSubmit={handleSaveTemplate} className="lg:col-span-6 space-y-3">
              <p className="text-sm font-semibold text-ink">
                Personnaliser un modèle pour l’établissement
              </p>
              <div className="grid grid-cols-2 gap-2.5">
                <select
                  value={tplLang}
                  onChange={(e) => setTplLang(e.target.value)}
                  className="h-9 rounded-control border border-rule bg-paper px-3 text-xs"
                >
                  <option value="fr">Français (FR)</option>
                  <option value="ar">Arabe (AR, RTL)</option>
                  <option value="en">Anglais (EN)</option>
                </select>
                <select
                  value={tplChannel}
                  onChange={(e) => setTplChannel(e.target.value)}
                  className="h-9 rounded-control border border-rule bg-paper px-3 text-xs"
                >
                  <option value="EMAIL">E-mail</option>
                  <option value="SMS">SMS</option>
                  <option value="WEB">Notification Web</option>
                </select>
              </div>
              <input
                type="text"
                value={tplSubject}
                onChange={(e) => setTplSubject(e.target.value)}
                placeholder="Objet du message"
                className="h-9 w-full rounded-control border border-rule px-3 text-xs"
              />
              <textarea
                rows={3}
                dir={tplLang === 'ar' ? 'rtl' : 'ltr'}
                value={tplBody}
                onChange={(e) => setTplBody(e.target.value)}
                className="w-full rounded-control border border-rule p-3 text-xs"
              />
              <button
                type="submit"
                className="h-9 rounded-control bg-cobalt px-4 text-xs font-semibold text-paper hover:bg-deep"
              >
                Enregistrer le modèle
              </button>
            </form>
          </section>
        </div>
      )}
    </WorkspaceLayout>
  );
}

export function SettingsAndNotificationsPage() {
  const { user, updateUser, clearSession } = useAuthStore();
  const navigate = useNavigate();

  const [section, setSection] = useState<'NOTIFICATIONS' | 'CHANNELS' | 'SECURITY' | 'PRIVACY'>(
    'NOTIFICATIONS'
  );
  const [notifications, setNotifications] = useState<NotificationDto[]>([]);
  const [sessions, setSessions] = useState<any[]>([]);

  const [phone, setPhone] = useState(user?.phone || '');
  const [notifyEmail, setNotifyEmail] = useState(user?.notifyEmail ?? true);
  const [notifySms, setNotifySms] = useState(user?.notifySms ?? true);
  const [notifyWeb, setNotifyWeb] = useState(user?.notifyWeb ?? true);
  const [preferredLanguage, setPreferredLanguage] = useState(user?.preferredLanguage || 'fr');
  const [savedNotice, setSavedNotice] = useState<string | null>(null);

  const [totpSetup, setTotpSetup] = useState<{
    totpSecretManual: string;
    totpProvisioningUri: string;
  } | null>(null);

  async function loadData() {
    try {
      const [notifs, sess] = await Promise.all([
        apiRequest<NotificationDto[]>('/api/v1/notifications'),
        apiRequest<any[]>('/api/v1/auth/sessions'),
      ]);
      setNotifications(notifs);
      setSessions(sess);
    } catch {
      // Ignore
    }
  }

  useEffect(() => {
    loadData();
  }, []);

  async function handleSavePreferences(e: React.FormEvent) {
    e.preventDefault();
    await apiRequest('/api/v1/patients/me/preferences', {
      method: 'PUT',
      body: JSON.stringify({
        phone,
        notifyEmail,
        notifySms,
        notifyWeb,
        preferredLanguage,
      }),
    });
    const refreshed = await apiRequest<any>('/api/v1/auth/me');
    updateUser(refreshed);
    setSavedNotice('Vos préférences de canaux ont été enregistrées.');
  }

  async function handleEnableTotp() {
    const res = await apiRequest<any>('/api/v1/auth/2fa/setup', { method: 'POST' });
    setTotpSetup(res);
    const refreshed = await apiRequest<any>('/api/v1/auth/me');
    updateUser(refreshed);
  }

  async function handleRevokeSession(id: string) {
    await apiRequest(`/api/v1/auth/sessions/${id}`, { method: 'DELETE' });
    loadData();
  }

  async function handleExportGdpr() {
    const archive = await apiRequest<any>('/api/v1/patients/me/export');
    const blob = new Blob([JSON.stringify(archive, null, 2)], {
      type: 'application/json;charset=utf-8',
    });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `medilink-export-donnees-${user?.id.slice(0, 8)}.json`;
    a.click();
    URL.revokeObjectURL(url);
  }

  async function handleEraseAccount() {
    if (
      !window.confirm(
        'Confirmez-vous l’anonymisation irréversible de votre compte personnel (droit à l’effacement loi 09-08 / RGPD) ?'
      )
    ) {
      return;
    }
    await apiRequest('/api/v1/patients/me/erasure', { method: 'POST' });
    clearSession();
    navigate('/');
  }

  return (
    <WorkspaceLayout
      title="Notifications et paramètres du compte"
      subtitle="Préférences de communication regroupées par canal et sécurité du compte séparée."
    >
      <div className="grid gap-6 lg:grid-cols-12 items-start">
        {/* Navigation secondaire verticale (Untitled UI / Account Settings 14-Notifications-Parametres) */}
        <aside className="lg:col-span-3 rounded-card border border-rule bg-paper p-3 space-y-1">
          <button
            type="button"
            onClick={() => setSection('NOTIFICATIONS')}
            className={`flex w-full items-center gap-2.5 rounded-control px-3 py-2.5 text-sm ${
              section === 'NOTIFICATIONS'
                ? 'bg-mist text-cobalt font-semibold'
                : 'text-ink hover:bg-mist'
            }`}
          >
            <Bell className="h-4 w-4" />
            <span>Centre de notifications</span>
          </button>

          <button
            type="button"
            onClick={() => setSection('CHANNELS')}
            className={`flex w-full items-center gap-2.5 rounded-control px-3 py-2.5 text-sm ${
              section === 'CHANNELS'
                ? 'bg-mist text-cobalt font-semibold'
                : 'text-ink hover:bg-mist'
            }`}
          >
            <Laptop className="h-4 w-4" />
            <span>Canaux et langue</span>
          </button>

          <button
            type="button"
            onClick={() => setSection('SECURITY')}
            className={`flex w-full items-center gap-2.5 rounded-control px-3 py-2.5 text-sm ${
              section === 'SECURITY'
                ? 'bg-mist text-cobalt font-semibold'
                : 'text-ink hover:bg-mist'
            }`}
          >
            <KeyRound className="h-4 w-4" />
            <span>Sécurité, 2FA et sessions</span>
          </button>

          {user?.primaryRole === 'PATIENT' && (
            <button
              type="button"
              onClick={() => setSection('PRIVACY')}
              className={`flex w-full items-center gap-2.5 rounded-control px-3 py-2.5 text-sm ${
                section === 'PRIVACY'
                  ? 'bg-mist text-cobalt font-semibold'
                  : 'text-ink hover:bg-mist'
              }`}
            >
              <ShieldCheck className="h-4 w-4" />
              <span>Droits loi 09-08 / RGPD</span>
            </button>
          )}
        </aside>

        {/* Contenu de la section active */}
        <section className="lg:col-span-9 rounded-card border border-rule bg-paper p-6 sm:p-8">
          {section === 'NOTIFICATIONS' && (
            <div className="space-y-4">
              <h2 className="font-display text-xl font-bold text-ink">
                Notifications reçues ({notifications.length})
              </h2>
              {notifications.length === 0 ? (
                <p className="text-sm text-muted">Aucune notification enregistrée.</p>
              ) : (
                <div className="divide-y divide-rule">
                  {notifications.map((n) => (
                    <div
                      key={n.id}
                      className="py-3.5 flex flex-col sm:flex-row sm:items-start sm:justify-between gap-3"
                    >
                      <div className="space-y-1">
                        <div className="flex items-center gap-2">
                          <span className="rounded bg-mist px-2 py-0.5 font-mono text-[11px] font-semibold text-cobalt">
                            {n.channel}
                          </span>
                          <p className="text-sm font-semibold text-ink">{n.title}</p>
                        </div>
                        <p className="text-sm text-muted">{n.content}</p>
                        {n.actionUrl && (
                          <div className="pt-1 flex flex-wrap gap-2">
                            <button
                              type="button"
                              onClick={() => navigate(n.actionUrl!)}
                              className="inline-flex h-8 items-center rounded-control bg-cobalt px-3 text-xs font-medium text-paper hover:bg-deep"
                            >
                              {n.actionUrl.startsWith('/confirmer-presence/')
                                ? 'Confirmer ma présence'
                                : n.actionUrl === '/medecin'
                                ? 'Voir la salle d’attente'
                                : n.actionUrl === '/transactions'
                                ? 'Voir mes reçus'
                                : 'Ouvrir'}
                            </button>
                          </div>
                        )}
                      </div>
                      <div className="text-left sm:text-right shrink-0 space-y-1">
                        <p className="font-mono text-xs text-muted tabular-nums">
                          {formatDateTimeFr(n.createdAt)}
                        </p>
                        {!n.readAt && (
                          <button
                            type="button"
                            onClick={async () => {
                              await apiRequest(`/api/v1/notifications/${n.id}/read`, {
                                method: 'PATCH',
                              });
                              loadData();
                            }}
                            className="text-xs font-medium text-cobalt hover:underline"
                          >
                            Marquer comme lu
                          </button>
                        )}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}

          {section === 'CHANNELS' && (
            <form onSubmit={handleSavePreferences} className="space-y-6">
              <div>
                <h2 className="font-display text-xl font-bold text-ink">
                  Préférences de notifications par canal
                </h2>
                <p className="mt-1 text-sm text-muted">
                  Choisissez les canaux utilisés pour vos rappels automatiques (J-2, J-1, H-2) et confirmations.
                </p>
              </div>

              {savedNotice && (
                <div className="rounded-control bg-status-ok-bg border border-status-ok p-3 text-xs text-status-ok">
                  {savedNotice}
                </div>
              )}

              <div className="divide-y divide-rule border-y border-rule">
                <label className="py-4 flex items-center justify-between gap-4 cursor-pointer">
                  <div>
                    <p className="text-sm font-semibold text-ink">Notifications par e-mail</p>
                    <p className="text-xs text-muted">
                      Confirmations de réservation, factures PDF et rappels détaillés.
                    </p>
                  </div>
                  <input
                    type="checkbox"
                    checked={notifyEmail}
                    onChange={(e) => setNotifyEmail(e.target.checked)}
                    className="h-5 w-5 rounded text-cobalt"
                  />
                </label>

                <label className="py-4 flex items-center justify-between gap-4 cursor-pointer">
                  <div>
                    <p className="text-sm font-semibold text-ink">Alertes SMS mobiles (simulées)</p>
                    <p className="text-xs text-muted">
                      Rappels courts H-2 et offres prioritaires de liste d’attente (10 min).
                    </p>
                  </div>
                  <input
                    type="checkbox"
                    checked={notifySms}
                    onChange={(e) => setNotifySms(e.target.checked)}
                    className="h-5 w-5 rounded text-cobalt"
                  />
                </label>

                <label className="py-4 flex items-center justify-between gap-4 cursor-pointer">
                  <div>
                    <p className="text-sm font-semibold text-ink">Notifications dans le portail Web</p>
                    <p className="text-xs text-muted">
                      Alertes en direct lors de l’ouverture de votre salle de téléconsultation.
                    </p>
                  </div>
                  <input
                    type="checkbox"
                    checked={notifyWeb}
                    onChange={(e) => setNotifyWeb(e.target.checked)}
                    className="h-5 w-5 rounded text-cobalt"
                  />
                </label>
              </div>

              <div className="grid gap-4 sm:grid-cols-2">
                <div>
                  <label className="block text-xs font-medium text-muted mb-1">
                    Téléphone de contact
                  </label>
                  <input
                    type="tel"
                    value={phone}
                    onChange={(e) => setPhone(e.target.value)}
                    className="h-10 w-full rounded-control border border-rule px-3 text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-muted mb-1">
                    Langue des communications
                  </label>
                  <select
                    value={preferredLanguage}
                    onChange={(e) => setPreferredLanguage(e.target.value)}
                    className="h-10 w-full rounded-control border border-rule bg-paper px-3 text-sm"
                  >
                    <option value="fr">Français</option>
                    <option value="ar">العربية (Arabe)</option>
                    <option value="en">English</option>
                  </select>
                </div>
              </div>

              <button
                type="submit"
                className="h-10 rounded-control bg-cobalt px-5 text-sm font-semibold text-paper hover:bg-deep"
              >
                Enregistrer mes préférences
              </button>
            </form>
          )}

          {section === 'SECURITY' && (
            <div className="space-y-8">
              <div>
                <h2 className="font-display text-xl font-bold text-ink break-words min-w-0">
                  Vérification à deux facteurs (TOTP RFC 6238)
                </h2>
                <p className="mt-1 text-sm text-muted">
                  Obligatoire pour les médecins et administrateurs, recommandée pour les patients.
                </p>

                <div className="mt-4 rounded-control bg-mist p-4 flex flex-wrap items-center justify-between gap-4">
                  <div>
                    <p className="text-sm font-semibold text-ink">
                      Statut actuel :{' '}
                      {user?.twoFactorEnabled ? 'Protection 2FA active' : 'Non activée'}
                    </p>
                    <p className="text-xs text-muted">
                      Compatible avec Google Authenticator, FreeOTP et Microsoft Authenticator.
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={handleEnableTotp}
                    className="h-9 rounded-control bg-cobalt px-4 text-xs font-semibold text-paper hover:bg-deep"
                  >
                    Afficher / Configurer ma clé TOTP
                  </button>
                </div>

                {totpSetup && (
                  <div className="mt-4 rounded-control border border-rule p-4 flex flex-col sm:flex-row items-center gap-5">
                    <QRCodeSVG value={totpSetup.totpProvisioningUri} size={112} fgColor="#101E38" />
                    <div className="text-xs space-y-1.5">
                      <p className="font-semibold text-ink">
                        Scannez ce QR code dans votre application d’authentification
                      </p>
                      <p className="text-ink">
                        Clé manuelle Base32 : <span className="font-mono">{totpSetup.totpSecretManual}</span>
                      </p>
                    </div>
                  </div>
                )}
              </div>

              {/* SESSIONS ACTIVES ET REVOCATION A DISTANCE (Exigence A5) */}
              <div className="pt-6 border-t border-rule">
                <h3 className="font-display text-lg font-bold text-ink">
                  Sessions actives et appareils connectés ({sessions.length})
                </h3>
                <p className="text-xs text-muted">
                  Déconnectez à distance tout appareil que vous ne reconnaissez pas.
                </p>

                <div className="mt-4 divide-y divide-rule">
                  {sessions.map((s) => (
                    <div
                      key={s.id}
                      className="py-3 flex flex-wrap items-center justify-between gap-3 text-sm"
                    >
                      <div>
                        <p className="font-medium text-ink">
                          {s.deviceLabel}{' '}
                          {s.current && (
                            <span className="ml-1.5 rounded-full bg-status-ok-bg px-2 py-0.5 text-xs text-status-ok">
                              Session courante
                            </span>
                          )}
                          {s.unusualLogin && (
                            <span className="ml-1.5 rounded-full bg-status-warn-bg px-2 py-0.5 text-xs text-status-warn">
                              Nouvelle IP détectée
                            </span>
                          )}
                        </p>
                        <p className="text-xs text-muted tabular-nums">
                          IP <span className="font-mono">{s.ipAddress}</span>, activité : {formatDateTimeFr(s.lastActiveAt)}
                        </p>
                      </div>
                      {s.revoked ? (
                        <span className="text-xs text-muted">Révoquée</span>
                      ) : (
                        <button
                          type="button"
                          onClick={() => handleRevokeSession(s.id)}
                          className="inline-flex h-8 items-center gap-1 rounded-control border border-rule px-3 text-xs font-medium text-status-danger hover:bg-status-danger-bg"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                          <span>Déconnecter</span>
                        </button>
                      )}
                    </div>
                  ))}
                </div>
              </div>
            </div>
          )}

          {section === 'PRIVACY' && (
            <div className="space-y-6">
              <div>
                <h2 className="font-display text-xl font-bold text-ink">
                  Portabilité et droit à l’effacement (Loi 09-08 & RGPD, A6)
                </h2>
                <p className="mt-1 text-sm text-muted">
                  Téléchargez une archive structurée complète de vos données personnelles et médicales ou demandez l’anonymisation de votre compte.
                </p>
              </div>

              <div className="rounded-control bg-mist p-5 flex flex-wrap items-center justify-between gap-4">
                <div>
                  <p className="text-sm font-semibold text-ink">
                    Exporter mes données personnelles (JSON structuré)
                  </p>
                  <p className="text-xs text-muted">
                    Inclut votre profil, proches, consentements, synthèse médicale et journal d’accès.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={handleExportGdpr}
                  className="inline-flex h-10 items-center gap-2 rounded-control bg-cobalt px-4 text-xs font-semibold text-paper hover:bg-deep"
                >
                  <Download className="h-4 w-4" />
                  <span>Télécharger mon archive</span>
                </button>
              </div>

              <div className="rounded-control border border-status-danger bg-status-danger-bg p-5 flex flex-wrap items-center justify-between gap-4">
                <div className="max-w-lg">
                  <p className="text-sm font-bold text-status-danger">
                    Exercer mon droit à l’effacement
                  </p>
                  <p className="mt-0.5 text-xs text-ink">
                    Votre identité sera immédiatement anonymisée et toutes vos sessions seront fermées, sous réserve des obligations légales de conservation comptable anonymisée.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={handleEraseAccount}
                  className="h-10 rounded-control bg-status-danger px-4 text-xs font-semibold text-paper"
                >
                  Anonymiser et clôturer
                </button>
              </div>
            </div>
          )}
        </section>
      </div>
    </WorkspaceLayout>
  );
}
