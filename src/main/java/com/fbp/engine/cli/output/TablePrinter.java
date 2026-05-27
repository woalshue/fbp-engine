package com.fbp.engine.cli.output;

import java.util.List;
import java.util.Map;
import java.util.Objects;

// 테이블 형식 출력
public class TablePrinter {

    // 헤더와 행으로 테이블 출력
    public static void print(List<String> headers, List<List<String>> rows) {

        // 각 컬럼 최대 너비 계산
        int[] widths = new int[headers.size()];

        for (int i = 0; i < headers.size(); i++) {
            widths[i] = headers.get(i).length();
        }

        for (List<String> row : rows) {
            for (int i = 0; i < row.size() && i < widths.length; i++) {
                String cell = row.get(i);

                if (Objects.nonNull(cell) && cell.length() > widths[i]) {
                    widths[i] = cell.length();
                }
            }
        }

        // 헤더 출력
        StringBuilder header = new StringBuilder();
        for (int i = 0; i < headers.size(); i++) {
            header.append(padRight(headers.get(i), widths[i]));

            if (i < headers.size() - 1) {
                header.append("  ");
            }
        }
        System.out.println(header);

        // 구분선
        StringBuilder separator = new StringBuilder();
        for (int i = 0; i < headers.size(); i++) {
            separator.append("-".repeat(widths[i]));

            if(i < headers.size() - 1) {
                separator.append("  ");
            }
        }
        System.out.println(separator);

        // 행 출력
        for(List<String> row : rows) {
            StringBuilder line = new StringBuilder();

            for(int i = 0; i < headers.size(); i++) {
                String cell = i < row.size() && Objects.nonNull(row.get(i))
                        ? row.get(i)
                        : "";

                line.append(padRight(cell, widths[i]));

                if(i < headers.size() - 1) {
                    line.append("  ");
                }
            }

            System.out.println(line);
        }
    }

    // Map 리스트를 테이블로 출력
    public static void printMaps(List<String> headers, List<Map<String, String>> maps) {
        List<List<String>> rows = maps.stream()
                .map(map -> headers.stream()
                        .map(h -> map.getOrDefault(h, ""))
                        .toList())
                .toList();

        print(headers, rows);
    }

    // 박스 형식 출력 (stats 명령어용)
    public static void printBox(String title, List<String[]> entries) {
        int maxKeyLen   = entries.stream().mapToInt(e -> e[0].length()).max().orElse(0);
        int maxValueLen = entries.stream().mapToInt(e -> e[1].length()).max().orElse(0);
        int boxWidth    = maxKeyLen + maxValueLen + 6;

        String border = "═".repeat(boxWidth);
        System.out.println("╔" + border + "╗");
        System.out.printf("║  %-" + (boxWidth - 2) + "s║%n", title);
        System.out.println("╠" + border + "╣");

        for (String[] entry : entries) {
            String line = String.format("%-" + maxKeyLen + "s  %s", entry[0], entry[1]);
            System.out.printf("║  %-" + (boxWidth - 2) + "s║%n", line);
        }

        System.out.println("╚" + border + "╝");
    }

    private static String padRight(String s, int width) {
        if (Objects.isNull(s)) {
            s = "";
        }

        return String.format("%-" + width + "s", s);
    }
}