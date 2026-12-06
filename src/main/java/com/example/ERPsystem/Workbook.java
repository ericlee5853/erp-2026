package com.example.ERPsystem;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.util.HtmlUtils;

// Inline strings keep employee numbers intact and prevent user text from becoming formulas.
final class Workbook {
    static void part(ZipOutputStream zip, String name, String xml) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(xml.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    static ResponseEntity<byte[]> write(String name, List<Map<String, Object>> rows) throws IOException {
        var out = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(out)) {
            part(zip, "[Content_Types].xml",
                    """
                            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>
                            """);
            String rel = "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/%s\" Target=\"%s\"/></Relationships>";
            part(zip, "_rels/.rels", rel.formatted("officeDocument", "xl/workbook.xml"));
            part(zip, "xl/_rels/workbook.xml.rels", rel.formatted("worksheet", "worksheets/sheet1.xml"));
            part(zip, "xl/workbook.xml",
                    """
                            <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="ERP" sheetId="1" r:id="rId1"/></sheets></workbook>
                            """);
            var keys = new LinkedHashSet<String>();
            rows.forEach(r -> keys.addAll(r.keySet()));
            StringBuilder xml = new StringBuilder(
                    "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
            line(xml, keys);
            for (var r : rows)
                line(xml, keys.stream().map(r::get).toList());
            part(zip, "xl/worksheets/sheet1.xml", xml.append("</sheetData></worksheet>").toString());
        }
        return ResponseEntity.ok().header("Content-Disposition", "attachment; filename=" + name + ".xlsx")
                .header("Content-Type", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .body(out.toByteArray());
    }

    static void line(StringBuilder xml, Collection<?> values) {
        xml.append("<row>");
        for (Object v : values) {
            if (v instanceof Number)
                xml.append("<c><v>").append(v).append("</v></c>");
            else
                xml.append("<c t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                        .append(HtmlUtils
                                .htmlEscape(Objects.toString(v, "")
                                        .replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]", ""), "UTF-8")
                                .replace("&#39;", "&apos;"))
                        .append("</t></is></c>");
        }
        xml.append("</row>");
    }
}
