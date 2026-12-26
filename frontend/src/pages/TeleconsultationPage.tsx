import React, { useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import {
  ArrowLeft,
  CheckCircle2,
  Headphones,
  Mic,
  MicOff,
  Paperclip,
  PhoneOff,
  Send,
  Share2,
  Video,
  VideoOff,
} from 'lucide-react';
import { apiRequest, formatDateTimeFr } from '../lib/api';
import { defaultRouteForRole, useAuthStore } from '../store/authStore';
import type { MedicalRecordDto } from '../types/api';

function initialsOf(name?: string): string {
  if (!name) return 'ML';
  const parts = name.replace(/^Dr\s+/i, '').trim().split(/\s+/);
  return parts
    .slice(0, 2)
    .map((p) => p[0]?.toUpperCase() || '')
    .join('');
}

function formatDuration(sec: number): string {
  const m = Math.floor(sec / 60);
  const s = sec % 60;
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
}

export function TeleconsultationPage() {
  const { appointmentId } = useParams<{ appointmentId: string }>();
  const [searchParams] = useSearchParams();
  const guestToken = searchParams.get('guestToken');
  const navigate = useNavigate();
  const { user, accessToken } = useAuthStore();

  const [sessionInfo, setSessionInfo] = useState<any>(null);
  const [preCheckDone, setPreCheckDone] = useState(false);
  const [waitingEnrolled, setWaitingEnrolled] = useState(false);
  const [doctorReady, setDoctorReady] = useState(false);
  const [sessionClosedReason, setSessionClosedReason] = useState<string | null>(null);
  const [networkLatencyMs, setNetworkLatencyMs] = useState<number | null>(null);
  const [networkThroughputKbps, setNetworkThroughputKbps] = useState<number | null>(null);
  const [devicesSummary, setDevicesSummary] = useState<string>('Détection des périphériques…');

  const [wsConnected, setWsConnected] = useState(false);
  const [peerPresent, setPeerPresent] = useState(false);
  const [iceState, setIceState] = useState<string>('new');
  const [remoteVideoActive, setRemoteVideoActive] = useState(false);

  const [micEnabled, setMicEnabled] = useState(true);
  const [camEnabled, setCamEnabled] = useState(true);
  const [audioOnlyMode, setAudioOnlyMode] = useState(false);
  const [elapsedSeconds, setElapsedSeconds] = useState(0);

  const [activeTab, setActiveTab] = useState<'CHAT' | 'DOSSIER' | 'ORDONNANCE'>('CHAT');
  const [messages, setMessages] = useState<any[]>([]);
  const [chatInput, setChatInput] = useState('');
  const [uploadingFile, setUploadingFile] = useState(false);

  // Clinical tabs data (only loaded & authorized for DOCTOR)
  const [ehrRecord, setEhrRecord] = useState<MedicalRecordDto | null>(null);
  const [noteMotif, setNoteMotif] = useState('');
  const [noteObs, setNoteObs] = useState('');
  const [noteSaved, setNoteSaved] = useState(false);

  const [rxMedName, setRxMedName] = useState('Doliprane 1000 mg');
  const [rxDosage, setRxDosage] = useState('Comprimé 1000 mg');
  const [rxPosology, setRxPosology] = useState('1 comprimé toutes les 8 heures si douleur');
  const [rxDays, setRxDays] = useState(5);
  const [rxCreatedCode, setRxCreatedCode] = useState<string | null>(null);

  const [guestInviteUrl, setGuestInviteUrl] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const localVideoRef = useRef<HTMLVideoElement | null>(null);
  const remoteVideoRef = useRef<HTMLVideoElement | null>(null);
  const localStreamRef = useRef<MediaStream | null>(null);
  const pcRef = useRef<RTCPeerConnection | null>(null);
  const wsRef = useRef<WebSocket | null>(null);

  // 1. Load session & run automatic Pre-Call Check (Exigence C3)
  useEffect(() => {
    if (!appointmentId) return;
    apiRequest<any>(`/api/v1/teleconsultations/${appointmentId}`)
      .then((data) => {
        setSessionInfo(data);
        return apiRequest<any[]>(`/api/v1/teleconsultations/${appointmentId}/messages`);
      })
      .then(setMessages)
      .catch((err) => setError(err.message));

    runPreCallDiagnostics();

    return () => {
      cleanupMediaAndRtc();
    };
  }, [appointmentId]);

  async function runPreCallDiagnostics() {
    const t0 = performance.now();
    try {
      const probe = await apiRequest<{ bytes: number }>('/api/v1/teleconsultations/network-probe');
      const dtMs = Math.max(1, Math.round(performance.now() - t0));
      setNetworkLatencyMs(dtMs);
      setNetworkThroughputKbps(Math.round(((probe.bytes * 8) / dtMs)));
    } catch {
      setNetworkLatencyMs(null);
    }

    try {
      if (navigator.mediaDevices?.enumerateDevices) {
        const list = await navigator.mediaDevices.enumerateDevices();
        const cams = list.filter((d) => d.kind === 'videoinput').length;
        const mics = list.filter((d) => d.kind === 'audioinput').length;
        setDevicesSummary(`${cams} caméra(s), ${mics} microphone(s) détecté(s)`);
      } else {
        setDevicesSummary('API média navigateur disponible à l’ouverture');
      }
    } catch {
      setDevicesSummary('Périphériques soumis à autorisation navigateur');
    }
  }

  // Live consultation duration counter computed from effective doctor admission (C6)
  useEffect(() => {
    if (!preCheckDone || !sessionInfo?.startedAt) return;
    const startMs = new Date(sessionInfo.startedAt).getTime();
    const tick = () => {
      setElapsedSeconds(Math.max(0, Math.floor((Date.now() - startMs) / 1000)));
    };
    tick();
    const timer = window.setInterval(tick, 1000);
    return () => window.clearInterval(timer);
  }, [preCheckDone, sessionInfo?.startedAt]);

  // Attach local stream to PiP video element once room renders
  useEffect(() => {
    if (preCheckDone && localVideoRef.current && localStreamRef.current) {
      localVideoRef.current.srcObject = localStreamRef.current;
    }
  }, [preCheckDone, camEnabled]);

  function cleanupMediaAndRtc() {
    if (wsRef.current) {
      wsRef.current.onclose = null;
      wsRef.current.close();
      wsRef.current = null;
    }
    if (pcRef.current) {
      pcRef.current.close();
      pcRef.current = null;
    }
    if (localStreamRef.current) {
      localStreamRef.current.getTracks().forEach((t) => t.stop());
      localStreamRef.current = null;
    }
  }

  async function joinWaitingRoomExplicitly() {
    if (!appointmentId) return;
    setError(null);
    try {
      const updated = await apiRequest<any>(
        `/api/v1/teleconsultations/${appointmentId}/join-waiting-room`,
        { method: 'POST' }
      );
      setSessionInfo(updated);
      setWaitingEnrolled(true);
      if (updated.status === 'LIVE') {
        setDoctorReady(true);
        return;
      }
      // Listen for explicit doctor admission without transmitting media
      const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
      const ws = new WebSocket(
        `${proto}//${(import.meta as any).env?.VITE_WS_HOST || window.location.host}/ws/teleconsultation?scope=waiting&appointmentId=${appointmentId}&token=${encodeURIComponent(
          accessToken || ''
        )}`
      );
      wsRef.current = ws;
      ws.onmessage = (evt) => {
        try {
          const msg = JSON.parse(evt.data);
          if (msg.type === 'PATIENT_ADMITTED') {
            setDoctorReady(true);
            setSessionInfo((prev: any) => (prev ? { ...prev, status: 'LIVE' } : prev));
          } else if (msg.type === 'SESSION_CLOSED') {
            setSessionClosedReason(msg.reason || 'La consultation est terminée.');
            cleanupMediaAndRtc();
          }
        } catch {
          // ignore
        }
      };
    } catch (err: any) {
      setError(err.message || 'Impossible de rejoindre la salle d’attente.');
    }
  }

  async function enterLiveRoom() {
    if (!appointmentId) return;
    setError(null);

    if (user?.primaryRole === 'DOCTOR') {
      try {
        const started = await apiRequest<any>(`/api/v1/teleconsultations/${appointmentId}/start`, {
          method: 'POST',
        });
        setSessionInfo(started);
      } catch (err: any) {
        // Never proceed to media signaling if doctor admission failed (P0)
        setError(err.message || 'Impossible d’ouvrir la séance de téléconsultation.');
        return;
      }
      if (sessionInfo?.patientUserId) {
        apiRequest<MedicalRecordDto>(`/api/v1/ehr/patients/${sessionInfo.patientUserId}`)
          .then(setEhrRecord)
          .catch(() => {});
      }
    } else if (!guestToken && sessionInfo?.status !== 'LIVE' && !doctorReady) {
      await joinWaitingRoomExplicitly();
      return;
    }

    // Close waiting listener socket before opening the active media room socket
    if (wsRef.current) {
      wsRef.current.onclose = null;
      wsRef.current.close();
      wsRef.current = null;
    }

    // Acquire local camera/mic gracefully (fall back to audio-only if hardware absent)
    try {
      if (navigator.mediaDevices?.getUserMedia) {
        const stream = await navigator.mediaDevices.getUserMedia({
          video: !audioOnlyMode,
          audio: true,
        });
        localStreamRef.current = stream;
      }
    } catch {
      try {
        const audioStream = await navigator.mediaDevices.getUserMedia({
          video: false,
          audio: true,
        });
        localStreamRef.current = audioStream;
        setCamEnabled(false);
        setAudioOnlyMode(true);
      } catch {
        setCamEnabled(false);
        setMicEnabled(false);
      }
    }

    setPreCheckDone(true);
    initWebRtcAndSignaling();
  }

  function createPeerConnection(): RTCPeerConnection {
    if (pcRef.current) {
      pcRef.current.close();
    }
    const defaultStun = (import.meta as any).env?.VITE_STUN_URL || 'stun:localhost:3479';
    const iceServers: RTCIceServer[] =
      Array.isArray(sessionInfo?.iceServers) && sessionInfo.iceServers.length > 0
        ? sessionInfo.iceServers
        : [{ urls: defaultStun }];
    const pc = new RTCPeerConnection({ iceServers });

    if (localStreamRef.current) {
      localStreamRef.current.getTracks().forEach((track) => {
        pc.addTrack(track, localStreamRef.current!);
      });
    }

    pc.onicecandidate = (event) => {
      if (event.candidate && wsRef.current?.readyState === WebSocket.OPEN) {
        wsRef.current.send(
          JSON.stringify({
            type: 'ICE_CANDIDATE',
            candidate: event.candidate.toJSON(),
          })
        );
      }
    };

    pc.oniceconnectionstatechange = () => {
      setIceState(pc.iceConnectionState);
    };

    pc.ontrack = (event) => {
      const [remoteStream] = event.streams;
      if (remoteVideoRef.current && remoteStream) {
        remoteVideoRef.current.srcObject = remoteStream;
        remoteVideoRef.current.play().catch(() => {});
        const hasLiveVideo = remoteStream
          .getVideoTracks()
          .some((t) => t.enabled && t.readyState === 'live');
        setRemoteVideoActive(hasLiveVideo);
      }
    };

    pcRef.current = pc;
    return pc;
  }

  function initWebRtcAndSignaling() {
    if (!appointmentId) return;
    const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    const authParam = guestToken
      ? `guestToken=${encodeURIComponent(guestToken)}`
      : `token=${encodeURIComponent(accessToken || '')}`;
    const wsUrl = `${proto}//${(import.meta as any).env?.VITE_WS_HOST || window.location.host}/ws/teleconsultation?appointmentId=${appointmentId}&${authParam}`;

    createPeerConnection();
    const ws = new WebSocket(wsUrl);
    wsRef.current = ws;

    ws.onopen = () => {
      setWsConnected(true);
    };

    ws.onmessage = async (evt) => {
      try {
        const msg = JSON.parse(evt.data);
        switch (msg.type) {
          case 'ROOM_READY':
            if (msg.peersCount > 1) {
              setPeerPresent(true);
            }
            break;

          case 'PEER_JOINED': {
            setPeerPresent(true);
            const activePc = pcRef.current || createPeerConnection();
            const offer = await activePc.createOffer();
            await activePc.setLocalDescription(offer);
            ws.send(JSON.stringify({ type: 'SDP_OFFER', sdp: activePc.localDescription }));
            break;
          }

          case 'SDP_OFFER': {
            setPeerPresent(true);
            const activePc = pcRef.current || createPeerConnection();
            await activePc.setRemoteDescription(new RTCSessionDescription(msg.sdp));
            const answer = await activePc.createAnswer();
            await activePc.setLocalDescription(answer);
            ws.send(JSON.stringify({ type: 'SDP_ANSWER', sdp: activePc.localDescription }));
            break;
          }

          case 'SDP_ANSWER': {
            if (pcRef.current && msg.sdp) {
              await pcRef.current.setRemoteDescription(new RTCSessionDescription(msg.sdp));
            }
            break;
          }

          case 'ICE_CANDIDATE': {
            if (pcRef.current && msg.candidate) {
              await pcRef.current.addIceCandidate(new RTCIceCandidate(msg.candidate));
            }
            break;
          }

          case 'CHAT_SYNC': {
            if (msg.payload) {
              setMessages((prev) => [...prev, msg.payload]);
            }
            break;
          }

          case 'AUDIO_ONLY_TOGGLE': {
            if (msg.audioOnly) {
              setRemoteVideoActive(false);
            }
            break;
          }

          case 'PEER_LEFT': {
            setPeerPresent(false);
            setRemoteVideoActive(false);
            setIceState('disconnected');
            break;
          }

          case 'SESSION_CLOSED': {
            setSessionClosedReason(msg.reason || 'La consultation est terminée.');
            cleanupMediaAndRtc();
            break;
          }
        }
      } catch {
        // Ignore malformed frame
      }
    };

    ws.onclose = () => {
      setWsConnected(false);
      if (sessionClosedReason) return;
      // Reconnexion automatique (Exigence C5) uniquement tant que la consultation reste active
      window.setTimeout(() => {
        if (pcRef.current && !sessionClosedReason) {
          initWebRtcAndSignaling();
        }
      }, 3000);
    };
  }

  function toggleMicrophone() {
    const next = !micEnabled;
    setMicEnabled(next);
    localStreamRef.current?.getAudioTracks().forEach((t) => {
      t.enabled = next;
    });
  }

  function toggleCamera() {
    const next = !camEnabled;
    setCamEnabled(next);
    localStreamRef.current?.getVideoTracks().forEach((t) => {
      t.enabled = next;
    });
  }

  async function toggleAudioOnlyFallback() {
    const next = !audioOnlyMode;
    setAudioOnlyMode(next);
    if (next) {
      setCamEnabled(false);
      localStreamRef.current?.getVideoTracks().forEach((t) => {
        t.enabled = false;
      });
      if (appointmentId) {
        await apiRequest(`/api/v1/teleconsultations/${appointmentId}/incident`, {
          method: 'POST',
          body: JSON.stringify({
            incidentNotes: 'Bascule volontaire en mode audio seul pour préserver la continuité sur débit réduit.',
            audioOnlyFallbackUsed: true,
          }),
        }).catch(() => {});
      }
    } else {
      setCamEnabled(true);
      localStreamRef.current?.getVideoTracks().forEach((t) => {
        t.enabled = true;
      });
    }
    if (wsRef.current?.readyState === WebSocket.OPEN) {
      wsRef.current.send(JSON.stringify({ type: 'AUDIO_ONLY_TOGGLE', audioOnly: next }));
    }
  }

  async function handleSendChat(e: React.FormEvent) {
    e.preventDefault();
    if (!chatInput.trim() || !appointmentId) return;
    try {
      const saved = await apiRequest<any>(
        `/api/v1/teleconsultations/${appointmentId}/messages`,
        {
          method: 'POST',
          body: JSON.stringify({ content: chatInput.trim() }),
        }
      );
      setMessages((prev) => [...prev, saved]);
      setChatInput('');
      if (wsRef.current?.readyState === WebSocket.OPEN) {
        wsRef.current.send(JSON.stringify({ type: 'CHAT_SYNC', payload: saved }));
      }
    } catch (err: any) {
      alert(err.message);
    }
  }

  async function handleAttachFile(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file || !appointmentId || !sessionInfo) return;
    setUploadingFile(true);
    try {
      const fd = new FormData();
      fd.append('patientUserId', sessionInfo.patientUserId);
      fd.append('clinicId', sessionInfo.clinicId);
      fd.append('appointmentId', appointmentId);
      fd.append('category', 'PARTAGE_TELECONSULTATION');
      fd.append('title', file.name);
      fd.append('file', file);
      const doc = await apiRequest<any>('/api/v1/documents/upload', {
        method: 'POST',
        body: fd,
      });
      const savedMsg = await apiRequest<any>(
        `/api/v1/teleconsultations/${appointmentId}/messages`,
        {
          method: 'POST',
          body: JSON.stringify({
            content: `Document partagé au dossier : ${file.name}`,
            attachedDocumentId: doc.id,
          }),
        }
      );
      setMessages((prev) => [...prev, savedMsg]);
      if (wsRef.current?.readyState === WebSocket.OPEN) {
        wsRef.current.send(JSON.stringify({ type: 'CHAT_SYNC', payload: savedMsg }));
      }
    } catch (err: any) {
      alert(err.message);
    } finally {
      setUploadingFile(false);
      e.target.value = '';
    }
  }

  async function handleSaveQuickNote(e: React.FormEvent) {
    e.preventDefault();
    if (!sessionInfo) return;
    try {
      await apiRequest(`/api/v1/ehr/patients/${sessionInfo.patientUserId}/notes`, {
        method: 'POST',
        body: JSON.stringify({
          appointmentId,
          clinicId: sessionInfo.clinicId,
          chiefComplaint: noteMotif,
          clinicalObservations: noteObs,
        }),
      });
      setNoteSaved(true);
      setNoteMotif('');
      setNoteObs('');
    } catch (err: any) {
      alert(err.message);
    }
  }

  async function handleIssueQuickPrescription(e: React.FormEvent) {
    e.preventDefault();
    if (!sessionInfo) return;
    try {
      const rx = await apiRequest<any>('/api/v1/prescriptions', {
        method: 'POST',
        body: JSON.stringify({
          patientUserId: sessionInfo.patientUserId,
          clinicId: sessionInfo.clinicId,
          appointmentId,
          generalInstructions: 'Prescription émise en téléconsultation MediLink.',
          signImmediately: true,
          lines: [
            {
              medicationName: rxMedName,
              dosage: rxDosage,
              posology: rxPosology,
              administrationRoute: 'Voie orale',
              durationDays: Number(rxDays),
            },
          ],
        }),
      });
      setRxCreatedCode(rx.verificationCode);
    } catch (err: any) {
      alert(err.message);
    }
  }

  async function handleGuestConsentOrInvite() {
    if (!appointmentId || !sessionInfo) return;
    try {
      if (user?.primaryRole === 'PATIENT') {
        await apiRequest(
          `/api/v1/teleconsultations/${appointmentId}/guest-consent?consented=true`,
          { method: 'POST' }
        );
      }
      const inv = await apiRequest<{ invitePath: string }>(
        `/api/v1/teleconsultations/${appointmentId}/guest-invite`,
        {
          method: 'POST',
          body: JSON.stringify({ guestLabel: 'Proche / Interprète autorisé' }),
        }
      );
      setGuestInviteUrl(`${window.location.origin}${inv.invitePath}`);
    } catch (err: any) {
      alert(err.message);
    }
  }

  async function handleEndConsultation() {
    if (appointmentId) {
      await apiRequest(`/api/v1/teleconsultations/${appointmentId}/end`, {
        method: 'POST',
      }).catch(() => {});
    }
    cleanupMediaAndRtc();
    navigate(defaultRouteForRole(user?.primaryRole));
  }

  if (error) {
    return (
      <div className="min-h-screen bg-night text-paper flex items-center justify-center p-6">
        <div className="max-w-md rounded-card bg-[var(--color-night-surface)] p-7 space-y-4">
          <h1 className="font-display text-xl font-bold text-paper">
            Accès à la téléconsultation impossible
          </h1>
          <p className="text-sm text-[var(--color-night-muted)]">{error}</p>
          <Link
            to={defaultRouteForRole(user?.primaryRole)}
            className="inline-flex h-10 items-center rounded-control bg-cobalt px-4 text-sm font-medium text-paper"
          >
            Retour à mon tableau de bord
          </Link>
        </div>
      </div>
    );
  }

  // PRE-TEST MATERIEL ET RESEAU AVANT L'ENTREE EN SALLE (Exigence C3)
  if (!preCheckDone) {
    return (
      <div className="min-h-screen bg-night text-paper flex items-center justify-center p-5">
        <div className="w-full max-w-xl rounded-card bg-[var(--color-night-surface)] p-7 sm:p-9 space-y-6">
          <div>
            <Link
              to={defaultRouteForRole(user?.primaryRole)}
              className="inline-flex items-center gap-1.5 text-xs text-[var(--color-night-muted)] hover:text-paper"
            >
              <ArrowLeft className="h-3.5 w-3.5" />
              Retour à mon espace
            </Link>
            <h1 className="mt-3 font-display text-2xl font-bold text-paper">
              Préparation de la salle de téléconsultation
            </h1>
            {sessionInfo && (
              <p className="mt-1 text-sm text-[var(--color-night-muted)]">
                {sessionInfo.doctorName}, {sessionInfo.clinicName} (Salle {sessionInfo.roomCode})
              </p>
            )}
          </div>

          <dl className="grid gap-3 sm:grid-cols-2 rounded-control bg-night p-4 text-xs">
            <div>
              <dt className="text-[var(--color-night-muted)]">Périphériques audio/vidéo</dt>
              <dd className="mt-1 font-medium text-paper">{devicesSummary}</dd>
            </div>
            <div>
              <dt className="text-[var(--color-night-muted)]">Latence & débit estimés</dt>
              <dd className="mt-1 font-mono font-medium text-paper tabular-nums">
                {networkLatencyMs !== null
                  ? `${networkLatencyMs} ms, ~${networkThroughputKbps} kbps`
                  : 'Mesure en cours…'}
              </dd>
            </div>
          </dl>

          <label className="flex items-center gap-2.5 text-sm text-[var(--color-night-muted)] cursor-pointer">
            <input
              type="checkbox"
              checked={audioOnlyMode}
              onChange={(e) => setAudioOnlyMode(e.target.checked)}
              className="h-4 w-4 rounded text-cobalt"
            />
            <span>Démarrer directement en mode audio seul (connexion 3G / faible débit)</span>
          </label>

          <p className="text-xs text-[var(--color-night-muted)]">
            Confidentialité garantie (exigence C6) : aucun flux audio ou vidéo n’est enregistré par MediLink ; seules la durée depuis l’admission et les métadonnées techniques sont journalisées.
          </p>

          {sessionClosedReason || sessionInfo?.windowState === 'CLOSED' || sessionInfo?.status === 'ENDED' ? (
            <div className="rounded-control border border-status-danger bg-status-danger-bg p-4 text-sm text-status-danger space-y-2">
              <p className="font-semibold">
                {sessionClosedReason || 'La fenêtre horaire de cette consultation est terminée.'}
              </p>
              <Link
                to={user?.primaryRole === 'DOCTOR' ? '/agenda' : '/recherche'}
                className="inline-block text-xs font-medium underline"
              >
                {user?.primaryRole === 'DOCTOR'
                  ? 'Consulter mon agenda médical'
                  : 'Réserver un nouveau créneau'}
              </Link>
            </div>
          ) : sessionInfo?.windowState === 'TOO_EARLY' && user?.primaryRole === 'PATIENT' ? (
            <div className="rounded-control bg-night p-4 text-sm text-[var(--color-night-muted)]">
              Votre consultation ouvre à{' '}
              <strong className="text-paper">{String(sessionInfo.scheduledStart).slice(11, 16)}</strong>{' '}
              (heure de la clinique). Vous pouvez effectuer votre test local caméra et micro en attendant.
            </div>
          ) : waitingEnrolled && !doctorReady && user?.primaryRole === 'PATIENT' ? (
            <div className="rounded-control bg-night p-4 text-sm text-paper space-y-1">
              <p className="font-semibold">Le médecin est prévenu.</p>
              <p className="text-xs text-[var(--color-night-muted)]">
                Vous êtes dans la salle d’attente virtuelle. L’appel démarrera dès l’admission explicite du praticien.
              </p>
            </div>
          ) : (
            <button
              type="button"
              onClick={enterLiveRoom}
              className="h-11 w-full rounded-control bg-cobalt text-sm font-semibold text-paper transition-colors duration-150 hover:bg-deep"
            >
              {user?.primaryRole === 'DOCTOR'
                ? 'Ouvrir la consultation vidéo'
                : doctorReady || sessionInfo?.status === 'LIVE'
                ? 'Le médecin est prêt — Rejoindre la consultation'
                : 'Entrer en salle d’attente'}
            </button>
          )}
        </div>
      </div>
    );
  }

  const remoteParticipantLabel =
    user?.primaryRole === 'DOCTOR'
      ? sessionInfo?.patientName || 'Patient'
      : sessionInfo?.doctorName || 'Praticien';

  const connectionStatusLabel = !wsConnected
    ? 'Reconnexion signalisation…'
    : iceState === 'connected' || iceState === 'completed'
    ? 'Flux WebRTC pair-à-pair établi'
    : peerPresent
    ? 'Négociation ICE en cours'
    : 'En attente du second participant';

  return (
    <div className="min-h-screen lg:h-screen lg:overflow-hidden bg-night text-paper grid lg:grid-cols-12">
      {/* LEFT / MAIN STAGE, BLEU NUIT #101E38 */}
      <div className="lg:col-span-8 flex flex-col justify-between p-4 sm:p-6 min-h-[540px]">
        {/* Top Consultation Header */}
        <header className="flex flex-wrap items-center justify-between gap-3 pb-3">
          <div>
            <div className="flex items-center gap-2.5">
              <h1 className="font-display text-lg font-bold text-paper">
                {remoteParticipantLabel}
              </h1>
              <span className="rounded-full bg-[var(--color-night-surface)] px-2.5 py-0.5 text-xs text-[var(--color-night-muted)] tabular-nums">
                {formatDuration(elapsedSeconds)}
              </span>
            </div>
            <p className="text-xs text-[var(--color-night-muted)]">
              {sessionInfo?.clinicName}, Salle {sessionInfo?.roomCode}
            </p>
          </div>

          <div className="flex items-center gap-2">
            <span
              className={`rounded-full px-3 py-1 text-xs font-medium ${
                iceState === 'connected' || iceState === 'completed'
                  ? 'bg-status-ok-bg text-status-ok'
                  : 'bg-[var(--color-night-surface)] text-[var(--color-night-muted)]'
              }`}
            >
              {audioOnlyMode ? 'Audio seul actif' : connectionStatusLabel}
            </span>
          </div>
        </header>

        {/* Main Video Stage with Local PiP */}
        <div className="relative flex-1 my-2 overflow-hidden rounded-[16px] bg-[var(--color-night-surface)] flex items-center justify-center min-h-[360px]">
          <video
            ref={remoteVideoRef}
            playsInline
            poster="/medilink-icon.svg"
            className={`h-full w-full object-cover ${
              remoteVideoActive && !audioOnlyMode ? 'block' : 'hidden'
            }`}
          />

          {(!remoteVideoActive || audioOnlyMode) && (
            <div className="text-center px-6">
              <div className="mx-auto flex h-24 w-24 items-center justify-center rounded-full bg-night font-display text-3xl font-bold text-paper border border-[var(--color-night-rule)]">
                {initialsOf(remoteParticipantLabel)}
              </div>
              <p className="mt-4 font-display text-lg font-semibold text-paper">
                {remoteParticipantLabel}
              </p>
              <p className="mt-1 text-xs text-[var(--color-night-muted)]">
                {audioOnlyMode
                  ? 'Mode audio seul activé pour garantir la stabilité vocale'
                  : peerPresent
                  ? 'Participant connecté (caméra désactivée ou flux audio)'
                  : 'Salle ouverte, en attente de la connexion vidéo du participant'}
              </p>
            </div>
          )}

          {/* Local Camera Picture-in-Picture (Top-Right) */}
          <div className="absolute top-4 right-4 h-28 w-40 sm:h-32 sm:w-48 overflow-hidden rounded-card bg-night border border-[var(--color-night-rule)] flex items-center justify-center">
            {camEnabled && !audioOnlyMode && localStreamRef.current ? (
              <video
                ref={localVideoRef}
                autoPlay
                muted
                playsInline
                poster="/medilink-icon.svg"
                className="h-full w-full object-cover"
              />
            ) : (
              <div className="text-center">
                <span className="inline-flex h-10 w-10 items-center justify-center rounded-full bg-[var(--color-night-surface)] font-display text-sm font-bold text-paper">
                  {initialsOf(`${user?.firstName || ''} ${user?.lastName || ''}`)}
                </span>
                <p className="mt-1 text-[11px] text-[var(--color-night-muted)]">
                  Vous ({camEnabled && !audioOnlyMode ? 'Caméra' : 'Audio'})
                </p>
              </div>
            )}
          </div>

          {guestInviteUrl && (
            <div className="absolute bottom-4 left-4 right-4 rounded-control bg-night/95 p-3 text-xs border border-[var(--color-night-rule)]">
              <p className="font-semibold text-paper">
                Lien d’invitation tiers à usage unique généré :
              </p>
              <p className="mt-1 font-mono text-[11px] text-[var(--color-night-muted)] break-all">
                {guestInviteUrl}
              </p>
            </div>
          )}
        </div>

        {/* Bottom Floating Call Controls */}
        <div className="pt-2 flex flex-wrap items-center justify-center gap-3">
          <button
            type="button"
            onClick={toggleMicrophone}
            aria-label={micEnabled ? 'Couper le microphone' : 'Activer le microphone'}
            className={`inline-flex h-11 items-center gap-2 rounded-full px-4 text-xs font-medium transition-colors duration-150 ${
              micEnabled
                ? 'bg-[var(--color-night-surface)] text-paper hover:bg-cobalt'
                : 'bg-paper text-ink'
            }`}
          >
            {micEnabled ? <Mic className="h-4 w-4" /> : <MicOff className="h-4 w-4" />}
            <span>{micEnabled ? 'Micro actif' : 'Micro coupé'}</span>
          </button>

          <button
            type="button"
            onClick={toggleCamera}
            disabled={audioOnlyMode}
            aria-label={camEnabled ? 'Désactiver la caméra' : 'Activer la caméra'}
            className={`inline-flex h-11 items-center gap-2 rounded-full px-4 text-xs font-medium transition-colors duration-150 ${
              camEnabled && !audioOnlyMode
                ? 'bg-[var(--color-night-surface)] text-paper hover:bg-cobalt'
                : 'bg-paper text-ink'
            } disabled:opacity-50`}
          >
            {camEnabled && !audioOnlyMode ? (
              <Video className="h-4 w-4" />
            ) : (
              <VideoOff className="h-4 w-4" />
            )}
            <span>{camEnabled && !audioOnlyMode ? 'Caméra active' : 'Caméra coupée'}</span>
          </button>

          <button
            type="button"
            onClick={toggleAudioOnlyFallback}
            className={`inline-flex h-11 items-center gap-2 rounded-full px-4 text-xs font-medium transition-colors duration-150 ${
              audioOnlyMode
                ? 'bg-cobalt text-paper'
                : 'bg-[var(--color-night-surface)] text-paper hover:bg-cobalt'
            }`}
          >
            <Headphones className="h-4 w-4" />
            <span>Audio seul</span>
          </button>

          <button
            type="button"
            onClick={handleGuestConsentOrInvite}
            className="inline-flex h-11 items-center gap-2 rounded-full bg-[var(--color-night-surface)] px-4 text-xs font-medium text-paper hover:bg-cobalt"
          >
            <Share2 className="h-4 w-4" />
            <span>{user?.primaryRole === 'PATIENT' ? 'Autoriser et inviter un proche' : 'Inviter un tiers'}</span>
          </button>

          <button
            type="button"
            onClick={handleEndConsultation}
            className="inline-flex h-11 items-center gap-2 rounded-full bg-status-danger px-5 text-xs font-semibold text-paper transition-opacity duration-150 hover:opacity-90"
          >
            <PhoneOff className="h-4 w-4" />
            <span>Terminer</span>
          </button>
        </div>
      </div>

      {/* RIGHT LIGHT PANEL, PANNEAU CLAIR AVEC ONGLETS CHAT, DOSSIER, ORDONNANCE SELON LES DROITS */}
      <aside className="lg:col-span-4 bg-paper text-ink flex flex-col lg:h-screen border-t lg:border-t-0 lg:border-l border-rule">
        <div
          role="tablist"
          aria-label="Outils de consultation"
          className="flex border-b border-rule bg-mist px-4 pt-3 gap-2"
        >
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'CHAT'}
            onClick={() => setActiveTab('CHAT')}
            className={`rounded-t-control px-4 py-2.5 text-xs font-semibold ${
              activeTab === 'CHAT' ? 'bg-paper text-cobalt' : 'text-muted hover:text-ink'
            }`}
          >
            Chat sécurisé
          </button>

          {sessionInfo?.canViewClinicalTabs && (
            <>
              <button
                type="button"
                role="tab"
                aria-selected={activeTab === 'DOSSIER'}
                onClick={() => setActiveTab('DOSSIER')}
                className={`rounded-t-control px-4 py-2.5 text-xs font-semibold ${
                  activeTab === 'DOSSIER' ? 'bg-paper text-cobalt' : 'text-muted hover:text-ink'
                }`}
              >
                Dossier
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={activeTab === 'ORDONNANCE'}
                onClick={() => setActiveTab('ORDONNANCE')}
                className={`rounded-t-control px-4 py-2.5 text-xs font-semibold ${
                  activeTab === 'ORDONNANCE' ? 'bg-paper text-cobalt' : 'text-muted hover:text-ink'
                }`}
              >
                Ordonnance
              </button>
            </>
          )}
        </div>

        {/* TAB 1 : CHAT SECURISE & PARTAGE DE FICHIERS */}
        {activeTab === 'CHAT' && (
          <div className="flex-1 flex flex-col min-h-[380px] overflow-hidden">
            <div className="flex-1 overflow-y-auto p-4 space-y-3">
              {messages.length === 0 ? (
                <p className="rounded-control bg-mist p-4 text-xs text-muted">
                  Échangez des messages chiffrés ou transmettez un compte rendu PDF/image rattaché au dossier médical.
                </p>
              ) : (
                messages.map((m, idx) => {
                  const isMine = m.senderUserId === user?.id;
                  return (
                    <div
                      key={m.id || idx}
                      className={`max-w-[88%] rounded-card p-3 text-xs ${
                        isMine
                          ? 'ml-auto bg-cobalt text-paper'
                          : 'bg-mist text-ink'
                      }`}
                    >
                      <p
                        className={`font-semibold text-[11px] ${
                          isMine ? 'text-paper/85' : 'text-muted'
                        }`}
                      >
                        {m.senderLabel}
                      </p>
                      <p className="mt-1 text-sm">{m.content}</p>
                      <p
                        className={`mt-1 text-[10px] tabular-nums ${
                          isMine ? 'text-paper/75' : 'text-muted'
                        }`}
                      >
                        {formatDateTimeFr(m.sentAt)}
                      </p>
                    </div>
                  );
                })
              )}
            </div>

            <form
              onSubmit={handleSendChat}
              className="border-t border-rule p-3 flex items-center gap-2 bg-paper"
            >
              <label
                title="Joindre un document PDF/PNG/JPEG au dossier"
                className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-control border border-rule text-muted hover:bg-mist hover:text-ink cursor-pointer"
              >
                <Paperclip className="h-4 w-4" />
                <input
                  type="file"
                  accept=".pdf,.png,.jpg,.jpeg"
                  onChange={handleAttachFile}
                  disabled={uploadingFile}
                  className="sr-only"
                />
              </label>
              <input
                type="text"
                value={chatInput}
                onChange={(e) => setChatInput(e.target.value)}
                placeholder="Écrire un message médical…"
                className="h-10 flex-1 rounded-control border border-rule px-3 text-sm text-ink"
              />
              <button
                type="submit"
                aria-label="Envoyer le message"
                className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-control bg-cobalt text-paper hover:bg-deep"
              >
                <Send className="h-4 w-4" />
              </button>
            </form>
          </div>
        )}

        {/* TAB 2 : DOSSIER CLINIQUE (MEDECIN UNIQUEMENT) */}
        {activeTab === 'DOSSIER' && sessionInfo?.canViewClinicalTabs && (
          <div className="flex-1 overflow-y-auto p-5 space-y-4 text-sm">
            {ehrRecord?.allergies && (
              <div className="rounded-control border border-status-danger bg-status-danger-bg p-3 text-xs text-status-danger">
                <p className="font-bold">Allergies signalées</p>
                <p className="mt-0.5">{ehrRecord.allergies}</p>
              </div>
            )}
            <div className="rounded-control bg-mist p-3.5 text-xs space-y-1.5">
              <p>
                <span className="font-semibold">Groupe sanguin :</span>{' '}
                {ehrRecord?.bloodGroup || 'Non renseigné'}
              </p>
              <p>
                <span className="font-semibold">Antécédents :</span>{' '}
                {ehrRecord?.chronicConditions || 'Aucun antécédent noté'}
              </p>
              <p>
                <span className="font-semibold">Traitements en cours :</span>{' '}
                {ehrRecord?.ongoingTreatments || 'Aucun'}
              </p>
            </div>

            <form onSubmit={handleSaveQuickNote} className="space-y-3 pt-2 border-t border-rule">
              <p className="text-xs font-bold text-ink">Note clinique de la séance</p>
              <input
                type="text"
                required
                placeholder="Motif principal"
                value={noteMotif}
                onChange={(e) => setNoteMotif(e.target.value)}
                className="h-9 w-full rounded-control border border-rule px-3 text-xs"
              />
              <textarea
                rows={4}
                required
                placeholder="Observations cliniques et conduite à tenir…"
                value={noteObs}
                onChange={(e) => setNoteObs(e.target.value)}
                className="w-full rounded-control border border-rule p-3 text-xs"
              />
              <button
                type="submit"
                className="h-9 w-full rounded-control bg-cobalt text-xs font-semibold text-paper hover:bg-deep"
              >
                Enregistrer au dossier chiffré
              </button>
              {noteSaved && (
                <p className="text-xs text-status-ok flex items-center gap-1">
                  <CheckCircle2 className="h-3.5 w-3.5" /> Note chiffrée enregistrée.
                </p>
              )}
            </form>
          </div>
        )}

        {/* TAB 3 : ORDONNANCE RAPIDE (MEDECIN UNIQUEMENT) */}
        {activeTab === 'ORDONNANCE' && sessionInfo?.canViewClinicalTabs && (
          <div className="flex-1 overflow-y-auto p-5 space-y-4 text-sm">
            <form onSubmit={handleIssueQuickPrescription} className="space-y-3">
              <p className="text-xs font-bold text-ink">
                Émettre et signer une ordonnance pendant l’appel
              </p>
              <div>
                <label className="block text-xs text-muted mb-1">Spécialité</label>
                <input
                  type="text"
                  required
                  value={rxMedName}
                  onChange={(e) => setRxMedName(e.target.value)}
                  className="h-9 w-full rounded-control border border-rule px-3 text-xs"
                />
              </div>
              <div>
                <label className="block text-xs text-muted mb-1">Forme et dosage</label>
                <input
                  type="text"
                  required
                  value={rxDosage}
                  onChange={(e) => setRxDosage(e.target.value)}
                  className="h-9 w-full rounded-control border border-rule px-3 text-xs"
                />
              </div>
              <div>
                <label className="block text-xs text-muted mb-1">Posologie</label>
                <input
                  type="text"
                  required
                  value={rxPosology}
                  onChange={(e) => setRxPosology(e.target.value)}
                  className="h-9 w-full rounded-control border border-rule px-3 text-xs"
                />
              </div>
              <div>
                <label className="block text-xs text-muted mb-1">Durée (jours)</label>
                <input
                  type="number"
                  min={1}
                  required
                  value={rxDays}
                  onChange={(e) => setRxDays(Number(e.target.value))}
                  className="h-9 w-full rounded-control border border-rule px-3 text-xs"
                />
              </div>
              <button
                type="submit"
                className="h-10 w-full rounded-control bg-cobalt text-xs font-semibold text-paper hover:bg-deep"
              >
                Vérifier les allergies et signer (QR)
              </button>
            </form>

            {rxCreatedCode && (
              <div className="rounded-control bg-status-ok-bg border border-status-ok p-3 text-xs text-status-ok">
                Ordonnance signée avec succès. Code public :{' '}
                <span className="font-mono font-bold">{rxCreatedCode}</span>
              </div>
            )}

            <Link
              to={`/ordonnances?patientId=${sessionInfo.patientUserId}`}
              className="inline-block text-xs font-medium text-cobalt underline"
            >
              Ouvrir l’éditeur complet multi-lignes
            </Link>
          </div>
        )}
      </aside>
    </div>
  );
}
