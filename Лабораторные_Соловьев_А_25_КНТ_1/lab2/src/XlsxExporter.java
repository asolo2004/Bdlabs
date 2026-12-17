import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class XlsxExporter {

    public static void export(List<OrderRecord> records, Path output) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(output))) {
            put(zos, "[Content_Types].xml",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                            "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                            "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                            "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
                            "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
                            "</Types>");

            put(zos, "_rels/.rels",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
                            "</Relationships>");

            put(zos, "xl/workbook.xml",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                            "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
                            "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
                            "<sheets><sheet name=\"Orders\" sheetId=\"1\" r:id=\"rId1\"/></sheets>" +
                            "</workbook>");

            put(zos, "xl/_rels/workbook.xml.rels",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>" +
                            "</Relationships>");

            put(zos, "xl/worksheets/sheet1.xml", buildSheet(records));
        }
    }

    private static String buildSheet(List<OrderRecord> records) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">");
        sb.append("<sheetData>");

        sb.append("<row r=\"1\">");
        sb.append(strCell("A1", "order_id"));
        sb.append(strCell("B1", "order_date"));
        sb.append(strCell("C1", "status"));
        sb.append(strCell("D1", "amount"));
        sb.append(strCell("E1", "is_paid"));
        sb.append("</row>");

        int row = 2;
        for (OrderRecord r : records) {
            sb.append("<row r=\"").append(row).append("\">");
            sb.append(numCell("A" + row, r.orderId));
            sb.append(numCell("B" + row, r.orderDate));
            sb.append(strCell("C" + row, r.status));
            sb.append(numCell("D" + row, r.amount));
            sb.append(strCell("E" + row, r.isPaid ? "true" : "false"));
            sb.append("</row>");
            row++;
        }

        sb.append("</sheetData>");
        sb.append("</worksheet>");
        return sb.toString();
    }

    private static String strCell(String ref, String value) {
        return "<c r=\"" + ref + "\" t=\"inlineStr\"><is><t>" +
                escape(value) + "</t></is></c>";
    }

    private static String numCell(String ref, int value) {
        return "<c r=\"" + ref + "\"><v>" + value + "</v></c>";
    }

    private static String numCell(String ref, double value) {
        return "<c r=\"" + ref + "\"><v>" + value + "</v></c>";
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    private static void put(ZipOutputStream zos, String name, String content) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }
}