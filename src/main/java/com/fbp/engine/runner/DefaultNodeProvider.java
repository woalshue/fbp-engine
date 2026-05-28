package com.fbp.engine.runner;

import com.fbp.engine.node.*;
import com.fbp.engine.plugin.NodeDescriptor;
import com.fbp.engine.plugin.NodeProvider;

import java.util.List;
import java.util.Map;

// 기본 노드 등록 Provider
public class DefaultNodeProvider implements NodeProvider {

    @Override
    public List<NodeDescriptor> getNodeDescriptors() {
        return List.of(
                new NodeDescriptor("PrintNode", "출력 노드", PrintNode.class,
                        config -> new PrintNode(
                                (String) config.getOrDefault("id", "print-" + System.nanoTime()))),

                new NodeDescriptor("LogNode", "로그 노드", LogNode.class,
                        config -> new LogNode(
                                (String) config.getOrDefault("id", "log-" + System.nanoTime()))),

                new NodeDescriptor("FilterNode", "필터 노드", FilterNode.class,
                        config -> new FilterNode(
                                (String) config.getOrDefault("id", "filter-" + System.nanoTime()),
                                (String) config.getOrDefault("field", "value"),
                                ((Number) config.getOrDefault("threshold", 0.0)).doubleValue())),

                new NodeDescriptor("ThresholdFilterNode", "임계값 필터 노드", ThresholdFilterNode.class,
                        config -> new ThresholdFilterNode(
                                (String) config.getOrDefault("id", "threshold-" + System.nanoTime()),
                                (String) config.getOrDefault("field", "value"),
                                ((Number) config.getOrDefault("threshold", 0.0)).doubleValue())),


                new NodeDescriptor("TimerNode", "타이머 노드", TimerNode.class,
                        config -> new TimerNode(
                                (String) config.getOrDefault("id", "timer-" + System.nanoTime()),
                                ((Number) config.getOrDefault("intervalMs", 1000)).longValue())),

                new NodeDescriptor("AlertNode", "알림 노드", AlertNode.class,
                        config -> new AlertNode(
                                (String) config.getOrDefault("id", "alert-" + System.nanoTime()))),

                new NodeDescriptor("DynamicRouterNode", "동적 라우터 노드", DynamicRouterNode.class,
                        config -> {
                            DynamicRouterNode node = new DynamicRouterNode(
                                    (String) config.getOrDefault("id", "router-" + System.nanoTime()));

                            List<Map<String, Object>> rules = (List<Map<String, Object>>) config.get("rules");
                            if (rules != null) {
                                for (Map<String, Object> rule : rules) {
                                    String field = (String) rule.get("field");
                                    String value = (String) rule.get("value");
                                    String port = (String) rule.get("port");
                                    node.addRule(new RoutingRule(field, "==", value, port));
                                }
                            }
                            return node;
                        }),

                new NodeDescriptor("MqttSubscriberNode", "MQTT 구독 노드", MqttSubscriberNode.class,
                        config -> new MqttSubscriberNode(
                                (String) config.getOrDefault("id", "mqtt-sub-" + System.nanoTime()),
                                config)),

                new NodeDescriptor("MqttPublisherNode", "MQTT 발행 노드", MqttPublisherNode.class,
                        config -> new MqttPublisherNode(
                                (String) config.getOrDefault("id", "mqtt-pub-" + System.nanoTime()),
                                config)),

                new NodeDescriptor("ModbusWriterNode", "Modbus 쓰기 노드", ModbusWriterNode.class,
                        config -> new ModbusWriterNode(
                                (String) config.getOrDefault("id", "modbus-" + System.nanoTime()),
                                config)),

                new NodeDescriptor("RuleNode", "룰 노드", RuleNode.class,
                        config -> new RuleNode(
                                (String) config.getOrDefault("id", "rule-" + System.nanoTime()),
                                (String) config.getOrDefault("condition", "true"))),

                new NodeDescriptor("TransformNode", "변환 노드", TransformNode.class,
                        config -> new TransformNode(
                                (String) config.getOrDefault("id", "transform-" + System.nanoTime()),
                                msg -> msg)), // 기본 변환: 그대로 통과

                new NodeDescriptor("GeneratorNode", "생성 노드", GeneratorNode.class,
                        config -> new GeneratorNode(
                                (String) config.getOrDefault("id", "gen-" + System.nanoTime()))),

                new NodeDescriptor("HealthCheckerNode", "헬스체커 노드", HealthCheckerNode.class,
                        config -> new HealthCheckerNode(
                                (String) config.getOrDefault("id", "health-checker-" + System.nanoTime())))
        );
    }
}