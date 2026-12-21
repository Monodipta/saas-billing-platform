package com.billing.invoice.service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.util.Locale;

import org.springframework.stereotype.Service;

import com.billing.invoice.entity.Invoice;
import com.billing.invoice.entity.InvoiceLineItem;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

/**
 * Generates crisp PDF invoices using OpenPDF.
 */
@Service
public class PdfGenerationService {

    public byte[] generateInvoicePdf(Invoice invoice) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 48, 48, 48, 48);
            PdfWriter.getInstance(document, out);
            document.open();

            Font titleFont = new Font(Font.HELVETICA, 22, Font.BOLD, new Color(15, 23, 42));
            Font subtitleFont = new Font(Font.HELVETICA, 10, Font.NORMAL, new Color(100, 116, 139));
            Font headerFont = new Font(Font.HELVETICA, 10, Font.BOLD, Color.WHITE);
            Font bodyFont = new Font(Font.HELVETICA, 10, Font.NORMAL, new Color(30, 41, 59));
            Font boldFont = new Font(Font.HELVETICA, 11, Font.BOLD, new Color(15, 23, 42));

            Paragraph title = new Paragraph("BILLING PLATFORM INVOICE", titleFont);
            document.add(title);
            document.add(new Paragraph("Multi-Tenant SaaS Billing & Subscription Engine", subtitleFont));
            document.add(new Paragraph(" "));

            PdfPTable meta = new PdfPTable(2);
            meta.setWidthPercentage(100);
            meta.addCell(metaCell("Invoice Number: " + invoice.getInvoiceNumber(), boldFont));
            meta.addCell(metaCell("Status: " + invoice.getStatus(), boldFont));
            meta.addCell(metaCell("Tenant ID: " + invoice.getTenantId(), bodyFont));
            meta.addCell(metaCell("Billing Cycle: " + invoice.getBillingCycle(), bodyFont));
            meta.addCell(metaCell("Plan: " + invoice.getPlanCode(), bodyFont));
            meta.addCell(metaCell("Due Date: " + invoice.getDueDate(), bodyFont));
            document.add(meta);
            document.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(new float[] { 4f, 1.2f, 1.6f, 1.6f });
            table.setWidthPercentage(100);
            Color darkHeader = new Color(30, 41, 59);
            table.addCell(headerCell("Description", headerFont, darkHeader, Element.ALIGN_LEFT));
            table.addCell(headerCell("Qty", headerFont, darkHeader, Element.ALIGN_RIGHT));
            table.addCell(headerCell("Unit Price", headerFont, darkHeader, Element.ALIGN_RIGHT));
            table.addCell(headerCell("Amount", headerFont, darkHeader, Element.ALIGN_RIGHT));

            for (InvoiceLineItem item : invoice.getLineItems()) {
                table.addCell(bodyCell(item.getDescription(), bodyFont, Element.ALIGN_LEFT));
                table.addCell(bodyCell(String.valueOf(item.getQuantity()), bodyFont, Element.ALIGN_RIGHT));
                table.addCell(bodyCell(formatUsd(item.getUnitPriceCents()), bodyFont, Element.ALIGN_RIGHT));
                table.addCell(bodyCell(formatUsd(item.getAmountCents()), bodyFont, Element.ALIGN_RIGHT));
            }

            document.add(table);
            document.add(new Paragraph(" "));

            Paragraph total = new Paragraph("Total Due: " + formatUsd(invoice.getTotalAmountCents()), titleFont);
            total.setAlignment(Element.ALIGN_RIGHT);
            document.add(total);

            document.add(new Paragraph(" "));
            Paragraph usage = new Paragraph(
                    "Metered Usage Summary — API Calls: " + invoice.getApiCallsUsed()
                            + " | Storage (GB): " + invoice.getStorageGbUsed(),
                    subtitleFont);
            document.add(usage);

            document.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate invoice PDF", ex);
        }
    }

    private PdfPCell metaCell(String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBorder(PdfPCell.NO_BORDER);
        cell.setPadding(4);
        return cell;
    }

    private PdfPCell headerCell(String text, Font font, Color bg, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(bg);
        cell.setHorizontalAlignment(align);
        cell.setPadding(8);
        return cell;
    }

    private PdfPCell bodyCell(String text, Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setHorizontalAlignment(align);
        cell.setPadding(8);
        cell.setBorderColor(new Color(226, 232, 240));
        return cell;
    }

    private String formatUsd(long cents) {
        return String.format(Locale.US, "$%.2f", cents / 100.0);
    }
}
