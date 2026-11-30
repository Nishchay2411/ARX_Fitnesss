package com.arxfitness.gym.service;

import com.arxfitness.gym.model.Expense;
import com.arxfitness.gym.model.Payment;
import com.itextpdf.io.font.PdfEncodings;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@Service
public class ReportService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DeviceRgb GOLD = new DeviceRgb(0xC9, 0xA0, 0x2C);
    private static final DeviceRgb BLACK = new DeviceRgb(0x1A, 0x1A, 0x1A);
    private static final DeviceRgb WHITE = new DeviceRgb(0xFF, 0xFF, 0xFF);

    private static final List<String> UNICODE_FONT_CANDIDATES = List.of(
        "C:\\Windows\\Fonts\\arial.ttf",
        "C:\\Windows\\Fonts\\segoeui.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
        "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf"
    );

    @SuppressWarnings("unchecked")
    public byte[] generatePdfReport(Map<String, Object> data) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PdfWriter writer = new PdfWriter(baos);
        PdfDocument pdf = new PdfDocument(writer);
        Document doc = new Document(pdf);

        String currencyPrefix = "INR ";
        for (String fontPath : UNICODE_FONT_CANDIDATES) {
            if (Files.exists(Path.of(fontPath))) {
                try {
                    PdfFont unicodeFont = PdfFontFactory.createFont(fontPath, PdfEncodings.IDENTITY_H);
                    doc.setFont(unicodeFont);
                    currencyPrefix = "₹";
                    break;
                } catch (Exception ignored) {
                    // Try next candidate
                }
            }
        }

        Paragraph title = new Paragraph("ARX FITNESS")
            .setFontSize(22)
            .setBold()
            .setTextAlignment(TextAlignment.CENTER)
            .setFontColor(GOLD);
        doc.add(title);

        Paragraph subtitle = new Paragraph("Financial Report")
            .setFontSize(14)
            .setTextAlignment(TextAlignment.CENTER);
        doc.add(subtitle);

        Paragraph period = new Paragraph(String.valueOf(data.get("period")))
            .setFontSize(12)
            .setTextAlignment(TextAlignment.CENTER)
            .setItalic();
        doc.add(period);
        doc.add(new Paragraph("\n"));

        addSummarySection(doc, data, currencyPrefix);

        List<Payment> payments = (List<Payment>) data.get("payments");
        if (payments != null && !payments.isEmpty()) {
            doc.add(new Paragraph("Revenue Breakdown").setBold().setFontSize(13).setFontColor(GOLD));
            Table table = new Table(new float[]{3, 2, 2, 2, 2});
            table.setWidth(UnitValue.createPercentValue(100));
            addHeaderCell(table, "Member");
            addHeaderCell(table, "Date");
            addHeaderCell(table, "Plan");
            addHeaderCell(table, "Method");
            addHeaderCell(table, "Amount");
            for (Payment p : payments) {
                table.addCell(p.getMember().getFullName());
                table.addCell(p.getPaymentDate().format(DATE_FMT));
                table.addCell(p.getMembership().getPlanName());
                table.addCell(p.getPaymentMethod().name());
                table.addCell(currencyPrefix + p.getAmount());
            }
            doc.add(table);
            doc.add(new Paragraph("\n"));
        }

        List<Expense> expenses = (List<Expense>) data.get("expenses");
        if (expenses != null && !expenses.isEmpty()) {
            doc.add(new Paragraph("Expense Breakdown").setBold().setFontSize(13).setFontColor(GOLD));
            Table table = new Table(new float[]{4, 2, 2, 2});
            table.setWidth(UnitValue.createPercentValue(100));
            addHeaderCell(table, "Title");
            addHeaderCell(table, "Category");
            addHeaderCell(table, "Date");
            addHeaderCell(table, "Amount");
            for (Expense e : expenses) {
                table.addCell(e.getTitle());
                table.addCell(e.getCategoryName());
                table.addCell(e.getExpenseDate().format(DATE_FMT));
                table.addCell(currencyPrefix + e.getAmount());
            }
            doc.add(table);
        }

        doc.add(new Paragraph("\nGenerated: " + data.get("generatedAt")).setItalic().setFontSize(9));
        doc.close();
        return baos.toByteArray();
    }

    private void addSummarySection(Document doc, Map<String, Object> data, String currencyPrefix) {
        Table summary = new Table(new float[]{3, 2});
        summary.setWidth(UnitValue.createPercentValue(55));
        addSummaryRow(summary, "Total Revenue", currencyPrefix + data.get("totalRevenue"));
        addSummaryRow(summary, "Total Expenses", currencyPrefix + data.get("totalExpenses"));
        addSummaryRow(summary, "Net Profit", currencyPrefix + data.get("totalProfit"));
        doc.add(summary);
        doc.add(new Paragraph("\n"));
    }

    private void addHeaderCell(Table table, String text) {
        Cell cell = new Cell().add(new Paragraph(text).setBold()).setBackgroundColor(BLACK).setFontColor(WHITE);
        table.addHeaderCell(cell);
    }

    private void addSummaryRow(Table table, String label, String value) {
        table.addCell(new Cell().add(new Paragraph(label).setBold()));
        table.addCell(new Cell().add(new Paragraph(value)));
    }

    @SuppressWarnings("unchecked")
    public byte[] generateExcelReport(Map<String, Object> data) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            XSSFSheet summarySheet = wb.createSheet("Summary");
            XSSFCellStyle headerStyle = createHeaderStyle(wb);
            XSSFCellStyle goldStyle = createGoldStyle(wb);

            Row titleRow = summarySheet.createRow(0);
            org.apache.poi.ss.usermodel.Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue("ARX FITNESS - " + data.get("period"));
            titleCell.setCellStyle(goldStyle);
            summarySheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 3));

            int r = 2;
            addExcelRow(summarySheet, r++, headerStyle, "Metric", "Value (INR)");
            addExcelRow(summarySheet, r++, null, "Total Revenue", "₹" + data.get("totalRevenue"));
            addExcelRow(summarySheet, r++, null, "Total Expenses", "₹" + data.get("totalExpenses"));
            addExcelRow(summarySheet, r++, null, "Net Profit", "₹" + data.get("totalProfit"));
            summarySheet.autoSizeColumn(0);
            summarySheet.autoSizeColumn(1);

            List<Payment> payments = (List<Payment>) data.get("payments");
            XSSFSheet paySheet = wb.createSheet("Revenue");
            Row payHeader = paySheet.createRow(0);
            String[] payHeaders = {"Member", "Date", "Plan", "Payment Method", "Payment Type", "Amount (₹)"};
            for (int i = 0; i < payHeaders.length; i++) {
                org.apache.poi.ss.usermodel.Cell c = payHeader.createCell(i);
                c.setCellValue(payHeaders[i]);
                c.setCellStyle(headerStyle);
            }
            int pr = 1;
            if (payments != null) {
                for (Payment p : payments) {
                    Row row = paySheet.createRow(pr++);
                    row.createCell(0).setCellValue(p.getMember().getFullName());
                    row.createCell(1).setCellValue(p.getPaymentDate().format(DATE_FMT));
                    row.createCell(2).setCellValue(p.getMembership().getPlanName());
                    row.createCell(3).setCellValue(p.getPaymentMethod().name());
                    row.createCell(4).setCellValue(p.getPaymentType().toString());
                    row.createCell(5).setCellValue(p.getAmount().doubleValue());
                }
            }
            for (int i = 0; i < payHeaders.length; i++) paySheet.autoSizeColumn(i);

            List<Expense> expenses = (List<Expense>) data.get("expenses");
            XSSFSheet expSheet = wb.createSheet("Expenses");
            Row expHeader = expSheet.createRow(0);
            String[] expHeaders = {"Title", "Category", "Date", "Amount (₹)", "Description"};
            for (int i = 0; i < expHeaders.length; i++) {
                org.apache.poi.ss.usermodel.Cell c = expHeader.createCell(i);
                c.setCellValue(expHeaders[i]);
                c.setCellStyle(headerStyle);
            }
            int er = 1;
            if (expenses != null) {
                for (Expense e : expenses) {
                    Row row = expSheet.createRow(er++);
                    row.createCell(0).setCellValue(e.getTitle());
                    row.createCell(1).setCellValue(e.getCategoryName());
                    row.createCell(2).setCellValue(e.getExpenseDate().format(DATE_FMT));
                    row.createCell(3).setCellValue(e.getAmount().doubleValue());
                    row.createCell(4).setCellValue(e.getDescription() != null ? e.getDescription() : "");
                }
            }
            for (int i = 0; i < expHeaders.length; i++) expSheet.autoSizeColumn(i);

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            wb.write(baos);
            return baos.toByteArray();
        }
    }

    private XSSFCellStyle createHeaderStyle(XSSFWorkbook wb) {
        XSSFCellStyle style = wb.createCellStyle();
        XSSFFont font = wb.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(new XSSFColor(new byte[]{(byte)0x1A, (byte)0x1A, (byte)0x1A}, null));
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private XSSFCellStyle createGoldStyle(XSSFWorkbook wb) {
        XSSFCellStyle style = wb.createCellStyle();
        XSSFFont font = wb.createFont();
        font.setBold(true);
        font.setFontHeightInPoints((short) 14);
        style.setFont(font);
        style.setFillForegroundColor(new XSSFColor(new byte[]{(byte)0xC9, (byte)0xA0, (byte)0x2C}, null));
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private void addExcelRow(XSSFSheet sheet, int rowNum, XSSFCellStyle style, String... values) {
        Row row = sheet.createRow(rowNum);
        for (int i = 0; i < values.length; i++) {
            org.apache.poi.ss.usermodel.Cell cell = row.createCell(i);
            cell.setCellValue(values[i]);
            if (style != null) cell.setCellStyle(style);
        }
    }
}
