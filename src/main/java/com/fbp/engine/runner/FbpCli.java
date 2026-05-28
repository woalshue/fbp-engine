package com.fbp.engine.runner;

import com.fbp.engine.cli.CliContext;
import com.fbp.engine.cli.DynamicCompleter;
import com.fbp.engine.cli.command.*;
import lombok.extern.slf4j.Slf4j;
import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.UserInterruptException;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;

// FBP IoT Engine CLI 메인
@Slf4j
public class FbpCli {

    private final CliContext context;
    private final FlowCommand flowCommand;
    private final NodeCommand nodeCommand;
    private final WireCommand wireCommand;
    private final MonitorCommand monitorCommand;
    private final SensorCommand sensorCommand;
    private final SystemCommand systemCommand;
    private final EngineCommand engineCommand;

    public FbpCli(CliContext context) {
        this.context = context;
        this.flowCommand = new FlowCommand(context);
        this.nodeCommand = new NodeCommand(context);
        this.wireCommand = new WireCommand(context);
        this.monitorCommand = new MonitorCommand(context);
        this.sensorCommand = new SensorCommand(context);
        this.systemCommand = new SystemCommand(context);
        this.engineCommand = new EngineCommand(context);
    }

    private String prompt() {
        String eid = this.context.getEngineId();
        return eid != null ? "fbp(" + eid + ")> " : "fbp> ";
    }

    public void start() throws Exception {
        Terminal terminal = TerminalBuilder.builder()
                .system(true)
                .build();

        LineReader reader = LineReaderBuilder.builder()
                .terminal(terminal)
                .completer(new DynamicCompleter(this.context))
                .build();

        this.printBanner();

        // 엔진 연결 확인
        if (!this.context.getRestApiClient().isEngineReachable()) {
            System.out.println("경고: 엔진에 연결할 수 없습니다. (" + this.context.getEngineUrl() + ")");
        }

        // 메인 루프
        while (true) {
            try {
                String line = reader.readLine(this.prompt()).trim();
                if (line.isBlank()) continue;

                this.dispatch(line);

            } catch (UserInterruptException e) {
                // Ctrl+C - 모니터링 중단
                this.monitorCommand.stop();
            } catch (EndOfFileException e) {
                // Ctrl+D - 종료
                this.exit();
                break;
            } catch (Exception e) {
                System.out.println("오류: " + e.getMessage());
            }
        }
    }

    private void dispatch(String line) {
        // --json 옵션 파싱
        boolean jsonOutput = line.contains("--json");
        line = line.replace("--json", "").trim();

        String[] args = line.split("\\s+");
        if (args.length == 0) return;

        switch (args[0]) {
            case "flow" -> this.flowCommand.execute(args, jsonOutput);
            case "node" -> this.nodeCommand.execute(args, jsonOutput);
            case "wire" -> this.wireCommand.execute(args, jsonOutput);
            case "monitor" -> this.monitorCommand.execute(args);
            case "sensor" -> this.sensorCommand.execute(args, jsonOutput);
            case "stats" -> this.systemCommand.execute(args, jsonOutput);
            case "broker" -> this.systemCommand.execute(args, jsonOutput);
            case "influx" -> this.systemCommand.execute(args, jsonOutput);
            case "engine" -> this.engineCommand.execute(args, jsonOutput);
            case "help" -> this.printHelp(args);
            case "exit", "quit" -> {
                this.exit();
                System.exit(0);
            }
            default -> System.out.println("알 수 없는 명령어: " + args[0] + " (help 입력 시 도움말)");
        }
    }

    private void printBanner() {
        System.out.println("╔══════════════════════════════════════╗");
        System.out.println("║     FBP IoT Engine CLI               ║");
        System.out.println("║     'help' 입력 시 도움말               ║");
        System.out.println("╚══════════════════════════════════════╝");
        System.out.println();
    }

    private void printHelp(String[] args) {
        if (args.length > 1) {
            switch (args[1]) {
                case "flow" -> this.flowCommand.execute(new String[]{"flow"}, false);
                case "node" -> this.nodeCommand.execute(new String[]{"node"}, false);
                case "wire" -> this.wireCommand.execute(new String[]{"wire"}, false);
                case "sensor" -> this.sensorCommand.execute(new String[]{"sensor"}, false);
                case "monitor" -> this.monitorCommand.execute(new String[]{"monitor"});
                default -> this.printGeneralHelp();
            }
            return;
        }
        this.printGeneralHelp();
    }

    private void printGeneralHelp() {
        System.out.println("사용 가능한 명령어:");
        System.out.println("  flow    <command>  - 플로우 관리 (topology 포함)");
        System.out.println("  node    <command>  - 노드 조회");
        System.out.println("  wire    <command>  - 연결 조회");
        System.out.println("  monitor <command>  - 실시간 모니터링");
        System.out.println("  sensor  <command>  - 도메인 통계");
        System.out.println("  engine  list       - 분산 엔진 목록 (Part H)");
        System.out.println("  stats              - 엔진 전체 통계");
        System.out.println("  broker  status     - 브로커 연결 상태");
        System.out.println("  influx  status     - InfluxDB 연결 상태");
        System.out.println("  help [command]     - 도움말");
        System.out.println("  exit               - 종료");
        System.out.println();
        System.out.println("옵션: --json  JSON 형식으로 출력");
    }

    private void exit() {
        this.monitorCommand.stop();
        this.context.getInfluxQueryClient().close();
        System.out.println("종료합니다.");
    }

    public static void main(String[] args) throws Exception {
        CliContext context = CliContext.defaultContext();
        new FbpCli(context).start();
    }
}