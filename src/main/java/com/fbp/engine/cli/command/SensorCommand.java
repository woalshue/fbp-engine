package com.fbp.engine.cli.command;

import com.fbp.engine.cli.CliContext;
import com.fbp.engine.cli.output.JsonPrinter;
import com.fbp.engine.cli.output.TablePrinter;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// sensor 명령어 처리 - 도메인 통계 조회 (InfluxDB 직접 쿼리)
@Slf4j
public class SensorCommand {

    private final CliContext context;
    private static final DateTimeFormatter FORMATTER_HOUR =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter FORMATTER_DAY =
            DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault());

    public SensorCommand(CliContext context) {
        this.context = context;
    }

    public void execute(String[] args, boolean jsonOutput) {
        if (args.length < 2) {
            this.printHelp();
            return;
        }

        try {
            switch (args[1]) {
                case "list" -> this.list(jsonOutput);
                case "stats" -> this.stats(args, jsonOutput);
                default -> System.out.println("알 수 없는 명령어: " + args[1]);
            }
        } catch (Exception e) {
            System.out.println("오류: " + e.getMessage());
        }
    }

    // sensor list
    private void list(boolean jsonOutput) {
        List<String> sensors = this.context.getInfluxQueryClient().querySensorList();

        if (jsonOutput) {
            JsonPrinter.print(sensors);
            return;
        }

        if (sensors.isEmpty()) {
            System.out.println("등록된 센서가 없습니다.");
            return;
        }

        System.out.println("등록된 센서 목록:");
        sensors.forEach(s -> System.out.println("  - " + s));
    }

    // sensor stats <name> --window <1m|1h|1d> [--range <range>]
    private void stats(String[] args, boolean jsonOutput) {
        if (args.length < 3) {
            System.out.println("사용법: sensor stats <name> --window <1m|1h|1d>");
            return;
        }

        String sensorName = args[2];
        String window = "1h";  // 기본값
        String range = "24h"; // 기본값

        // 옵션 파싱
        for (int i = 3; i < args.length - 1; i++) {
            if ("--window".equals(args[i])) window = args[i + 1];
            if ("--range".equals(args[i])) range = args[i + 1];
        }

        List<Map<String, Object>> results = this.context.getInfluxQueryClient()
                .querySensorStats(sensorName, window, range);

        if (jsonOutput) {
            JsonPrinter.print(results);
            return;
        }

        if (results.isEmpty()) {
            System.out.println("데이터가 없습니다: " + sensorName);
            return;
        }

        System.out.println("Sensor: " + sensorName);
        System.out.println("  Window: " + window + ", Range: last " + range);
        System.out.println();

        boolean isDay = "1d".equals(window);
        DateTimeFormatter formatter = isDay ? FORMATTER_DAY : FORMATTER_HOUR;

        List<String> headers = isDay
                ? List.of("DATE", "AVG", "MIN", "MAX", "COUNT")
                : List.of("TIME", "AVG", "MIN", "MAX", "COUNT");

        List<List<String>> rows = new ArrayList<>();
        for (Map<String, Object> row : results) {
            String time = "";
            Object timeObj = row.get("_time");

            if (timeObj instanceof Instant instant) {
                time = formatter.format(instant);
            } else if (timeObj != null) {
                time = timeObj.toString();
            }

            rows.add(List.of(
                    time,
                    formatDouble(row.get("avg")),
                    formatDouble(row.get("min")),
                    formatDouble(row.get("max")),
                    formatLong(row.get("count"))
            ));
        }

        TablePrinter.print(headers, rows);
    }

    private String formatDouble(Object val) {
        if (val == null) return "-";

        try {
            return String.format("%.1f", ((Number) val).doubleValue());
        } catch (Exception e) {
            return val.toString();
        }
    }

    private String formatLong(Object val) {
        if (val == null) return "-";

        try {
            return String.format("%,d", ((Number) val).longValue());
        } catch (Exception e) {
            return val.toString();
        }
    }

    private void printHelp() {
        System.out.println("사용법: sensor <command> [options]");
        System.out.println("  list                                      - 등록된 센서 목록");
        System.out.println("  stats <name> --window <1m|1h|1d>          - 센서 통계");
        System.out.println("  stats <name> --window 1d --range 7d       - 일별 통계 최근 7일");
    }
}