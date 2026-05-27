package com.fbp.engine.metrics.collector;

import com.influxdb.client.*;
import com.influxdb.client.domain.*;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

// 애플리케이션 시작 시 InfluxDB bucket 자동 생성 및 retention 설정
@Slf4j
public class InfluxDbInitializer {

    private final InfluxDbConfig config;
    private final InfluxDBClient client;

    public InfluxDbInitializer(InfluxDbConfig config) {
        this.config = config;
        this.client = InfluxDBClientFactory.create(
                config.getUrl(),
                config.getToken().toCharArray(),
                config.getOrg(),
                config.getBucket()
        );
    }

    public void initialize() {
        try {
            OrganizationsApi orgsApi = this.client.getOrganizationsApi();
            List<Organization> orgs  = orgsApi.findOrganizations();
            String orgId             = orgs.stream()
                    .filter(o -> o.getName().equals(config.getOrg()))
                    .findFirst()
                    .map(Organization::getId)
                    .orElseThrow(() -> new RuntimeException("Organization not found: " + config.getOrg()));

            BucketsApi bucketsApi = this.client.getBucketsApi();

            // bucket 생성 (retention 초 단위)
            createBucketIfNotExists(bucketsApi, orgId, InfluxDbConfig.BUCKET_RAW,      7 * 24 * 3600L);   // 7일
            createBucketIfNotExists(bucketsApi, orgId, InfluxDbConfig.BUCKET_STATS_1M, 30 * 24 * 3600L);  // 30일
            createBucketIfNotExists(bucketsApi, orgId, InfluxDbConfig.BUCKET_STATS_1H, 365 * 24 * 3600L); // 1년
            createBucketIfNotExists(bucketsApi, orgId, InfluxDbConfig.BUCKET_STATS_1D, 0L);               // 영구 (0 = 무제한)
            createBucketIfNotExists(bucketsApi, orgId, InfluxDbConfig.BUCKET_EVENTS,   0L);               // 영구
            createBucketIfNotExists(bucketsApi, orgId, InfluxDbConfig.BUCKET_METRICS,  10 * 24 * 3600L);  // 10일

            // Flux Task 등록
            TasksApi tasksApi = this.client.getTasksApi();
            this.createTaskIfNotExists(tasksApi, orgId, "downsample_1m_to_1h", getDownsample1mTo1hFlux(orgId));
            this.createTaskIfNotExists(tasksApi, orgId, "downsample_1h_to_1d", getDownsample1hTo1dFlux(orgId));

            log.info("[InfluxDbInitializer] bucket 초기화 완료");
        } catch (Exception e) {
            log.error("[InfluxDbInitializer] 초기화 실패: {}", e.getMessage());
            throw new RuntimeException("InfluxDB 초기화 실패", e);
        } finally {
            this.client.close();
        }
    }

    private void createTaskIfNotExists(TasksApi tasksApi, String orgId, String taskName, String flux) {
        List<Task> existing = tasksApi.findTasks();
        boolean exists = existing.stream().anyMatch(t -> t.getName().equals(taskName));

        if (exists) {
            log.debug("[InfluxDbInitializer] Task 이미 존재: {}", taskName);
            return;
        }

        TaskCreateRequest request = new TaskCreateRequest();
        request.setOrgID(orgId);
        request.setFlux(flux);
        request.setStatus(TaskStatusType.ACTIVE);

        tasksApi.createTask(request);
        log.info("[InfluxDbInitializer] Task 생성: {}", taskName);
    }

    private String getDownsample1mTo1hFlux(String orgId) {
        return """
            option task = {name: "downsample_1m_to_1h", every: 1h}
            
            from(bucket: "%s")
              |> range(start: -1h)
              |> filter(fn: (r) => r._measurement == "sensor_stats_1m")
              |> aggregateWindow(every: 1h, fn: mean, createEmpty: false)
              |> set(key: "_measurement", value: "sensor_stats_1h")
              |> to(bucket: "%s", org: "%s")
            """.formatted(
                InfluxDbConfig.BUCKET_STATS_1M,
                InfluxDbConfig.BUCKET_STATS_1H,
                orgId
        );
    }

    private String getDownsample1hTo1dFlux(String orgId) {
        return """
            option task = {name: "downsample_1h_to_1d", every: 1d}
            
            from(bucket: "%s")
              |> range(start: -1d)
              |> filter(fn: (r) => r._measurement == "sensor_stats_1h")
              |> aggregateWindow(every: 1d, fn: mean, createEmpty: false)
              |> set(key: "_measurement", value: "sensor_stats_1d")
              |> to(bucket: "%s", org: "%s")
            """.formatted(
                InfluxDbConfig.BUCKET_STATS_1H,
                InfluxDbConfig.BUCKET_STATS_1D,
                orgId
        );
    }

    private void createBucketIfNotExists(BucketsApi bucketsApi, String orgId,
                                         String bucketName, long retentionSeconds) {
        // 이미 존재하면 스킵
        List<Bucket> existing = bucketsApi.findBuckets();
        boolean exists = existing.stream()
                .anyMatch(b -> b.getName().equals(bucketName) && orgId.equals(b.getOrgID()));

        if (exists) {
            log.debug("[InfluxDbInitializer] bucket 이미 존재: {}", bucketName);
            return;
        }

        Bucket bucket = new Bucket();
        bucket.setName(bucketName);
        bucket.setOrgID(orgId);

        if (retentionSeconds > 0) {
            BucketRetentionRules retention = new BucketRetentionRules();
            retention.setEverySeconds((int) retentionSeconds);
            bucket.setRetentionRules(List.of(retention));
        }

        bucketsApi.createBucket(bucket);
        log.info("[InfluxDbInitializer] bucket 생성: {} (retention={}s)", bucketName, retentionSeconds);
    }
}