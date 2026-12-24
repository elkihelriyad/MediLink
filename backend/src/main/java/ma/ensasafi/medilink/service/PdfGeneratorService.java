package ma.ensasafi.medilink.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import ma.ensasafi.medilink.domain.entity.PaymentTransaction;
import ma.ensasafi.medilink.domain.entity.Prescription;
import ma.ensasafi.medilink.domain.entity.PrescriptionLine;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

@Service
public class PdfGeneratorService {

    private static final Color NIGHT_BLUE = new Color(16, 30, 56);
    private static final Color COBALT_BLUE = new Color(24, 78, 193);
    private static final Color SLATE_MUTED = new Color(64, 85, 116);
    private static final Color MIST_BG = new Color(237, 244, 252);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            .withZone(ZoneId.of("Africa/Casablanca"));

    public byte[] generatePrescriptionPdf(Prescription p, String publicVerifyBaseUrl) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 42, 42, 40, 40);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, NIGHT_BLUE);
            Font subFont = FontFactory.getFont(FontFactory.HELVETICA, 10, SLATE_MUTED);
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10.5f, NIGHT_BLUE);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.BLACK);
            Font monoFont = FontFactory.getFont(FontFactory.COURIER, 8.5f, SLATE_MUTED);

            // Header Table : Clinic & Doctor
            PdfPTable header = new PdfPTable(new float[]{1.2f, 1f});
            header.setWidthPercentage(100);

            PdfPCell left = new PdfPCell();
            left.setBorder(Rectangle.NO_BORDER);
            left.addElement(new Paragraph("MEDILINK — ORDONNANCE MÉDICALE", titleFont));
            left.addElement(new Paragraph(p.getClinic().getName() + " • " + p.getClinic().getCity(), boldFont));
            left.addElement(new Paragraph(p.getClinic().getAddress() + " | Tél. " + p.getClinic().getPhone(), subFont));
            header.addCell(left);

            PdfPCell right = new PdfPCell();
            right.setBorder(Rectangle.NO_BORDER);
            right.setHorizontalAlignment(Element.ALIGN_RIGHT);
            Paragraph docTitle = new Paragraph("Dr " + p.getDoctor().getUser().getFullName(), boldFont);
            docTitle.setAlignment(Element.ALIGN_RIGHT);
            Paragraph docSpec = new Paragraph(p.getDoctor().getSpecialtyName() + "\nN° Ordre : " + p.getDoctor().getLicenseNumber(), subFont);
            docSpec.setAlignment(Element.ALIGN_RIGHT);
            right.addElement(docTitle);
            right.addElement(docSpec);
            header.addCell(right);
            doc.add(header);

            Paragraph sep = new Paragraph(" ");
            sep.setSpacingAfter(6f);
            doc.add(sep);

            // Patient Banner
            PdfPTable patientBox = new PdfPTable(1);
            patientBox.setWidthPercentage(100);
            PdfPCell pCell = new PdfPCell();
            pCell.setBackgroundColor(MIST_BG);
            pCell.setBorderColor(COBALT_BLUE);
            pCell.setPadding(10f);
            String beneficiary = p.getDependent() != null
                    ? p.getDependent().getFullName() + " (mineur représenté par " + p.getPatient().getFullName() + ")"
                    : p.getPatient().getFullName();
            pCell.addElement(new Paragraph("Patient(e) : " + beneficiary, boldFont));
            pCell.addElement(new Paragraph(
                    "Version : v" + p.getVersionNumber()
                            + "   |   Statut : " + p.getStatus().name()
                            + "   |   Émise le : " + DATE_FMT.format(p.getCreatedAt()),
                    subFont));
            patientBox.addCell(pCell);
            doc.add(patientBox);

            doc.add(new Paragraph(" "));

            // Prescription Lines
            int idx = 1;
            for (PrescriptionLine line : p.getLines()) {
                Paragraph med = new Paragraph(
                        idx + ". " + line.getMedicationName() + " — " + line.getDosage()
                                + " (" + line.getAdministrationRoute() + ")",
                        boldFont);
                med.setSpacingBefore(6f);
                doc.add(med);

                Paragraph poso = new Paragraph(
                        "    Posologie : " + line.getPosology() + " — Durée : " + line.getDurationDays() + " jour(s).",
                        bodyFont);
                doc.add(poso);

                if (line.getSpecificInstructions() != null && !line.getSpecificInstructions().isBlank()) {
                    Paragraph instr = new Paragraph("    Consigne : " + line.getSpecificInstructions(), subFont);
                    doc.add(instr);
                }
                idx++;
            }

            if (p.getGeneralInstructions() != null && !p.getGeneralInstructions().isBlank()) {
                Paragraph gen = new Paragraph("\nRecommandations générales : " + p.getGeneralInstructions(), bodyFont);
                gen.setSpacingAfter(12f);
                doc.add(gen);
            }

            doc.add(new Paragraph(" "));

            // Signature & QR Verification block
            if (p.getVerificationCode() != null) {
                String verifyUrl = publicVerifyBaseUrl + "/verifier-ordonnance/" + p.getVerificationCode();
                byte[] qrPng = generateQrCodePng(verifyUrl, 130);

                PdfPTable footer = new PdfPTable(new float[]{2.5f, 1f});
                footer.setWidthPercentage(100);
                footer.setSpacingBefore(18f);

                PdfPCell sigCell = new PdfPCell();
                sigCell.setBorderColor(MIST_BG);
                sigCell.setPadding(10f);
                sigCell.addElement(new Paragraph("Signature électronique de démonstration (MediLink)", boldFont));
                sigCell.addElement(new Paragraph(
                        "Document immuable horodaté le " + (p.getSignedAt() != null ? DATE_FMT.format(p.getSignedAt()) : "—")
                                + " par Dr " + p.getDoctor().getUser().getFullName()
                                + ".\nNote : signature cryptographique applicative de démonstration (non qualifiée eIDAS / Barid eSign).",
                        subFont));
                sigCell.addElement(new Paragraph(
                        "Code public : " + p.getVerificationCode() + "\nSHA-256 : " + p.getSignatureHash(),
                        monoFont));
                footer.addCell(sigCell);

                PdfPCell qrCell = new PdfPCell();
                qrCell.setBorderColor(MIST_BG);
                qrCell.setHorizontalAlignment(Element.ALIGN_CENTER);
                qrCell.setPadding(6f);
                Image qrImg = Image.getInstance(qrPng);
                qrImg.scaleAbsolute(92, 92);
                qrImg.setAlignment(Element.ALIGN_CENTER);
                qrCell.addElement(qrImg);
                Paragraph qrCap = new Paragraph("Vérification publique", subFont);
                qrCap.setAlignment(Element.ALIGN_CENTER);
                qrCell.addElement(qrCap);
                footer.addCell(qrCell);

                doc.add(footer);
            }

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Erreur lors de la génération du PDF d'ordonnance", e);
        }
    }

    public byte[] generateInvoicePdf(PaymentTransaction tx) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 45, 45, 45, 45);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 17, NIGHT_BLUE);
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, NIGHT_BLUE);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 10.5f, Color.BLACK);
            Font subFont = FontFactory.getFont(FontFactory.HELVETICA, 9.5f, SLATE_MUTED);

            doc.add(new Paragraph("MEDILINK — FACTURE / REÇU DE CONSULTATION", titleFont));
            doc.add(new Paragraph(tx.getClinic().getName() + " — " + tx.getClinic().getAddress() + ", " + tx.getClinic().getCity(), subFont));
            doc.add(new Paragraph(" "));

            PdfPTable meta = new PdfPTable(2);
            meta.setWidthPercentage(100);
            meta.addCell(cleanCell("Référence facture : " + (tx.getInvoiceNumber() != null ? tx.getInvoiceNumber() : "EN ATTENTE"), boldFont));
            meta.addCell(cleanCell("Date d'émission : " + DATE_FMT.format(tx.getPaidAt() != null ? tx.getPaidAt() : tx.getCreatedAt()), bodyFont));
            meta.addCell(cleanCell("Patient : " + tx.getPatient().getFullName(), bodyFont));
            meta.addCell(cleanCell("Praticien : Dr " + tx.getAppointment().getDoctor().getUser().getFullName(), bodyFont));
            doc.add(meta);

            doc.add(new Paragraph(" "));

            PdfPTable lines = new PdfPTable(new float[]{3f, 1f});
            lines.setWidthPercentage(100);
            PdfPCell h1 = new PdfPCell(new Phrase("Désignation de l'acte médical", boldFont));
            h1.setBackgroundColor(MIST_BG);
            h1.setPadding(8f);
            PdfPCell h2 = new PdfPCell(new Phrase("Montant (MAD)", boldFont));
            h2.setBackgroundColor(MIST_BG);
            h2.setHorizontalAlignment(Element.ALIGN_RIGHT);
            h2.setPadding(8f);
            lines.addCell(h1);
            lines.addCell(h2);

            String label = "Consultation médicale (" + tx.getAppointment().getMode().name() + ") — "
                    + tx.getAppointment().getDoctor().getSpecialtyName();
            PdfPCell c1 = new PdfPCell(new Phrase(label, bodyFont));
            c1.setPadding(8f);
            PdfPCell c2 = new PdfPCell(new Phrase(tx.getAmountMad().toPlainString() + " MAD", boldFont));
            c2.setHorizontalAlignment(Element.ALIGN_RIGHT);
            c2.setPadding(8f);
            lines.addCell(c1);
            lines.addCell(c2);

            if (tx.getRefundedAmountMad().signum() > 0) {
                PdfPCell r1 = new PdfPCell(new Phrase("Remboursement enregistré", subFont));
                r1.setPadding(8f);
                PdfPCell r2 = new PdfPCell(new Phrase("-" + tx.getRefundedAmountMad().toPlainString() + " MAD", subFont));
                r2.setHorizontalAlignment(Element.ALIGN_RIGHT);
                r2.setPadding(8f);
                lines.addCell(r1);
                lines.addCell(r2);
            }
            doc.add(lines);

            doc.add(new Paragraph(" "));
            doc.add(new Paragraph("Statut du règlement : " + tx.getStatus().name()
                    + " | Mode : Paiement simulé de démonstration (aucun prélèvement bancaire réel).", subFont));

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Erreur lors de la génération de la facture PDF", e);
        }
    }

    private PdfPCell cleanCell(String text, Font font) {
        PdfPCell c = new PdfPCell(new Phrase(text, font));
        c.setBorder(Rectangle.NO_BORDER);
        c.setPadding(5f);
        return c;
    }

    private byte[] generateQrCodePng(String content, int size) throws Exception {
        QRCodeWriter writer = new QRCodeWriter();
        BitMatrix matrix = writer.encode(content, BarcodeFormat.QR_CODE, size, size);
        ByteArrayOutputStream pngOut = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", pngOut);
        return pngOut.toByteArray();
    }
}
