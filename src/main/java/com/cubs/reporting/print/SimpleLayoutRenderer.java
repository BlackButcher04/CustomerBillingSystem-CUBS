package com.cubs.reporting.print;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.cubs.reporting.template.PaperSize;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The "simple" trade layouts: a letterhead, a party block, a title block, the lines, and the terms
 * the operator typed on the document.
 *
 * <p>These are not field-list templates. Their furniture - the boxed party block, the amount in a
 * ruled total, the two signature areas - cannot be expressed as columns, so they are drawn here and
 * selected by the format chooser like any other template.</p>
 */
@Component
public class SimpleLayoutRenderer {

    private static final float MARGIN = 36f;
    private static final float DOCUMENT_MARGIN = 10f * 72f / 25.4f;
    private static final int MINIMUM_A4_ITEM_ROWS = 20;
    private static final Color RULE = new Color(0x33, 0x33, 0x33);
    private static final Color MUTED = new Color(0x55, 0x55, 0x55);

    /** Everything a simple layout prints. Values already formatted by the caller. */
    public record Content(
            String companyName,
            String companyRegistration,
            String companyAddress,
            String companyPhone,
            String companyEmail,
            byte[] logo,
            String documentTitle,
            String documentNumber,
            String customerName,
            String customerAddress,
            String attention,
            String telephone,
            String facsimile,
            List<Meta> leftMeta,
            List<Meta> rightMeta,
            String introLine,
            List<String> columns,
            List<List<String>> rows,
            List<String> detailColumns,
            List<List<String>> detailRows,
            String totalLabel,
            String totalValue,
            String amountInWords,
            List<Meta> terms,
            String note,
            String footer,
            String closingLeft,
            String closingRight,
            String signatureLeft,
            String signatureRight,
            String pageText,
            /** Quotation layout: half-width signature rules, terms below the total, no footer rule. */
            boolean quotationLayout) {
    }

    /** One label/value pair, printed as "Label : value". */
    public record Meta(String label, String value) {
    }

    /** Writes the layout and returns the pages produced. */
    public int render(PaperSize paper, Content content, Path target) throws IOException {
        return render(paper, content, target, false);
    }

    /**
     * @param landscape true for the half-page layouts, which are half of A4 - 210 x 148 mm - and
     *                  therefore wider than they are tall
     */
    public int render(PaperSize paper, Content content, Path target, boolean landscape) throws IOException {
        Rectangle page = paper == PaperSize.A5 ? PageSize.A5 : PageSize.A4;
        if (landscape) {
            page = page.rotate();
        }
        Document document = new Document(page, DOCUMENT_MARGIN, DOCUMENT_MARGIN, DOCUMENT_MARGIN, MARGIN);
        try {
            PdfWriter.getInstance(document, Files.newOutputStream(target));
            document.open();
            writeLetterhead(document, content);
            writeBlocks(document, content, paper == PaperSize.A5 && !landscape);
            writeIntro(document, content);
            writeTable(document, content, paper, landscape);
            writeDetail(document, content);
            writeTotals(document, content);
            writeFooter(document, content);
            writeClosing(document, content);
            document.close();
            return document.getPageNumber();
        } catch (DocumentException failure) {
            throw new IOException("The layout could not be written: " + failure.getMessage(), failure);
        }
    }

    // ------------------------------------------------------------------ sections

    private void writeLetterhead(Document document, Content content) throws DocumentException {
        PdfPTable head = new PdfPTable(new float[]{22f, 78f});
        head.setWidthPercentage(100);
        head.setSpacingAfter(6);

        PdfPCell mark = new PdfPCell();
        mark.setBorder(Rectangle.NO_BORDER);
        mark.setVerticalAlignment(Element.ALIGN_MIDDLE);
        if (content.logo() != null && content.logo().length > 0) {
            try {
                Image image = Image.getInstance(content.logo());
                image.scaleToFit(64, 64);
                mark.addElement(image);
            } catch (Exception unreadable) {
                // a broken logo must not cost the document
            }
        }
        head.addCell(mark);

        PdfPCell text = new PdfPCell();
        text.setBorder(Rectangle.NO_BORDER);
        text.addElement(bold(content.companyName(), 15, Color.BLACK));
        String registration = content.companyRegistration();
        if (registration != null && !registration.isBlank()) {
            text.addElement(new Paragraph("(" + registration + ")", font(8, Color.BLACK)));
        }
        addLines(text, content.companyAddress(), 9);
        addLine(text, content.companyPhone(), 9);
        addLine(text, content.companyEmail(), 9);
        head.addCell(text);
        document.add(head);
        document.add(rule(1.4f, 6));
    }

    private void writeBlocks(Document document, Content content, boolean narrow) throws DocumentException {
        PdfPTable blocks = new PdfPTable(new float[]{52f, 48f});
        blocks.setWidthPercentage(100);
        blocks.setSpacingAfter(4);

        PdfPCell party = new PdfPCell();
        party.setBorder(Rectangle.NO_BORDER);
        party.setPaddingTop(4);
        party.addElement(bold(content.customerName(), 10, Color.BLACK));
        addLines(party, content.customerAddress(), 9);
        party.addElement(spacer());
        addLine(party, join("Attn", content.attention()), 9);
        PdfPTable contacts = new PdfPTable(new float[]{50f, 50f});
        contacts.setWidthPercentage(100);
        contacts.addCell(plain(join("TEL", content.telephone()), 9));
        contacts.addCell(plain(join("FAX", content.facsimile()), 9));
        party.addElement(contacts);
        blocks.addCell(party);

        PdfPCell title = new PdfPCell();
        title.setBorder(Rectangle.NO_BORDER);
        if (narrow) {
            // the half page has no room for "CASH SALES : CS-202612-0037" on one line
            title.addElement(bold(content.documentTitle() + " :", 11, Color.BLACK));
            title.addElement(bold(content.documentNumber(), 11, Color.BLACK));
        } else {
            title.addElement(bold(content.documentTitle() + " : " + content.documentNumber(), 12, Color.BLACK));
        }
        title.addElement(spacer());
        title.addElement(metaTable(content.rightMeta()));
        blocks.addCell(title);

        document.add(blocks);
    }

    private void writeIntro(Document document, Content content) throws DocumentException {
        if (content.introLine() != null && !content.introLine().isBlank()) {
            Paragraph intro = new Paragraph(content.introLine(), font(9, Color.BLACK));
            intro.setSpacingBefore(4);
            intro.setSpacingAfter(4);
            document.add(intro);
        }
        if (!content.leftMeta().isEmpty()) {
            document.add(metaTable(content.leftMeta()));
        }
    }

    private void writeTable(Document document, Content content, PaperSize paper, boolean landscape)
            throws DocumentException {
        int columns = content.columns().size();
        float[] widths = columnWidths(columns);
        PdfPTable table = new PdfPTable(widths);
        table.setWidthPercentage(100);
        table.setSpacingBefore(4);

        for (int index = 0; index < columns; index++) {
            PdfPCell header = new PdfPCell(new Phrase(content.columns().get(index), font(9, Color.BLACK)));
            header.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
            header.setBorderColor(RULE);
            header.setPadding(3);
            header.setHorizontalAlignment(index >= 3 ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
            table.addCell(header);
        }
        int printedRows = itemRowCount(content.rows().size(), paper, landscape);
        for (int rowIndex = 0; rowIndex < printedRows; rowIndex++) {
            List<String> row = rowIndex < content.rows().size() ? content.rows().get(rowIndex) : List.of();
            for (int index = 0; index < columns; index++) {
                String value = index < row.size() ? row.get(index) : "";
                PdfPCell cell = new PdfPCell(new Phrase(value == null || value.isEmpty() ? " " : value,
                        font(9, Color.BLACK)));
                cell.setBorder(Rectangle.NO_BORDER);
                cell.setPadding(3);
                cell.setHorizontalAlignment(index >= 3 ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
                table.addCell(cell);
            }
        }
        document.add(table);
    }

    /**
     * How many item rows an A4 portrait simple layout prints. The trade layouts leave a writing
     * area of at least twenty rows, so a short document still has room for a handwritten addition;
     * a longer document keeps all of its rows.
     */
    static int itemRowCount(int actualRows, PaperSize paper, boolean landscape) {
        if (paper == PaperSize.A4 && !landscape) {
            return Math.max(actualRows, MINIMUM_A4_ITEM_ROWS);
        }
        return actualRows;
    }

    /** The allocation detail under the lines: which bills, when, and how much of each. */
    private void writeDetail(Document document, Content content) throws DocumentException {
        if (content.detailColumns() == null || content.detailColumns().isEmpty()) {
            return;
        }
        float[] widths = new float[content.detailColumns().size()];
        for (int index = 0; index < widths.length; index++) {
            widths[index] = index == 0 ? 26f : 24f;
        }
        PdfPTable table = new PdfPTable(widths);
        table.setWidthPercentage(100);
        for (int index = 0; index < widths.length; index++) {
            PdfPCell header = new PdfPCell(new Phrase(content.detailColumns().get(index), font(8, Color.BLACK)));
            header.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
            header.setBorderColor(RULE);
            header.setPadding(2);
            header.setHorizontalAlignment(index >= 2 ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
            table.addCell(header);
        }
        for (List<String> row : content.detailRows()) {
            for (int index = 0; index < widths.length; index++) {
                String value = index < row.size() ? row.get(index) : "";
                PdfPCell cell = new PdfPCell(new Phrase(value == null ? "" : value, font(8, Color.BLACK)));
                cell.setBorder(Rectangle.NO_BORDER);
                cell.setPadding(2);
                cell.setHorizontalAlignment(index >= 2 ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
                table.addCell(cell);
            }
        }
        document.add(table);
    }
    private void writeTotals(Document document, Content content) throws DocumentException {
        PdfPTable footer = new PdfPTable(new float[]{62f, 38f});
        footer.setWidthPercentage(100);
        footer.setSpacingBefore(10);

        PdfPCell terms = new PdfPCell();
        terms.setBorder(content.quotationLayout() ? Rectangle.NO_BORDER : Rectangle.TOP);
        terms.setBorderColor(RULE);
        terms.setPaddingTop(4);
        for (Meta term : content.terms()) {
            if (notBlank(term.value())) {
                terms.addElement(boldPair(term.label(), term.value()));
            }
        }
        addLines(terms, content.note(), 8);
        if (notBlank(content.amountInWords())) {
            terms.addElement(new Paragraph(content.amountInWords(), font(8, MUTED)));
        }

        PdfPCell total = new PdfPCell();
        total.setBorder(Rectangle.TOP);
        total.setBorderColor(RULE);
        total.setPaddingTop(4);
        PdfPTable box = new PdfPTable(new float[]{45f, 55f});
        box.setWidthPercentage(100);
        box.addCell(plain(content.totalLabel(), 10));
        PdfPCell value = new PdfPCell(new Phrase(content.totalValue(), font(11, Color.BLACK)));
        value.setHorizontalAlignment(Element.ALIGN_RIGHT);
        value.setBorder(Rectangle.TOP | Rectangle.BOTTOM | Rectangle.LEFT | Rectangle.RIGHT);
        value.setBorderColor(RULE);
        value.setPadding(4);
        box.addCell(value);
        total.addElement(box);

        if (content.quotationLayout()) {
            PdfPCell top = new PdfPCell();
            top.setBorder(Rectangle.TOP);
            top.setBorderColor(RULE);
            footer.addCell(top);
            footer.addCell(total);
            footer.addCell(terms);
            PdfPCell empty = new PdfPCell();
            empty.setBorder(Rectangle.NO_BORDER);
            footer.addCell(empty);
        } else {
            footer.addCell(terms);
            footer.addCell(total);
        }
        document.add(footer);
    }

    /** The editable closing block: B on a quotation, D on an A4 cash sale. */
    private void writeFooter(Document document, Content content) throws DocumentException {
        if (!notBlank(content.footer())) {
            return;
        }
        PdfPTable footer = new PdfPTable(1);
        footer.setWidthPercentage(100);
        footer.setSpacingBefore(8);

        PdfPCell cell = new PdfPCell();
        cell.setBorder(content.quotationLayout() ? Rectangle.NO_BORDER : Rectangle.TOP);
        cell.setBorderColor(RULE);
        cell.setPaddingTop(4);
        cell.setPaddingLeft(0);
        cell.setPaddingRight(0);
        cell.setPaddingBottom(0);
        addLines(cell, content.footer(), 9);
        footer.addCell(cell);
        document.add(footer);
    }

    private void writeClosing(Document document, Content content) throws DocumentException {
        PdfPTable closing = new PdfPTable(new float[]{50f, 50f});
        closing.setWidthPercentage(100);
        closing.setSpacingBefore(14);

        // Keep the closing notes in their own row, so both signature rules start at the same
        // height even when one note wraps onto more lines than the other.
        if (notBlank(content.closingLeft()) || notBlank(content.closingRight())) {
            PdfPCell leftNote = new PdfPCell();
            leftNote.setBorder(Rectangle.NO_BORDER);
            addLines(leftNote, content.closingLeft(), 9);
            closing.addCell(leftNote);

            PdfPCell rightNote = new PdfPCell();
            rightNote.setBorder(Rectangle.NO_BORDER);
            addLines(rightNote, content.closingRight(), 9);
            closing.addCell(rightNote);
        }

        PdfPCell left = new PdfPCell();
        left.setBorder(Rectangle.NO_BORDER);
        left.addElement(spacer());
        left.addElement(spacer());
        left.addElement(signatureRule(content.quotationLayout()));
        if (notBlank(content.signatureLeft())) {
            left.addElement(bold(content.signatureLeft(), 9, Color.BLACK));
        }
        closing.addCell(left);

        PdfPCell right = new PdfPCell();
        right.setBorder(Rectangle.NO_BORDER);
        if (notBlank(content.closingRight()) || notBlank(content.signatureRight())) {
            right.addElement(spacer());
            right.addElement(spacer());
            right.addElement(signatureRule(content.quotationLayout()));
            addLines(right, content.signatureRight(), 8);
        }
        closing.addCell(right);
        document.add(closing);

        if (notBlank(content.pageText())) {
            Paragraph page = new Paragraph(content.pageText(), font(8, MUTED));
            page.setSpacingBefore(8);
            document.add(page);
        }
    }

    // ------------------------------------------------------------------ helpers

    private PdfPTable metaTable(List<Meta> lines) {
        PdfPTable table = new PdfPTable(new float[]{40f, 60f});
        table.setWidthPercentage(100);
        for (Meta line : lines) {
            if (!notBlank(line.value())) {
                continue;
            }
            table.addCell(plain(line.label() + " :", 9));
            table.addCell(plain(line.value(), 9));
        }
        return table;
    }

    private Paragraph boldPair(String label, String value) {
        Paragraph paragraph = new Paragraph();
        paragraph.add(new Phrase(label + " : ", font(8, Color.BLACK, Font.BOLD)));
        paragraph.add(new Phrase(value, font(8, Color.BLACK)));
        return paragraph;
    }

    private String join(String label, String value) {
        return label + " : " + (value == null ? "" : value);
    }

    private float[] columnWidths(int columns) {
        // description takes the room; the numeric columns are equal and right-aligned
        return switch (columns) {
            case 3 -> new float[]{18f, 62f, 20f};
            case 4 -> new float[]{28f, 24f, 24f, 24f};
            case 6 -> new float[]{8f, 42f, 12f, 14f, 10f, 14f};
            default -> new float[]{10f, 44f, 12f, 14f, 10f, 10f};
        };
    }

    private void addLines(PdfPCell cell, String text, int size) {
        if (text == null || text.isBlank()) {
            return;
        }
        for (String line : text.split("\\r?\\n")) {
            if (!line.isBlank()) {
                cell.addElement(new Paragraph(line.trim(), font(size, Color.BLACK)));
            }
        }
    }

    private void addLine(PdfPCell cell, String text, int size) {
        if (notBlank(text)) {
            cell.addElement(new Paragraph(text.trim(), font(size, Color.BLACK)));
        }
    }

    private PdfPTable rule(float width, float spacing) {
        PdfPTable rule = new PdfPTable(1);
        rule.setWidthPercentage(100);
        PdfPCell cell = new PdfPCell(new Phrase(" ", font(1, Color.WHITE)));
        cell.setBorder(Rectangle.TOP);
        cell.setBorderWidth(width);
        cell.setBorderColor(RULE);
        cell.setPadding(0);
        rule.addCell(cell);
        rule.setSpacingBefore(spacing);
        return rule;
    }

    /**
     * A signature rule spans the left edge of its half of the closing row. The quotation asks for
     * each rule to be half as long, so the two rules read as separate lines rather than one
     * continuous rule across the page.
     */
    private PdfPTable signatureRule(boolean shortRule) {
        PdfPTable rule = rule(0.8f, 2);
        if (shortRule) {
            rule.setWidthPercentage(50);
            rule.setHorizontalAlignment(Element.ALIGN_LEFT);
        }
        return rule;
    }

    private Paragraph spacer() {
        Paragraph paragraph = new Paragraph(" ", font(6, Color.WHITE));
        paragraph.setSpacingAfter(4);
        return paragraph;
    }

    private PdfPCell plain(String text, int size) {
        PdfPCell cell = new PdfPCell(new Phrase(text == null ? "" : text, font(size, Color.BLACK)));
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPadding(2);
        return cell;
    }

    private Paragraph bold(String text, int size, Color colour) {
        return new Paragraph(text == null ? "" : text, font(size, colour, Font.BOLD));
    }

    private Font font(int size, Color colour) {
        return font(size, colour, Font.NORMAL);
    }

    private Font font(int size, Color colour, int style) {
        return new Font(Font.HELVETICA, size, style, colour);
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
