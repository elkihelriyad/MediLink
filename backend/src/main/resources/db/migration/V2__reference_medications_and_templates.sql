-- =============================================================================
-- MediLink — V2 : Referentiel medicaments (allergenes & interactions) et modeles multilingues
-- =============================================================================

INSERT INTO medication_catalog (id, cis_code, name, active_substance, allergen_family, form_and_dosage, default_posology, interaction_substances) VALUES
('10000000-0000-0000-0000-000000000001', 'MA-CIS-1001', 'Amoxicilline Sothema 1 g', 'Amoxicilline', 'Penicillines', 'Comprimé dispersible 1 g', '1 comprimé matin et soir au cours des repas', 'Methotrexate,Allopurinol'),
('10000000-0000-0000-0000-000000000002', 'MA-CIS-1002', 'Augmentin Adulte 1 g / 125 mg', 'Amoxicilline + Acide clavulanique', 'Penicillines', 'Sachet-dose 1 g / 125 mg', '1 sachet 2 à 3 fois par jour', 'Methotrexate,Warfarine'),
('10000000-0000-0000-0000-000000000003', 'MA-CIS-1003', 'Doliprane 1000 mg', 'Paracetamol', 'Paracetamol', 'Comprimé sécable 1000 mg', '1 comprimé toutes les 6 à 8 heures si douleur ou fièvre (max 3 g/j)', 'Warfarine'),
('10000000-0000-0000-0000-000000000004', 'MA-CIS-1004', 'Aspegic Adulte 500 mg', 'Acide acetylsalicylique', 'Aspirine / AINS', 'Poudre pour solution buvable 500 mg', '1 sachet jusqu''à 3 fois par jour', 'Ibuprofene,Warfarine,Clopidogrel'),
('10000000-0000-0000-0000-000000000005', 'MA-CIS-1005', 'Ibuprofène Laprophan 400 mg', 'Ibuprofene', 'Aspirine / AINS', 'Comprimé pelliculé 400 mg', '1 comprimé au milieu du repas, maximum 3 par jour', 'Acide acetylsalicylique,Warfarine,Ramipril'),
('10000000-0000-0000-0000-000000000006', 'MA-CIS-1006', 'Metformine Cooper 850 mg', 'Metformine', 'Biguanides', 'Comprimé pelliculé 850 mg', '1 comprimé matin et soir pendant ou à la fin du repas', 'Produits de contraste iodes'),
('10000000-0000-0000-0000-000000000007', 'MA-CIS-1007', 'Ramipril 5 mg', 'Ramipril', 'IEC', 'Comprimé sécable 5 mg', '1 comprimé chaque matin à heure fixe', 'Ibuprofene,Spironolactone'),
('10000000-0000-0000-0000-000000000008', 'MA-CIS-1008', 'Amlodipine 5 mg', 'Amlodipine', 'Inhibiteurs calciques', 'Gélule 5 mg', '1 gélule par jour avec un verre d''eau', 'Clarithromycine'),
('10000000-0000-0000-0000-000000000009', 'MA-CIS-1009', 'Azithromycine 250 mg', 'Azithromycine', 'Macrolides', 'Comprimé pelliculé 250 mg', '2 comprimés en prise unique le 1er jour puis 1 comprimé/j pendant 4 jours', 'Warfarine,Amiodarone'),
('10000000-0000-0000-0000-000000000010', 'MA-CIS-1010', 'Oméprazole 20 mg', 'Omeprazole', 'IPP', 'Gélule gastro-résistante 20 mg', '1 gélule le matin à jeun 20 minutes avant le petit-déjeuner', 'Clopidogrel'),
('10000000-0000-0000-0000-000000000011', 'MA-CIS-1011', 'Ventoline 100 µg/dose', 'Salbutamol', 'Beta-2 mimetiques', 'Suspension pour inhalation en flacon pressurisé', '1 à 2 bouffées en cas de gêne respiratoire (max 8 bouffées/24 h)', 'Propranolol'),
('10000000-0000-0000-0000-000000000012', 'MA-CIS-1012', 'Warfarine 5 mg', 'Warfarine', 'AVK', 'Comprimé sécable 5 mg', 'Posologie strictement adaptée selon le dernier INR', 'Acide acetylsalicylique,Ibuprofene,Paracetamol,Azithromycine');

INSERT INTO notification_templates (id, clinic_id, template_code, channel, language, subject_template, body_template) VALUES
('20000000-0000-0000-0000-000000000001', NULL, 'APPOINTMENT_REMINDER', 'EMAIL', 'fr', 'Rappel de votre rendez-vous MediLink — {{clinicName}}', 'Bonjour {{patientName}}, nous vous rappelons votre consultation avec {{doctorName}} le {{dateTime}} ({{mode}}). Confirmez votre présence en un clic : {{confirmUrl}}'),
('20000000-0000-0000-0000-000000000002', NULL, 'APPOINTMENT_REMINDER', 'EMAIL', 'ar', 'تذكير بموعدكم الطبي عبر MediLink — {{clinicName}}', 'مرحباً {{patientName}}، نذكركم بموعد الاستشارة مع {{doctorName}} بتاريخ {{dateTime}} ({{mode}}). يرجى تأكيد الحضور عبر الرابط: {{confirmUrl}}'),
('20000000-0000-0000-0000-000000000003', NULL, 'APPOINTMENT_REMINDER', 'EMAIL', 'en', 'MediLink Appointment Reminder — {{clinicName}}', 'Hello {{patientName}}, this is a reminder for your appointment with {{doctorName}} on {{dateTime}} ({{mode}}). Confirm in one click: {{confirmUrl}}'),
('20000000-0000-0000-0000-000000000004', NULL, 'APPOINTMENT_REMINDER', 'SMS', 'fr', NULL, 'MediLink: RDV avec {{doctorName}} ({{clinicName}}) le {{dateTime}}. Confirmez: {{confirmUrl}}'),
('20000000-0000-0000-0000-000000000005', NULL, 'WAITLIST_OFFER', 'WEB', 'fr', 'Un créneau vient de se libérer', 'Un créneau avec {{doctorName}} le {{dateTime}} vous est réservé en priorité pendant 10 minutes.');
