package com.fbp.engine.core;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

@Slf4j
public class MqttClientPool {

    private final String brokerUrl;
    private final String clientIdPrefix;

    @Getter
    private final int qos;

    private final BlockingQueue<MqttClient> pubPool;
    private final BlockingQueue<MqttClient> subPool;

    private final List<MqttClient> allClients = new ArrayList<>();

    private final boolean cleanStart;

    public MqttClientPool(String brokerUrl, String clientIdPrefix, int poolSize, int qos) throws Exception {
        this(brokerUrl, clientIdPrefix, poolSize, qos, true);
    }

    // cleanStart=false: persistent session (cross-engine subscriber용, 브로커 큐잉 활성화)
    public MqttClientPool(String brokerUrl, String clientIdPrefix, int poolSize, int qos, boolean cleanStart) throws Exception {
        this.brokerUrl = brokerUrl;
        this.clientIdPrefix = clientIdPrefix;
        this.qos = qos;
        this.cleanStart = cleanStart;
        this.pubPool = new ArrayBlockingQueue<>(poolSize);
        this.subPool = new ArrayBlockingQueue<>(poolSize);

        // pub 클라이언트 풀 초기화
        for(int i = 0; i < poolSize; i++) {
            MqttClient client = this.createClient("pub-" + i);
            this.pubPool.offer(client);
            this.allClients.add(client);
        }

        // sub 클라이언트 풀 초기화
        for(int i = 0; i < poolSize; i++) {
            MqttClient client = this.createClient("sub-" + i);
            this.subPool.offer(client);
            this.allClients.add(client);
        }

        log.info("[MqttClientPool] 초기화 완료 - broker: {}, poolSize: {}, cleanStart: {}", this.brokerUrl, poolSize, cleanStart);
    }

    private MqttClient createClient(String suffix) throws Exception {
        // cleanStart=false이면 stable ID (재시작 후에도 브로커가 세션 복구)
        String clientId = this.cleanStart
                ? this.clientIdPrefix + "-" + suffix + "-" + System.nanoTime()
                : this.clientIdPrefix + "-" + suffix;
        MqttClient client = new MqttClient(this.brokerUrl, clientId, new MemoryPersistence());

        MqttConnectionOptions opts = new MqttConnectionOptions();
        opts.setCleanStart(this.cleanStart);
        opts.setAutomaticReconnect(true);

        client.connect(opts);
        log.debug("[MqttClientPool] 클라이언트 생성 및 연결: {}", clientId);

        return client;
    }

    // pub 클라이언트 대여
    public MqttClient borrowPublisher() throws InterruptedException {
        return this.pubPool.take();
    }

    // pub 클라이언트 반납
    public void returnPublisher(MqttClient client) {
        this.pubPool.offer(client);
    }

    // sub 클라이언트 대여
    public MqttClient borrowSubscriber() throws InterruptedException {
        return this.subPool.take();
    }

    // sub 클라이언트 반납
    public void returnSubscriber(MqttClient client) {
        this.subPool.offer(client);
    }

    public void shutdown() {
        for(MqttClient client : this.allClients) {
            try {
                if(client.isConnected()) {
                    client.disconnect();
                }

                client.close();
            } catch (Exception e) {
                log.warn("[MqttClientPool] 클라이언트 종료 오류: {}", e.getMessage());
            }
        }

        log.info("[MqttClientPool] 종료 완료");
    }
}
