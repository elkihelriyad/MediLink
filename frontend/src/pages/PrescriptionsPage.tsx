import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { QRCodeSVG } from 'qrcode.react';
import {
  AlertTriangle,
  Download,
  FilePenLine,
  Plus,
  Search,
  ShieldCheck,
  Trash2,
} from 'lucide-react';
import { WorkspaceLayout } from '../components/layout/WorkspaceLayout';
import { StatusPill } from '../components/ui/StatusPill';
import { DataStateView } from '../components/ui/DataStateView';
import {
  apiDownloadBlob,
  apiRequest,
  formatDateFr,
  formatDateTimeFr,
} from '../lib/api';
import { useAuthStore } from '../store/authStore';
import type {
  AppointmentDto,
  MedicationCatalogItemDto,
  PrescriptionDto,
  PrescriptionLineDto,
} from '../types/api';

export function PrescriptionsPage() {
  const { user } = useAuthStore();
  const [searchParams] = useSearchParams();
  const isDoctor = user?.primaryRole === 'DOCTOR';

  const [prescriptions, setPrescriptions] = useState<PrescriptionDto[]>([]);
  const [selectedRx, setSelectedRx] = useState<PrescriptionDto | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Doctor prescription composer state
  const [patients, setPatients] = useState<{ id: string; name: string }[]>([]);
  const [targetPatientId, setTargetPatientId] = useState(searchParams.get('patientId') || '');
  const [catalogQuery, setCatalogQuery] = useState('');
  const [catalog, setCatalog] = useState<MedicationCatalogItemDto[]>([]);
  const [lines, setLines] = useState<PrescriptionLineDto[]>([
    {
      lineOrder: 1,
      medicationName: 'Doliprane 1000 mg',
      activeSubstance: 'Paracetamol',
      dosage: 'Comprimé sécable 1000 mg',
      posology: '1 comprimé toutes les 8 heures si douleur',
      administrationRoute: 'Voie orale',
      durationDays: 5,
      specificInstructions: '',
    },
  ]);
  const [generalInstructions, setGeneralInstructions] = useState(
    'Respecter les prises au cours des repas. Consulter en cas de persistance des symptômes.'
  );
  const [allergyOverrideReason, setAllergyOverrideReason] = useState('');
  const [liveSafetyAlerts, setLiveSafetyAlerts] = useState<string[]>([]);
  const [amendingRxId, setAmendingRxId] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function loadPrescriptions() {
    setLoading(true);
    setError(null);
    try {
      const data = await apiRequest<PrescriptionDto[]>('/api/v1/prescriptions');
      setPrescriptions(data);
      if (data.length > 0 && !selectedRx) {
        setSelectedRx(data[0]);
      }
    } catch (err: any) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadPrescriptions();
    if (isDoctor) {
      apiRequest<MedicationCatalogItemDto[]>('/api/v1/medications')
        .then(setCatalog)
        .catch(() => {});
      apiRequest<AppointmentDto[]>('/api/v1/appointments')
        .then((appts) => {
          const map = new Map<string, string>();
          appts.forEach((a) => map.set(a.patientUserId, a.patientName));
          const arr = Array.from(map.entries()).map(([id, name]) => ({ id, name }));
          setPatients(arr);
          if (!targetPatientId && arr.length > 0) {
            setTargetPatientId(arr[0].id);
          }
        })
        .catch(() => {});
    }
  }, [isDoctor]);

  // Live allergy & interaction check whenever lines or patient change (Exigence D3)
  useEffect(() => {
    if (!isDoctor || !targetPatientId || lines.length === 0) {
      setLiveSafetyAlerts([]);
      return;
    }
    apiRequest<{ alerts: string[] }>(
      `/api/v1/prescriptions/check-safety?patientUserId=${targetPatientId}`,
      {
        method: 'POST',
        body: JSON.stringify(lines),
      }
    )
      .then((res) => setLiveSafetyAlerts(res.alerts || []))
      .catch(() => {});
  }, [isDoctor, targetPatientId, lines]);

  function addCatalogItem(item: MedicationCatalogItemDto) {
    setLines((prev) => [
      ...prev,
      {
        lineOrder: prev.length + 1,
        medicationName: item.name,
        activeSubstance: item.activeSubstance,
        dosage: item.formAndDosage,
        posology: item.defaultPosology || '1 prise matin et soir',
        administrationRoute: 'Voie orale',
        durationDays: 7,
        specificInstructions: '',
      },
    ]);
  }

  function updateLine(index: number, patch: Partial<PrescriptionLineDto>) {
    setLines((prev) => prev.map((l, i) => (i === index ? { ...l, ...patch } : l)));
  }

  function removeLine(index: number) {
    setLines((prev) => prev.filter((_, i) => i !== index));
  }

  async function handleSaveOrSign(signImmediately: boolean) {
    if (!targetPatientId) return;
    const clinicId = user?.clinicMemberships?.[0]?.clinicId;
    if (!clinicId) return;
    setSubmitting(true);
    try {
      const endpoint = amendingRxId
        ? `/api/v1/prescriptions/${amendingRxId}/amend`
        : '/api/v1/prescriptions';
      const created = await apiRequest<PrescriptionDto>(endpoint, {
        method: 'POST',
        body: JSON.stringify({
          patientUserId: targetPatientId,
          clinicId,
          generalInstructions,
          allergyOverrideReason: allergyOverrideReason || null,
          lines,
          signImmediately: amendingRxId ? true : signImmediately,
        }),
      });
      setAmendingRxId(null);
      setAllergyOverrideReason('');
      setSelectedRx(created);
      await loadPrescriptions();
    } catch (err: any) {
      alert(err.message);
    } finally {
      setSubmitting(false);
    }
  }

  function startAmendment(rx: PrescriptionDto) {
    setAmendingRxId(rx.id);
    setTargetPatientId(rx.patientUserId);
    setLines(rx.lines);
    setGeneralInstructions(rx.generalInstructions || '');
  }

  const filteredCatalog = catalog.filter(
    (c) =>
      !catalogQuery ||
      c.name.toLowerCase().includes(catalogQuery.toLowerCase()) ||
      c.activeSubstance.toLowerCase().includes(catalogQuery.toLowerCase())
  );

  return (
    <WorkspaceLayout
      title="Ordonnances électroniques"
      subtitle="Rédaction assistée avec détection d’allergies, signature électronique horodatée et vérification par QR code."
    >
      <div className="grid gap-6 lg:grid-cols-12 items-start">
        {/* COLONNE GAUCHE : EDITEUR CLINIQUE (MEDECIN) OU LISTE DES ORDONNANCES (PATIENT), GUIDE.md 09-Ordonnances */}
        <section className="lg:col-span-6 space-y-6">
          {isDoctor && (
            <div className="rounded-card border border-rule bg-paper p-6 space-y-5">
              <div className="flex items-center justify-between">
                <h2 className="font-display text-lg font-bold text-ink">
                  {amendingRxId
                    ? 'Amender une ordonnance signée (création version v+1)'
                    : 'Éditeur de prescription'}
                </h2>
                {amendingRxId && (
                  <button
                    type="button"
                    onClick={() => setAmendingRxId(null)}
                    className="text-xs font-medium text-muted hover:text-ink"
                  >
                    Annuler l’amendement
                  </button>
                )}
              </div>

              <div>
                <label htmlFor="rx-pat" className="block text-xs font-medium text-muted mb-1">
                  Patient bénéficiaire
                </label>
                <select
                  id="rx-pat"
                  value={targetPatientId}
                  onChange={(e) => setTargetPatientId(e.target.value)}
                  disabled={Boolean(amendingRxId)}
                  className="h-10 w-full rounded-control border border-rule bg-paper px-3 text-sm"
                >
                  {patients.map((p) => (
                    <option key={p.id} value={p.id}>
                      {p.name}
                    </option>
                  ))}
                </select>
              </div>

              {/* Alertes temps reel Allergies & Interactions (Exigence D3) */}
              {liveSafetyAlerts.length > 0 && (
                <div
                  role="alert"
                  className="rounded-control border border-status-danger bg-status-danger-bg p-4 space-y-2 text-xs text-status-danger"
                >
                  <div className="flex items-center gap-2 font-bold">
                    <AlertTriangle className="h-4 w-4 shrink-0" />
                    <span>Alerte pharmacologique détectée sur le dossier patient</span>
                  </div>
                  <ul className="list-disc pl-5 space-y-1">
                    {liveSafetyAlerts.map((al, i) => (
                      <li key={i}>{al}</li>
                    ))}
                  </ul>
                  <input
                    type="text"
                    value={allergyOverrideReason}
                    onChange={(e) => setAllergyOverrideReason(e.target.value)}
                    placeholder="Justification médicale obligatoire en cas de maintien exceptionnel…"
                    className="mt-2 h-9 w-full rounded-control border border-status-danger bg-paper px-3 text-xs text-ink"
                  />
                </div>
              )}

              {/* Catalogue medicaments MA-CIS avec bouton + (Ordonnances-01) */}
              <div className="rounded-control bg-mist p-3.5 space-y-2.5">
                <div className="relative">
                  <Search className="absolute left-3 top-2.5 h-4 w-4 text-muted" />
                  <input
                    type="text"
                    value={catalogQuery}
                    onChange={(e) => setCatalogQuery(e.target.value)}
                    placeholder="Rechercher dans la base médicaments (Amoxicilline, Ramipril…)"
                    className="h-9 w-full rounded-control border border-rule bg-paper pl-9 pr-3 text-xs"
                  />
                </div>
                <div className="max-h-36 overflow-y-auto divide-y divide-rule bg-paper rounded-control border border-rule">
                  {filteredCatalog.slice(0, 6).map((item) => (
                    <div
                      key={item.id}
                      className="px-3 py-2 flex items-center justify-between gap-2 text-xs"
                    >
                      <div className="min-w-0">
                        <p className="font-semibold text-ink truncate">{item.name}</p>
                        <p className="text-muted truncate">
                          {item.activeSubstance}, {item.formAndDosage}
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() => addCatalogItem(item)}
                        aria-label={`Ajouter ${item.name}`}
                        className="inline-flex h-7 w-7 shrink-0 items-center justify-center rounded-control bg-cobalt text-paper hover:bg-deep"
                      >
                        <Plus className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  ))}
                </div>
              </div>

              {/* Lignes prescrites */}
              <div className="space-y-3">
                {lines.map((line, idx) => (
                  <div key={idx} className="rounded-control border border-rule p-3.5 space-y-2.5">
                    <div className="flex items-center justify-between gap-2">
                      <input
                        type="text"
                        value={line.medicationName}
                        onChange={(e) => updateLine(idx, { medicationName: e.target.value })}
                        className="h-8 flex-1 rounded-control border border-rule px-2.5 text-xs font-semibold"
                      />
                      {lines.length > 1 && (
                        <button
                          type="button"
                          onClick={() => removeLine(idx)}
                          aria-label="Retirer ce médicament"
                          className="h-8 w-8 inline-flex items-center justify-center rounded-control text-status-danger hover:bg-status-danger-bg"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      )}
                    </div>
                    <div className="grid gap-2 sm:grid-cols-3">
                      <input
                        type="text"
                        placeholder="Dosage"
                        value={line.dosage}
                        onChange={(e) => updateLine(idx, { dosage: e.target.value })}
                        className="h-8 rounded-control border border-rule px-2.5 text-xs"
                      />
                      <input
                        type="text"
                        placeholder="Voie"
                        value={line.administrationRoute}
                        onChange={(e) => updateLine(idx, { administrationRoute: e.target.value })}
                        className="h-8 rounded-control border border-rule px-2.5 text-xs"
                      />
                      <input
                        type="number"
                        min={1}
                        placeholder="Jours"
                        value={line.durationDays}
                        onChange={(e) => updateLine(idx, { durationDays: Number(e.target.value) })}
                        className="h-8 rounded-control border border-rule px-2.5 text-xs"
                      />
                    </div>
                    <input
                      type="text"
                      placeholder="Posologie précise"
                      value={line.posology}
                      onChange={(e) => updateLine(idx, { posology: e.target.value })}
                      className="h-8 w-full rounded-control border border-rule px-2.5 text-xs"
                    />
                  </div>
                ))}
              </div>

              <div>
                <label className="block text-xs font-medium text-muted mb-1">
                  Instructions générales
                </label>
                <textarea
                  rows={2}
                  value={generalInstructions}
                  onChange={(e) => setGeneralInstructions(e.target.value)}
                  className="w-full rounded-control border border-rule p-2.5 text-xs"
                />
              </div>

              <div className="flex flex-wrap gap-2.5">
                {!amendingRxId && (
                  <button
                    type="button"
                    disabled={submitting || lines.length === 0}
                    onClick={() => handleSaveOrSign(false)}
                    className="h-10 rounded-control border border-rule px-4 text-xs font-semibold text-ink hover:bg-mist"
                  >
                    Enregistrer en brouillon
                  </button>
                )}
                <button
                  type="button"
                  disabled={submitting || lines.length === 0}
                  onClick={() => handleSaveOrSign(true)}
                  className="h-10 flex-1 rounded-control bg-cobalt px-5 text-xs font-semibold text-paper hover:bg-deep disabled:opacity-55"
                >
                  {amendingRxId
                    ? 'Signer la nouvelle version immuable'
                    : 'Signer électroniquement et générer le QR'}
                </button>
              </div>
            </div>
          )}

          {/* Historique des ordonnances */}
          <div className="rounded-card border border-rule bg-paper p-6">
            <h2 className="font-display text-lg font-bold text-ink">
              Ordonnances émises ({prescriptions.length})
            </h2>
            {loading || error ? (
              <DataStateView loading={loading} error={error} onRetry={loadPrescriptions} />
            ) : prescriptions.length === 0 ? (
              <p className="mt-3 text-sm text-muted">Aucune ordonnance disponible.</p>
            ) : (
              <div className="mt-4 divide-y divide-rule">
                {prescriptions.map((rx) => (
                  <button
                    key={rx.id}
                    type="button"
                    onClick={() => setSelectedRx(rx)}
                    className={`w-full py-3 px-3 text-left rounded-control flex items-center justify-between gap-3 transition-colors duration-150 ${
                      selectedRx?.id === rx.id ? 'bg-mist' : 'hover:bg-mist/50'
                    }`}
                  >
                    <div className="min-w-0">
                      <p className="text-sm font-semibold text-ink truncate">
                        {isDoctor ? rx.patientName : rx.doctorName}, v{rx.versionNumber}
                      </p>
                      <p className="text-xs text-muted tabular-nums">
                        {formatDateFr(rx.createdAt)}, {rx.clinicName}
                      </p>
                    </div>
                    <StatusPill status={rx.status} />
                  </button>
                ))}
              </div>
            )}
          </div>
        </section>

        {/* COLONNE DROITE : APERCU OFFICIEL DE L'ORDONNANCE AVEC VERSION SIGNEE IDENTIFIABLE & QR CODE */}
        <section className="lg:col-span-6">
          {!selectedRx ? (
            <div className="rounded-card border border-rule bg-paper p-8 text-center text-sm text-muted">
              Sélectionnez une ordonnance pour afficher son aperçu officiel et son QR code de vérification.
            </div>
          ) : (
            <article className="rounded-card border border-rule bg-paper p-7 sm:p-9 space-y-6">
              <div className="flex flex-wrap items-start justify-between gap-4 border-b border-rule pb-5">
                <div>
                  <p className="font-display text-lg font-bold text-ink">
                    {selectedRx.clinicName}
                  </p>
                  <p className="mt-1 text-sm font-semibold text-cobalt">{selectedRx.doctorName}</p>
                  <p className="text-xs text-muted">
                    {selectedRx.doctorSpecialty}, N° Ordre {selectedRx.doctorLicense}
                  </p>
                </div>
                <div className="text-right space-y-1.5">
                  <StatusPill
                    status={selectedRx.status}
                    customLabel={
                      selectedRx.status === 'SIGNED'
                        ? `Signée immuable (v${selectedRx.versionNumber})`
                        : selectedRx.status === 'SUPERSEDED'
                        ? `Remplacée (v${selectedRx.versionNumber})`
                        : `Brouillon (v${selectedRx.versionNumber})`
                    }
                  />
                  <p className="text-xs text-muted tabular-nums">
                    {formatDateTimeFr(selectedRx.createdAt)}
                  </p>
                </div>
              </div>

              <div className="rounded-control bg-mist p-4 text-sm flex flex-wrap items-center justify-between gap-2">
                <div>
                  <span className="text-xs text-muted">Patient(e) : </span>
                  <span className="font-bold text-ink">
                    {selectedRx.dependentName || selectedRx.patientName}
                  </span>
                </div>
                {selectedRx.validUntil && (
                  <span className="text-xs text-muted tabular-nums">
                    Valable jusqu’au {formatDateFr(selectedRx.validUntil)}
                  </span>
                )}
              </div>

              <ol className="space-y-4 divide-y divide-rule">
                {selectedRx.lines.map((line, i) => (
                  <li key={i} className={i > 0 ? 'pt-4' : ''}>
                    <div className="flex items-baseline justify-between gap-3">
                      <p className="font-display text-base font-bold text-ink">
                        {i + 1}. {line.medicationName}
                      </p>
                      <span className="text-xs font-medium text-muted shrink-0 tabular-nums">
                        {line.durationDays} jour(s)
                      </span>
                    </div>
                    <p className="text-xs text-cobalt font-medium">
                      {line.dosage}, {line.administrationRoute}
                    </p>
                    <p className="mt-1 text-sm text-ink">{line.posology}</p>
                    {line.specificInstructions && (
                      <p className="mt-0.5 text-xs text-muted">{line.specificInstructions}</p>
                    )}
                  </li>
                ))}
              </ol>

              {selectedRx.generalInstructions && (
                <div className="rounded-control bg-mist p-4 text-xs text-ink">
                  <span className="font-semibold">Consignes : </span>
                  {selectedRx.generalInstructions}
                </div>
              )}

              {selectedRx.verificationCode ? (
                <div className="pt-5 border-t border-rule flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                  <div className="space-y-1.5 min-w-0">
                    <div className="flex items-center gap-1.5 text-xs font-bold text-status-ok">
                      <ShieldCheck className="h-4 w-4" />
                      <span>Signature électronique de démonstration vérifiable</span>
                    </div>
                    <p className="text-xs text-ink">
                      Code public : <span className="font-mono">{selectedRx.verificationCode}</span>
                    </p>
                    <p className="font-mono text-[11px] text-muted truncate max-w-xs">
                      SHA-256 : {selectedRx.signatureHash}
                    </p>
                    <Link
                      to={`/verifier-ordonnance/${selectedRx.verificationCode}`}
                      className="inline-block text-xs font-medium text-cobalt underline"
                    >
                      Ouvrir la page de contrôle public
                    </Link>
                  </div>

                  <div className="shrink-0 rounded-control border border-rule bg-paper p-2.5 self-start sm:self-center">
                    <QRCodeSVG
                      value={`${window.location.origin}/verifier-ordonnance/${selectedRx.verificationCode}`}
                      size={88}
                      fgColor="#101E38"
                    />
                  </div>
                </div>
              ) : (
                isDoctor && (
                  <button
                    type="button"
                    onClick={async () => {
                      const signed = await apiRequest<PrescriptionDto>(
                        `/api/v1/prescriptions/${selectedRx.id}/sign`,
                        { method: 'POST' }
                      );
                      setSelectedRx(signed);
                      loadPrescriptions();
                    }}
                    className="h-10 w-full rounded-control bg-cobalt text-xs font-semibold text-paper"
                  >
                    Signer ce brouillon maintenant
                  </button>
                )
              )}

              <div className="pt-3 flex flex-wrap gap-2.5">
                <button
                  type="button"
                  onClick={() =>
                    apiDownloadBlob(
                      `/api/v1/prescriptions/${selectedRx.id}/pdf?baseUrl=${encodeURIComponent(
                        window.location.origin
                      )}`,
                      `ordonnance-${selectedRx.verificationCode || selectedRx.id}.pdf`
                    )
                  }
                  className="inline-flex h-10 items-center gap-2 rounded-control bg-cobalt px-4 text-xs font-semibold text-paper hover:bg-deep"
                >
                  <Download className="h-4 w-4" />
                  <span>Télécharger l’ordonnance PDF</span>
                </button>

                {isDoctor && selectedRx.status === 'SIGNED' && (
                  <button
                    type="button"
                    onClick={() => startAmendment(selectedRx)}
                    className="inline-flex h-10 items-center gap-2 rounded-control border border-rule px-4 text-xs font-medium text-ink hover:bg-mist"
                  >
                    <FilePenLine className="h-4 w-4" />
                    <span>Amender (créer v{selectedRx.versionNumber + 1})</span>
                  </button>
                )}
              </div>
            </article>
          )}
        </section>
      </div>
    </WorkspaceLayout>
  );
}
