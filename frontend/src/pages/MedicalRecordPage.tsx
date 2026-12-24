import React, { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import {
  AlertTriangle,
  Download,
  FilePlus2,
  Lock,
  ShieldAlert,
  Upload,
} from 'lucide-react';
import { WorkspaceLayout } from '../components/layout/WorkspaceLayout';
import { DataStateView } from '../components/ui/DataStateView';
import { apiDownloadBlob, apiRequest, formatDateTimeFr } from '../lib/api';
import { useAuthStore } from '../store/authStore';
import type { AppointmentDto, ClinicDto, MedicalRecordDto } from '../types/api';

const MASKABLE_SECTIONS = [
  { code: 'FAMILY_HISTORY', label: 'Antécédents familiaux' },
  { code: 'SURGICAL_HISTORY', label: 'Antécédents chirurgicaux' },
  { code: 'CHRONIC_CONDITIONS', label: 'Pathologies chroniques' },
  { code: 'CONSULTATION_NOTES', label: 'Notes de consultation' },
];

export function MedicalRecordPage() {
  const { patientId: routePatientId } = useParams<{ patientId?: string }>();
  const { user } = useAuthStore();

  const [selectedPatientId, setSelectedPatientId] = useState<string>(
    routePatientId || (user?.primaryRole === 'PATIENT' ? user.id : '')
  );
  const [doctorPatients, setDoctorPatients] = useState<{ id: string; name: string }[]>([]);
  const [manualPatientId, setManualPatientId] = useState('');

  const [record, setRecord] = useState<MedicalRecordDto | null>(null);
  const [clinics, setClinics] = useState<ClinicDto[]>([]);
  const [consents, setConsents] = useState<any[]>([]);
  const [loading, setLoading] = useState(false);
  const [accessDeniedForBreakGlass, setAccessDeniedForBreakGlass] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // Doctor forms
  const [editMode, setEditMode] = useState(false);
  const [bloodGroup, setBloodGroup] = useState('');
  const [allergies, setAllergies] = useState('');
  const [chronic, setChronic] = useState('');
  const [treatments, setTreatments] = useState('');
  const [vaccines, setVaccines] = useState('');

  const [chiefComplaint, setChiefComplaint] = useState('');
  const [observations, setObservations] = useState('');
  const [diagnosis, setDiagnosis] = useState('');
  const [ta, setTa] = useState('120/80 mmHg');
  const [fc, setFc] = useState('72 bpm');
  const [temp, setTemp] = useState('36.8 °C');

  const [breakGlassJustification, setBreakGlassJustification] = useState('');

  // Patient consent form
  const [consentClinicId, setConsentClinicId] = useState('');
  const [maskedSet, setMaskedSet] = useState<string[]>([]);

  // Document upload
  const [docTitle, setDocTitle] = useState('');
  const [docCategory, setDocCategory] = useState('ANALYSE_BIOLOGIQUE');
  const [uploading, setUploading] = useState(false);

  useEffect(() => {
    apiRequest<ClinicDto[]>('/api/v1/public/clinics')
      .then((cl) => {
        setClinics(cl);
        if (cl.length > 0) setConsentClinicId(cl[0].id);
      })
      .catch(() => {});

    if (user?.primaryRole === 'DOCTOR') {
      apiRequest<AppointmentDto[]>('/api/v1/appointments')
        .then((appts) => {
          const map = new Map<string, string>();
          appts.forEach((a) => map.set(a.patientUserId, a.patientName));
          const arr = Array.from(map.entries()).map(([id, name]) => ({ id, name }));
          setDoctorPatients(arr);
          if (!routePatientId && arr.length > 0) {
            setSelectedPatientId(arr[0].id);
          }
        })
        .catch(() => {});
    } else if (user?.primaryRole === 'PATIENT') {
      setSelectedPatientId(user.id);
      apiRequest<any[]>('/api/v1/patients/me/consents').then(setConsents).catch(() => {});
    }
  }, [user, routePatientId]);

  async function loadRecord(pid: string) {
    if (!pid) return;
    setLoading(true);
    setError(null);
    setAccessDeniedForBreakGlass(false);
    try {
      const data = await apiRequest<MedicalRecordDto>(`/api/v1/ehr/patients/${pid}`);
      setRecord(data);
      setBloodGroup(data.bloodGroup || '');
      setAllergies(data.allergies || '');
      setChronic(data.chronicConditions || '');
      setTreatments(data.ongoingTreatments || '');
      setVaccines(data.vaccines || '');
    } catch (err: any) {
      setRecord(null);
      if (err.status === 403 && user?.primaryRole === 'DOCTOR') {
        setAccessDeniedForBreakGlass(true);
      }
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    if (selectedPatientId) {
      loadRecord(selectedPatientId);
    }
  }, [selectedPatientId]);

  async function handleSaveSummary(e: React.FormEvent) {
    e.preventDefault();
    if (!selectedPatientId) return;
    try {
      const updated = await apiRequest<MedicalRecordDto>(
        `/api/v1/ehr/patients/${selectedPatientId}`,
        {
          method: 'PUT',
          body: JSON.stringify({
            originClinicId: user?.clinicMemberships?.[0]?.clinicId,
            bloodGroup,
            allergies,
            chronicConditions: chronic,
            ongoingTreatments: treatments,
            vaccines,
          }),
        }
      );
      setRecord(updated);
      setEditMode(false);
    } catch (err: any) {
      alert(err.message);
    }
  }

  async function handleAddNote(e: React.FormEvent) {
    e.preventDefault();
    if (!selectedPatientId) return;
    const clinicId = user?.clinicMemberships?.[0]?.clinicId || clinics[0]?.id;
    if (!clinicId) return;
    try {
      await apiRequest(`/api/v1/ehr/patients/${selectedPatientId}/notes`, {
        method: 'POST',
        body: JSON.stringify({
          clinicId,
          chiefComplaint,
          clinicalObservations: observations,
          diagnosis,
          vitalsJson: JSON.stringify({ ta, fc, temp }),
        }),
      });
      setChiefComplaint('');
      setObservations('');
      setDiagnosis('');
      loadRecord(selectedPatientId);
    } catch (err: any) {
      alert(err.message);
    }
  }

  async function handleBreakGlass(e: React.FormEvent) {
    e.preventDefault();
    if (!selectedPatientId) return;
    const clinicId = user?.clinicMemberships?.[0]?.clinicId || clinics[0]?.id;
    try {
      await apiRequest(`/api/v1/ehr/patients/${selectedPatientId}/break-glass`, {
        method: 'POST',
        body: JSON.stringify({
          clinicId,
          justification: breakGlassJustification,
        }),
      });
      setBreakGlassJustification('');
      loadRecord(selectedPatientId);
    } catch (err: any) {
      alert(err.message);
    }
  }

  async function handleGrantConsent(granted: boolean) {
    try {
      await apiRequest('/api/v1/patients/me/consents', {
        method: 'POST',
        body: JSON.stringify({
          consentType: 'CROSS_CLINIC_SHARING',
          targetClinicId: consentClinicId || null,
          granted,
          maskedSections: maskedSet.join(','),
        }),
      });
      const list = await apiRequest<any[]>('/api/v1/patients/me/consents');
      setConsents(list);
    } catch (err: any) {
      alert(err.message);
    }
  }

  async function handleDocumentUpload(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file || !selectedPatientId) return;
    setUploading(true);
    try {
      const fd = new FormData();
      fd.append('patientUserId', selectedPatientId);
      if (user?.clinicMemberships?.[0]?.clinicId) {
        fd.append('clinicId', user.clinicMemberships[0].clinicId);
      }
      fd.append('category', docCategory);
      fd.append('title', docTitle || file.name);
      fd.append('file', file);
      await apiRequest('/api/v1/documents/upload', {
        method: 'POST',
        body: fd,
      });
      setDocTitle('');
      loadRecord(selectedPatientId);
    } catch (err: any) {
      alert(err.message);
    } finally {
      setUploading(false);
      e.target.value = '';
    }
  }

  const VITALS_LABELS: Record<string, string> = {
    ta: 'Tension artérielle',
    fc: 'Fréquence cardiaque',
    temp: 'Température',
    spo2: 'Saturation SpO₂',
    poids: 'Poids',
  };
  let parsedVitals: Record<string, string> = {};
  if (record?.lastVitalsJson) {
    try {
      parsedVitals = JSON.parse(record.lastVitalsJson);
    } catch {
      parsedVitals = {};
    }
  }

  return (
    <WorkspaceLayout
      title="Dossier médical électronique"
      subtitle="Données cliniques chiffrées au repos (AES-256-GCM), séparation des antécédents et observations du jour."
    >
      {/* SELECTEUR DE PATIENT POUR LE MEDECIN */}
      {user?.primaryRole === 'DOCTOR' && (
        <div className="mb-6 rounded-card border border-rule bg-paper p-4 flex flex-wrap items-end gap-3">
          <div className="min-w-[240px] flex-1">
            <label htmlFor="ehr-pat-sel" className="block text-xs font-medium text-muted mb-1">
              Patients suivis
            </label>
            <select
              id="ehr-pat-sel"
              value={selectedPatientId}
              onChange={(e) => setSelectedPatientId(e.target.value)}
              className="h-10 w-full rounded-control border border-rule bg-paper px-3 text-sm"
            >
              <option value="">Choisir un patient…</option>
              {doctorPatients.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name}
                </option>
              ))}
            </select>
          </div>

          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (manualPatientId.trim()) setSelectedPatientId(manualPatientId.trim());
            }}
            className="flex items-end gap-2"
          >
            <div>
              <label htmlFor="ehr-uuid" className="block text-xs font-medium text-muted mb-1">
                Identifiant patient inter-clinique (UUID)
              </label>
              <input
                id="ehr-uuid"
                type="text"
                value={manualPatientId}
                onChange={(e) => setManualPatientId(e.target.value)}
                placeholder="UUID pour accès ou urgence…"
                className="h-10 w-56 rounded-control border border-rule px-3 font-mono text-xs"
              />
            </div>
            <button
              type="submit"
              className="h-10 rounded-control border border-rule px-3.5 text-xs font-medium text-ink hover:bg-mist"
            >
              Consulter
            </button>
          </form>
        </div>
      )}

      {/* PROCEDURE D'URGENCE « BRIS DE GLACE » SI DOSSIER D'UN AUTRE ETABLISSEMENT SANS CONSENTEMENT (Exigence D7) */}
      {accessDeniedForBreakGlass && (
        <form
          onSubmit={handleBreakGlass}
          className="mb-6 rounded-card border border-status-danger bg-status-danger-bg p-6 space-y-4 text-status-danger"
        >
          <div className="flex items-start gap-3">
            <ShieldAlert className="mt-0.5 h-6 w-6 shrink-0" />
            <div>
              <h2 className="font-display text-lg font-bold">
                Dossier protégé par cloisonnement inter-établissements
              </h2>
              <p className="mt-1 text-sm">{error}</p>
            </div>
          </div>

          <div className="rounded-control bg-paper p-4 text-ink space-y-3">
            <label className="block text-xs font-semibold text-ink">
              Accès exceptionnel « Bris de glace » (urgence vitale, durée 4 h, alerte immédiate à l’administrateur et au patient)
            </label>
            <textarea
              rows={2}
              required
              minLength={15}
              value={breakGlassJustification}
              onChange={(e) => setBreakGlassJustification(e.target.value)}
              placeholder="Saisissez la justification clinique précise (15 caractères minimum)…"
              className="w-full rounded-control border border-rule p-3 text-sm"
            />
            <button
              type="submit"
              className="h-10 rounded-control bg-status-danger px-4 text-xs font-semibold text-paper"
            >
              Déclencher l’accès d’urgence tracé
            </button>
          </div>
        </form>
      )}

      {loading ? (
        <DataStateView loading />
      ) : error && !accessDeniedForBreakGlass ? (
        <DataStateView error={error} />
      ) : !record ? (
        <DataStateView
          empty
          emptyTitle="Sélectionnez un dossier patient"
          emptyDescription="Choisissez un patient dans la liste ci-dessus pour afficher sa synthèse clinique."
        />
      ) : (
        <div className="space-y-6">
          {/* BANDEAU IDENTITE & ALERTES CLINIQUES CRITIQUES (GUIDE.md 08-Dossier-Medical CharmHealth) */}
          <section className="rounded-card border border-rule bg-paper p-6 space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <h2 className="font-display text-2xl font-bold text-ink">{record.patientName}</h2>
                <p className="text-xs text-muted">
                  Groupe sanguin :{' '}
                  <span className="font-semibold text-ink">{record.bloodGroup || 'Non renseigné'}</span>
                  {', '}Dernière mise à jour : {formatDateTimeFr(record.updatedAt)}
                </p>
              </div>
              {record.emergencyAccessActive && (
                <span className="rounded-full bg-status-danger-bg px-3 py-1 text-xs font-bold text-status-danger">
                  Session sous procédure Bris de glace
                </span>
              )}
              {user?.primaryRole === 'DOCTOR' && (
                <button
                  type="button"
                  onClick={() => setEditMode((v) => !v)}
                  className="h-9 rounded-control border border-rule px-3.5 text-xs font-medium text-ink hover:bg-mist"
                >
                  {editMode ? 'Fermer l’édition' : 'Modifier les antécédents'}
                </button>
              )}
            </div>

            <div className="rounded-control border border-status-warn bg-status-warn-bg p-4 flex items-start gap-3">
              <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-status-warn" />
              <div className="text-sm">
                <p className="font-bold text-status-warn">
                  Alertes cliniques et allergies déclarées
                </p>
                <p className="mt-0.5 text-ink font-medium">
                  {record.allergies || 'Aucune allergie médicamenteuse connue enregistrée.'}
                </p>
              </div>
            </div>

            {/* Constantes vitales (Vitals) */}
            {Object.keys(parsedVitals).length > 0 && (
              <dl className="grid grid-cols-2 sm:grid-cols-5 gap-3 pt-2">
                {Object.entries(parsedVitals).map(([k, v]) => (
                  <div key={k} className="rounded-control bg-mist px-3.5 py-2.5">
                    <dt className="text-xs font-medium text-muted">
                      {VITALS_LABELS[k.toLowerCase()] || k}
                    </dt>
                    <dd className="mt-0.5 font-mono text-sm font-bold text-ink tabular-nums">
                      {v}
                    </dd>
                  </div>
                ))}
              </dl>
            )}
          </section>

          {editMode && user?.primaryRole === 'DOCTOR' && (
            <form
              onSubmit={handleSaveSummary}
              className="rounded-card border border-rule bg-paper p-6 space-y-4"
            >
              <h3 className="font-display text-lg font-bold text-ink">
                Mise à jour de la synthèse permanente
              </h3>
              <div className="grid gap-4 sm:grid-cols-2">
                <div>
                  <label className="block text-xs font-medium text-muted mb-1">Groupe sanguin</label>
                  <input
                    type="text"
                    value={bloodGroup}
                    onChange={(e) => setBloodGroup(e.target.value)}
                    className="h-10 w-full rounded-control border border-rule px-3 text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-muted mb-1">
                    Allergies connues (vérifiées lors des prescriptions)
                  </label>
                  <input
                    type="text"
                    value={allergies}
                    onChange={(e) => setAllergies(e.target.value)}
                    className="h-10 w-full rounded-control border border-rule px-3 text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-muted mb-1">
                    Pathologies chroniques / Antécédents
                  </label>
                  <textarea
                    rows={2}
                    value={chronic}
                    onChange={(e) => setChronic(e.target.value)}
                    className="w-full rounded-control border border-rule p-2.5 text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-muted mb-1">
                    Traitements au long cours
                  </label>
                  <textarea
                    rows={2}
                    value={treatments}
                    onChange={(e) => setTreatments(e.target.value)}
                    className="w-full rounded-control border border-rule p-2.5 text-sm"
                  />
                </div>
              </div>
              <div>
                <label className="block text-xs font-medium text-muted mb-1">Vaccins</label>
                <input
                  type="text"
                  value={vaccines}
                  onChange={(e) => setVaccines(e.target.value)}
                  className="h-10 w-full rounded-control border border-rule px-3 text-sm"
                />
              </div>
              <button
                type="submit"
                className="h-10 rounded-control bg-cobalt px-5 text-sm font-medium text-paper hover:bg-deep"
              >
                Chiffrer et enregistrer
              </button>
            </form>
          )}

          {/* SEPARATION STRICTE : VOLET ANTECEDENTS (GAUCHE) VS OBSERVATIONS DU JOUR & NOTES SOAP (DROITE) */}
          <div className="grid gap-6 lg:grid-cols-12 items-start">
            <section className="lg:col-span-5 space-y-6">
              <div className="rounded-card border border-rule bg-paper p-6 space-y-4">
                <h3 className="font-display text-lg font-bold text-ink">
                  Antécédents et terrain médical
                </h3>
                <dl className="space-y-3 text-sm">
                  <div>
                    <dt className="text-xs font-semibold text-muted">Pathologies chroniques</dt>
                    <dd className="mt-0.5 text-ink">{record.chronicConditions || 'Aucune'}</dd>
                  </div>
                  <div className="pt-2 border-t border-rule">
                    <dt className="text-xs font-semibold text-muted">Traitements en cours</dt>
                    <dd className="mt-0.5 text-ink">{record.ongoingTreatments || 'Aucun'}</dd>
                  </div>
                  <div className="pt-2 border-t border-rule">
                    <dt className="text-xs font-semibold text-muted">Antécédents chirurgicaux</dt>
                    <dd className="mt-0.5 text-ink">{record.surgicalHistory || 'Aucun'}</dd>
                  </div>
                  <div className="pt-2 border-t border-rule">
                    <dt className="text-xs font-semibold text-muted">Antécédents familiaux</dt>
                    <dd className="mt-0.5 text-ink">{record.familyHistory || 'Non renseignés'}</dd>
                  </div>
                  <div className="pt-2 border-t border-rule">
                    <dt className="text-xs font-semibold text-muted">Statut vaccinal</dt>
                    <dd className="mt-0.5 text-ink">{record.vaccines || 'Non renseigné'}</dd>
                  </div>
                </dl>
              </div>

              {/* DOCUMENTS MEDICAUX PROTEGES (Exigence D5) */}
              <div className="rounded-card border border-rule bg-paper p-6 space-y-4">
                <h3 className="font-display text-lg font-bold text-ink">
                  Analyses et comptes rendus ({record.documents.length})
                </h3>

                <div className="rounded-control bg-mist p-3.5 space-y-2.5">
                  <div className="grid gap-2 sm:grid-cols-2">
                    <input
                      type="text"
                      placeholder="Titre du document"
                      value={docTitle}
                      onChange={(e) => setDocTitle(e.target.value)}
                      className="h-9 rounded-control border border-rule bg-paper px-2.5 text-xs"
                    />
                    <select
                      value={docCategory}
                      onChange={(e) => setDocCategory(e.target.value)}
                      className="h-9 rounded-control border border-rule bg-paper px-2.5 text-xs"
                    >
                      <option value="ANALYSE_BIOLOGIQUE">Analyse biologique</option>
                      <option value="COMPTE_RENDU">Compte rendu clinique</option>
                      <option value="COURRIER_CONFRERE">Courrier médical</option>
                    </select>
                  </div>
                  <label className="inline-flex h-9 w-full items-center justify-center gap-2 rounded-control bg-cobalt px-3 text-xs font-medium text-paper hover:bg-deep cursor-pointer">
                    <Upload className="h-3.5 w-3.5" />
                    <span>{uploading ? 'Vérification binaire…' : 'Déposer un PDF / PNG / JPEG'}</span>
                    <input
                      type="file"
                      accept=".pdf,.png,.jpg,.jpeg"
                      disabled={uploading}
                      onChange={handleDocumentUpload}
                      className="sr-only"
                    />
                  </label>
                </div>

                <div className="divide-y divide-rule text-xs">
                  {record.documents.map((doc) => (
                    <div key={doc.id} className="py-2.5 flex items-center justify-between gap-2">
                      <div className="min-w-0">
                        <p className="font-semibold text-ink truncate">{doc.title}</p>
                        <p className="text-muted">
                          {doc.category}, {Math.round(doc.sizeBytes / 1024)} Ko
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() =>
                          apiDownloadBlob(
                            `/api/v1/documents/${doc.id}/download`,
                            doc.originalFilename
                          )
                        }
                        className="inline-flex h-8 items-center gap-1 rounded-control border border-rule px-2.5 font-medium text-ink hover:bg-mist shrink-0"
                      >
                        <Download className="h-3.5 w-3.5" />
                        <span>Ouvrir</span>
                      </button>
                    </div>
                  ))}
                  {record.documents.length === 0 && (
                    <p className="py-2 text-muted">Aucun fichier médical déposé.</p>
                  )}
                </div>
              </div>
            </section>

            {/* NOTES CLINIQUES CHRONOLOGIQUES + CONSENTEMENT INTER-ETABLISSEMENTS */}
            <section className="lg:col-span-7 space-y-6">
              {user?.primaryRole === 'DOCTOR' && (
                <form
                  onSubmit={handleAddNote}
                  className="rounded-card border border-rule bg-paper p-6 space-y-4"
                >
                  <div className="flex items-center gap-2">
                    <FilePlus2 className="h-4 w-4 text-cobalt" />
                    <h3 className="font-display text-lg font-bold text-ink">
                      Nouvelle observation clinique du jour
                    </h3>
                  </div>

                  <div className="grid gap-3 sm:grid-cols-3">
                    <div>
                      <label className="block text-xs text-muted mb-1">Tension artérielle</label>
                      <input
                        type="text"
                        value={ta}
                        onChange={(e) => setTa(e.target.value)}
                        className="h-9 w-full rounded-control border border-rule px-2.5 font-mono text-xs"
                      />
                    </div>
                    <div>
                      <label className="block text-xs text-muted mb-1">Fréquence cardiaque</label>
                      <input
                        type="text"
                        value={fc}
                        onChange={(e) => setFc(e.target.value)}
                        className="h-9 w-full rounded-control border border-rule px-2.5 font-mono text-xs"
                      />
                    </div>
                    <div>
                      <label className="block text-xs text-muted mb-1">Température</label>
                      <input
                        type="text"
                        value={temp}
                        onChange={(e) => setTemp(e.target.value)}
                        className="h-9 w-full rounded-control border border-rule px-2.5 font-mono text-xs"
                      />
                    </div>
                  </div>

                  <div>
                    <label className="block text-xs font-medium text-muted mb-1">
                      Motif principal (Subjective / Chief Complaint)
                    </label>
                    <input
                      type="text"
                      required
                      value={chiefComplaint}
                      onChange={(e) => setChiefComplaint(e.target.value)}
                      className="h-10 w-full rounded-control border border-rule px-3 text-sm"
                    />
                  </div>

                  <div>
                    <label className="block text-xs font-medium text-muted mb-1">
                      Examen et observations cliniques
                    </label>
                    <textarea
                      rows={3}
                      required
                      value={observations}
                      onChange={(e) => setObservations(e.target.value)}
                      className="w-full rounded-control border border-rule p-3 text-sm"
                    />
                  </div>

                  <div>
                    <label className="block text-xs font-medium text-muted mb-1">
                      Conclusion diagnostique et plan de soin
                    </label>
                    <input
                      type="text"
                      value={diagnosis}
                      onChange={(e) => setDiagnosis(e.target.value)}
                      className="h-10 w-full rounded-control border border-rule px-3 text-sm"
                    />
                  </div>

                  <button
                    type="submit"
                    className="h-10 rounded-control bg-cobalt px-5 text-sm font-semibold text-paper hover:bg-deep"
                  >
                    Signer et archiver l’observation
                  </button>
                </form>
              )}

              {/* CONTROLE DU CONSENTEMENT INTER-ETABLISSEMENTS PAR LE PATIENT (Exigence D2) */}
              {user?.primaryRole === 'PATIENT' && (
                <div className="rounded-card border border-rule bg-paper p-6 space-y-4">
                  <div className="flex items-center gap-2">
                    <Lock className="h-4 w-4 text-cobalt" />
                    <h3 className="font-display text-lg font-bold text-ink">
                      Partage inter-établissements et masquage de rubriques
                    </h3>
                  </div>
                  <p className="text-xs text-muted">
                    Autorisez ou révoquez la lecture de votre dossier par une autre clinique du réseau MediLink et masquez les rubriques de votre choix.
                  </p>

                  <div className="grid gap-3 sm:grid-cols-2">
                    <div>
                      <label className="block text-xs font-medium text-muted mb-1">
                        Établissement bénéficiaire
                      </label>
                      <select
                        value={consentClinicId}
                        onChange={(e) => setConsentClinicId(e.target.value)}
                        className="h-10 w-full rounded-control border border-rule bg-paper px-3 text-sm"
                      >
                        {clinics.map((c) => (
                          <option key={c.id} value={c.id}>
                            {c.name} ({c.city})
                          </option>
                        ))}
                      </select>
                    </div>
                    <div>
                      <span className="block text-xs font-medium text-muted mb-1">
                        Rubriques à masquer
                      </span>
                      <div className="grid grid-cols-2 gap-1.5 text-xs">
                        {MASKABLE_SECTIONS.map((sec) => (
                          <label key={sec.code} className="inline-flex items-center gap-1.5">
                            <input
                              type="checkbox"
                              checked={maskedSet.includes(sec.code)}
                              onChange={(e) =>
                                setMaskedSet((prev) =>
                                  e.target.checked
                                    ? [...prev, sec.code]
                                    : prev.filter((x) => x !== sec.code)
                                )
                              }
                            />
                            <span>{sec.label}</span>
                          </label>
                        ))}
                      </div>
                    </div>
                  </div>

                  <div className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      onClick={() => handleGrantConsent(true)}
                      className="h-9 rounded-control bg-cobalt px-4 text-xs font-medium text-paper hover:bg-deep"
                    >
                      Accorder le partage
                    </button>
                    <button
                      type="button"
                      onClick={() => handleGrantConsent(false)}
                      className="h-9 rounded-control border border-rule px-4 text-xs font-medium text-ink hover:bg-mist"
                    >
                      Révoquer pour cette clinique
                    </button>
                  </div>

                  {consents.length > 0 && (
                    <div className="pt-3 border-t border-rule divide-y divide-rule text-xs">
                      {consents.slice(0, 4).map((c) => (
                        <div key={c.id} className="py-2 flex items-center justify-between gap-2">
                          <span>
                            {c.targetClinicName} (
                            {c.consentType === 'CROSS_CLINIC_SHARING'
                              ? 'Partage inter-cliniques'
                              : c.consentType === 'DATA_PROCESSING_09_08'
                              ? 'Traitement loi 09-08'
                              : c.consentType}
                            )
                            {c.maskedSections ? `, Masqué : ${c.maskedSections}` : ''}
                          </span>
                          <span
                            className={
                              c.granted ? 'font-semibold text-status-ok' : 'text-status-danger'
                            }
                          >
                            {c.granted ? 'Autorisé' : 'Révoqué'}
                          </span>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              )}

              {/* HISTORIQUE CHRONOLOGIQUE DES NOTES DE CONSULTATION */}
              <div className="rounded-card border border-rule bg-paper p-6 space-y-4">
                <h3 className="font-display text-lg font-bold text-ink">
                  Historique des consultations ({record.notes.length})
                </h3>
                {record.notes.length === 0 ? (
                  <p className="text-sm text-muted">
                    Aucune note de consultation visible sur ce périmètre.
                  </p>
                ) : (
                  <div className="space-y-4">
                    {record.notes.map((note) => (
                      <article key={note.id} className="rounded-control bg-mist p-5 space-y-2 text-sm">
                        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-rule pb-2">
                          <span className="font-semibold text-ink">
                            {note.doctorName}, {note.clinicName}
                          </span>
                          <span className="font-mono text-xs text-muted tabular-nums">
                            {formatDateTimeFr(note.createdAt)}
                          </span>
                        </div>
                        <p className="font-semibold text-ink">Motif : {note.chiefComplaint}</p>
                        <p className="text-ink">{note.clinicalObservations}</p>
                        {note.diagnosis && (
                          <p className="text-xs font-medium text-cobalt">
                            Conclusion : {note.diagnosis}
                          </p>
                        )}
                      </article>
                    ))}
                  </div>
                )}
              </div>
            </section>
          </div>
        </div>
      )}
    </WorkspaceLayout>
  );
}
