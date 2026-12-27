package com.shiwu.mall.order.util;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * 订单 CSV 单元格转义与电子表格公式防护
 */
public final class OrderCsvWriter {

    private OrderCsvWriter() {
    }

    /**
     * 所有单元格加双引号，危险公式前缀按纯文本输出
     */
    public static String row(String... values) {
        return Arrays.stream(values).map(OrderCsvWriter::cell).collect(Collectors.joining(",")) + "\r\n";
    }

    private static String cell(String value) {
        String text = value == null ? "" : value;
        int index = 0;
        boolean controlPrefix = false;
        while (index < text.length() && (Character.isWhitespace(text.charAt(index))
                || Character.isISOControl(text.charAt(index)) || text.charAt(index) == '\uFEFF')) {
            controlPrefix = controlPrefix || Character.isISOControl(text.charAt(index)) || text.charAt(index) == '\uFEFF';
            index++;
        }
        if (controlPrefix
                || (index < text.length() && "=+-@".indexOf(text.charAt(index)) >= 0)) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
