package com.mycompany.listify;

/** CSV dışa aktarma için güvenli hücre biçimlendirme. */
public final class CsvUtil {

    private CsvUtil() {}

    /**
     * Değeri tırnak içine alır, içindeki tırnakları ikiler. =, +, -, @, sekme veya satır başı
     * ile başlayan değerlerin başına ' eklenir: Excel/Sheets bunları formül olarak
     * çalıştırmaz (CSV formula injection önlemi).
     */
    public static String cell(String s) {
        if (s == null || s.isEmpty()) return "\"\"";
        char first = s.charAt(0);
        String x = (first == '=' || first == '+' || first == '-' || first == '@'
                || first == '\t' || first == '\r') ? "'" + s : s;
        return "\"" + x.replace("\"", "\"\"") + "\"";
    }
}
