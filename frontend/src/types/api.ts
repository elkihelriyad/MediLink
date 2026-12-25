export type SystemRole =
  | 'PATIENT'
  | 'DOCTOR'
  | 'SECRETARY'
  | 'CLINIC_ADMIN'
  | 'SUPER_ADMIN';

export type AppointmentMode = 'IN_PERSON' | 'VIDEO' | 'BOTH';

export type AppointmentStatus =
  | 'LOCKED'
  | 'CONFIRMED'
  | 'IN_PROGRESS'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'EXPIRED'
  | 'NO_SHOW';

export interface ClinicDto {
  id: string;
  code: string;
  name: string;
  city: string;
  address: string;
  phone: string;
  email: string;
  timezone: string;
  cancellationCutoffHours: number;
  lateCancellationFeeMad: number;
  active: boolean;
}

export interface ClinicRoleBadge {
  clinicId: string;
  clinicCode: string;
  clinicName: string;
  role: string;
}

export interface UserProfileDto {
  id: string;
  email: string;
  phone: string | null;
  firstName: string;
  lastName: string;
  cinOrIdentifier: string | null;
  birthDate: string | null;
  primaryRole: SystemRole;
  emailVerified: boolean;
  twoFactorEnabled: boolean;
  totpEnrolled?: boolean;
  notifyEmail: boolean;
  notifySms: boolean;
  notifyWeb: boolean;
  preferredLanguage: string;
  doctorId?: string | null;
  clinicMemberships: ClinicRoleBadge[];
}

export interface AuthResponseDto {
  status: 'AUTHENTICATED' | 'OTP_REQUIRED' | 'TWO_FACTOR_REQUIRED';
  accessToken?: string;
  refreshToken?: string;
  challengeToken?: string;
  channel?: string;
  maskedDestination?: string;
  expiresInMinutes?: number;
  delivered?: boolean;
  totpEnrolled?: boolean;
  totpSecretManual?: string;
  totpProvisioningUri?: string;
  user?: UserProfileDto;
  message?: string;
}

export interface DoctorSummaryDto {
  id: string;
  userId: string;
  fullName: string;
  licenseNumber: string;
  specialtyCode: string;
  specialtyName: string;
  biography: string;
  consultationFeeMad: number;
  teleconsultationFeeMad: number;
  teleconsultationEnabled: boolean;
  acceptingNewPatients: boolean;
  clinics: ClinicDto[];
}

export interface AvailableSlotDto {
  startTime: string;
  endTime: string;
  clinicId: string;
  clinicName: string;
  clinicCity: string;
  doctorId: string;
  doctorName: string;
  allowedMode: AppointmentMode;
  available: boolean;
  statusLabel: string;
  feeMad: number;
}

export interface AppointmentDto {
  id: string;
  doctorId: string;
  doctorName: string;
  doctorSpecialty: string;
  clinicId: string;
  clinicCode: string;
  clinicName: string;
  clinicCity: string;
  patientUserId: string;
  patientName: string;
  dependentId: string | null;
  dependentName: string | null;
  startTime: string;
  endTime: string;
  durationMinutes: number;
  mode: AppointmentMode;
  status: AppointmentStatus;
  lockExpiresAt: string | null;
  feeMad: number;
  netPayableMad?: number;
  discountAmountMad?: number;
  timezoneId?: string;
  scheduleVersion?: number;
  cancellationFeeMad: number;
  insuranceDeclared: string | null;
  patientConfirmedAttendance: boolean;
  reason: string | null;
  paymentStatus: string;
  invoiceNumber: string | null;
  teleconsultationRoomCode: string | null;
}

export interface DependentDto {
  id: string;
  firstName: string;
  lastName: string;
  birthDate: string;
  gender: string | null;
  relationship: string;
  delegatedToEmail: string | null;
  delegationActive: boolean;
  minor: boolean;
}

export interface MedicalRecordDto {
  id: string;
  patientUserId: string;
  patientName: string;
  birthDate: string | null;
  bloodGroup: string | null;
  allergies: string | null;
  chronicConditions: string | null;
  surgicalHistory: string | null;
  familyHistory: string | null;
  ongoingTreatments: string | null;
  vaccines: string | null;
  lastVitalsJson: string | null;
  maskedSectionsApplied: string[];
  emergencyAccessActive: boolean;
  updatedAt: string;
  notes: ConsultationNoteDto[];
  documents: MedicalDocumentDto[];
}

export interface ConsultationNoteDto {
  id: string;
  appointmentId: string | null;
  doctorId: string;
  doctorName: string;
  clinicName: string;
  chiefComplaint: string;
  clinicalObservations: string;
  diagnosis: string | null;
  treatmentPlan: string | null;
  vitalsJson: string | null;
  createdAt: string;
}

export interface MedicalDocumentDto {
  id: string;
  category: string;
  title: string;
  originalFilename: string;
  mimeType: string;
  sizeBytes: number;
  sha256Checksum: string;
  securityScanStatus: string;
  clinicName: string | null;
  createdAt: string;
}

export interface MedicationCatalogItemDto {
  id: string;
  cisCode: string;
  name: string;
  activeSubstance: string;
  allergenFamily: string | null;
  formAndDosage: string;
  defaultPosology: string | null;
  interactionSubstances: string | null;
}

export interface PrescriptionLineDto {
  id?: string;
  lineOrder: number;
  medicationName: string;
  activeSubstance: string;
  dosage: string;
  posology: string;
  administrationRoute: string;
  durationDays: number;
  specificInstructions: string;
}

export interface PrescriptionDto {
  id: string;
  patientUserId: string;
  patientName: string;
  dependentName: string | null;
  doctorId: string;
  doctorName: string;
  doctorLicense: string;
  doctorSpecialty: string;
  clinicId: string;
  clinicName: string;
  appointmentId: string | null;
  versionNumber: number;
  previousVersionId: string | null;
  status: 'DRAFT' | 'SIGNED' | 'SUPERSEDED';
  generalInstructions: string | null;
  safetyAlerts: string[];
  signatureHash: string | null;
  verificationCode: string | null;
  signedAt: string | null;
  validUntil: string | null;
  createdAt: string;
  lines: PrescriptionLineDto[];
}

export interface PaymentTransactionDto {
  id: string;
  appointmentId: string;
  patientName: string;
  doctorName: string;
  clinicName: string;
  amountMad: number;
  refundedAmountMad: number;
  currency: string;
  paymentMethod: string;
  simulationScenario: string | null;
  cardLast4Masked: string | null;
  status: string;
  invoiceNumber: string | null;
  failureReason: string | null;
  paidAt: string | null;
  createdAt: string;
}

export interface NotificationDto {
  id: string;
  channel: string;
  category: string;
  title: string;
  content: string;
  actionUrl: string | null;
  deliveryStatus: string;
  readAt: string | null;
  createdAt: string;
}

export interface AuditLogDto {
  id: number;
  actorEmail: string | null;
  actorRole: string | null;
  clinicId: string | null;
  action: string;
  resourceType: string;
  resourceId: string | null;
  ipAddress: string | null;
  details: string | null;
  anomalyAlert: boolean;
  previousHash: string;
  entryHash: string;
  occurredAt: string;
}
