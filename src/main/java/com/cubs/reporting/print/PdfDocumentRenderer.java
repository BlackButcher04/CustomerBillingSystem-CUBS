package com.cubs.reporting.print;

import com.cubs.masterdata.companyprofile.CompanyProfile;
import com.cubs.reporting.template.PaperSize;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Renders a document or report to PDF with OpenPDF.
 *
 * <p>This is the layout engine the whole reporting side needed: CUBS_14's preview, the printed
 * documents, and the PDF half of the CUBS_06 and CUBS_12 downloads all go through here. Nothing
 * else in the application decides how paper looks.</p>
 *
 * <p>The page geometry comes from {@link PaperSize}, so the column limit each size imposes and
 * the page it actually prints on always agree.</p>
 */
@Service
public class PdfDocumentRenderer {

    /** 1 mm in PostScript points. */
    private static final float MM = 2.834645669f;

    private static final Color COBALT = new Color(0x1E, 0x46, 0xB3);
    private static final Color INK = new Color(0x0F, 0x17, 0x2A);
    private static final Color MUTED = new Color(0x64, 0x74, 0x8B);
    private static final Color RULE = new Color(0xE2, 0xE8, 0xF0);

    private static final float MARGIN = 14 * MM;

    /** A label and the value printed beside it. */
    public record MetaLine(String label, String value) {
    }

    /** A printed table column. */
    public record PrintColumn(String label, float widthMm) {
    }

    /** Everything needed to lay one document or report out on paper. */
    public record PrintRequest(
            PaperSize paper,
            String title,
            String headerText,
            String footerText,
            CompanyProfile company,
            List<MetaLine> meta,
            List<PrintColumn> columns,
            List<List<String>> rows,
            List<MetaLine> totals) {
    }

    /** Writes the PDF and returns the number of pages produced. */
    public int render(PrintRequest request, Path target) throws IOException {
        return render(request, target, false);
    }

    public int render(PrintRequest request, Path target, boolean documentMargins) throws IOException {
        Rectangle page = pageSize(request.paper());
        float edgeMargin = documentMargins ? 10 * MM : MARGIN;
        Document document = new Document(page, edgeMargin, edgeMargin, edgeMargin, MARGIN);

        try (OutputStream out = Files.newOutputStream(target)) {
            PdfWriter.getInstance(document, out);
            document.open();
            try {
                writeCompanyHeader(document, request);
                writeTitle(document, request);
                writeMeta(document, request.meta());
                writeTable(document, request.columns(), request.rows());
                writeTotals(document, request.totals());
                writeFooter(document, request.footerText());

                return document.getPageNumber();
            } finally {
                // The writer flushes to the stream on close, so the document has to be closed
                // while the stream is still open - not after try-with-resources has shut it.
                if (document.isOpen()) {
                    document.close();
                }
            }
        }
    }

    // ------------------------------------------------------------------ blocks

    private void writeCompanyHeader(Document document, PrintRequest request) throws IOException {
        CompanyProfile company = request.company();
        if (company != null && company.getCompanyName() != null && !company.getCompanyName().isBlank()) {
            Paragraph name = new Paragraph(company.getCompanyName(), font(16, Font.BOLD, COBALT));
            name.setSpacingAfter(2);
            document.add(name);

            List<String> lines = new ArrayList<>();
            if (notBlank(company.getRegistrationNumber())) {
                lines.add("Reg. " + company.getRegistrationNumber());
            }
            if (notBlank(company.getAddress())) {
                lines.add(company.getAddress());
            }
            StringBuilder contact = new StringBuilder();
            if (notBlank(company.getPhoneNumber())) {
                contact.append(company.getPhoneNumber());
            }
            if (notBlank(company.getEmail())) {
                contact.append(contact.isEmpty() ? "" : "  ·  ").append(company.getEmail());
            }
            if (!contact.isEmpty()) {
                lines.add(contact.toString());
            }

            for (String line : lines) {
                document.add(new Paragraph(line, font(9, Font.NORMAL, MUTED)));
            }
        }

        // CUBS_14 rule: the company name, address and logo come from Company Profile.
        if (notBlank(request.headerText())) {
            Paragraph header = new Paragraph(request.headerText(), font(11, Font.BOLD, INK));
            header.setSpacingBefore(8);
            document.add(header);
        }
        document.add(rule());
    }

    private void writeTitle(Document document, PrintRequest request) throws IOException {
        Paragraph title = new Paragraph(request.title(), font(14, Font.BOLD, INK));
        title.setSpacingBefore(6);
        title.setSpacingAfter(6);
        document.add(title);
    }

    private void writeMeta(Document document, List<MetaLine> meta) throws IOException {
        if (meta == null || meta.isEmpty()) {
            return;
        }
        PdfPTable table = new PdfPTable(new float[]{1.1f, 2.4f, 1.1f, 2.4f});
        table.setWidthPercentage(100);
        table.setSpacingAfter(8);

        for (MetaLine line : meta) {
            table.addCell(labelCell(line.label()));
            table.addCell(valueCell(line.value()));
        }
        // Keep the grid rectangular when the number of pairs is odd.
        if (meta.size() % 2 != 0) {
            table.addCell(labelCell(""));
            table.addCell(valueCell(""));
        }
        document.add(table);
    }

    private void writeTable(Document document, List<PrintColumn> columns, List<List<String>> rows)
            throws IOException {
        if (columns == null || columns.isEmpty()) {
            return;
        }

        float[] widths = new float[columns.size()];
        for (int i = 0; i < columns.size(); i++) {
            widths[i] = Math.max(columns.get(i).widthMm(), 8f);
        }

        PdfPTable table = new PdfPTable(widths);
        table.setWidthPercentage(100);
        table.setSpacingBefore(4);
        table.setHeaderRows(1);

        for (PrintColumn column : columns) {
            PdfPCell cell = new PdfPCell(new Phrase(column.label(), font(9, Font.BOLD, Color.WHITE)));
            cell.setBackgroundColor(COBALT);
            cell.setBorderColor(COBALT);
            cell.setPadding(4);
            table.addCell(cell);
        }

        if (rows.isEmpty()) {
            PdfPCell empty = new PdfPCell(new Phrase("No records for this layout.",
                    font(9, Font.NORMAL, MUTED)));
            empty.setColspan(columns.size());
            empty.setBorderColor(RULE);
            empty.setPadding(6);
            table.addCell(empty);
        } else {
            for (List<String> row : rows) {
                for (int i = 0; i < columns.size(); i++) {
                    String value = i < row.size() ? row.get(i) : "";
                    PdfPCell cell = new PdfPCell(new Phrase(value == null ? "" : value,
                            font(9, Font.NORMAL, INK)));
                    cell.setBorderColor(RULE);
                    cell.setPadding(4);
                    table.addCell(cell);
                }
            }
        }
        document.add(table);
    }

    private void writeTotals(Document document, List<MetaLine> totals) throws IOException {
        if (totals == null || totals.isEmpty()) {
            return;
        }
        PdfPTable table = new PdfPTable(new float[]{3.4f, 1.2f});
        table.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.setWidthPercentage(48);
        table.setSpacingBefore(8);

        for (MetaLine line : totals) {
            PdfPCell label = new PdfPCell(new Phrase(line.label(), font(10, Font.BOLD, MUTED)));
            label.setBorder(Rectangle.NO_BORDER);
            label.setHorizontalAlignment(Element.ALIGN_RIGHT);
            label.setPadding(3);
            table.addCell(label);

            PdfPCell value = new PdfPCell(new Phrase(line.value(), font(10, Font.BOLD, INK)));
            value.setBorder(Rectangle.NO_BORDER);
            value.setHorizontalAlignment(Element.ALIGN_RIGHT);
            value.setPadding(3);
            table.addCell(value);
        }
        document.add(table);
    }

    private void writeFooter(Document document, String footerText) throws IOException {
        if (notBlank(footerText)) {
            Paragraph footer = new Paragraph(footerText, font(9, Font.NORMAL, MUTED));
            footer.setSpacingBefore(14);
            document.add(footer);
        }
    }

    // ------------------------------------------------------------------ pieces

    private PdfPCell labelCell(String label) {
        PdfPCell cell = new PdfPCell(new Phrase(label, font(9, Font.BOLD, MUTED)));
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPaddingBottom(3);
        return cell;
    }

    private PdfPCell valueCell(String value) {
        PdfPCell cell = new PdfPCell(new Phrase(value == null ? "" : value, font(9, Font.NORMAL, INK)));
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPaddingBottom(3);
        return cell;
    }

    private Paragraph rule() {
        Paragraph line = new Paragraph(" ", font(2, Font.NORMAL, RULE));
        line.setSpacingBefore(4);
        line.setSpacingAfter(2);
        return line;
    }

    private Font font(float size, int style, Color colour) {
        return FontFactory.getFont(FontFactory.HELVETICA, size, style, colour);
    }

    private Rectangle pageSize(PaperSize paper) {
        return switch (paper) {
            case A4 -> PageSize.A4;
            case A5, FULL_A5 -> PageSize.A5;
        };
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
