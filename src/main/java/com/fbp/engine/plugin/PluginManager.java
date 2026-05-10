package com.fbp.engine.plugin;

import com.fbp.engine.registry.NodeRegistry;
import lombok.extern.slf4j.Slf4j;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.ServiceLoader;

// 플러그인 검색, 로드, NodeRegistry 자동 등록
// 외부 자르에서 NodeProvider를 자동으로 발견해서 NodeRegistry에 등록하는 플러그인 시스템
@Slf4j
public class PluginManager {

    private final NodeRegistry registry;
    private final PluginScanner scanner;
    private final List<PluginClassLoader> classLoaders = new ArrayList<>();

    // ClassPath에 TestNodeProvider가 이미 있어서 중복 등록되는 이슈가 있었음
    // TestNodeProvider가 target/test-classes에 있고 META-INF/services도 있어서
    // ServiceLoader가 ClassPath에서 먼저 찾고 자르에서 또 찾아서 중복 등록됨
    // 따라서, 테스트에서는 ClassPath 스캔을 하지 않고 자르만 스캔하도록 생성자 오버로딩 추가함
    private final boolean scanClassPath;

    public PluginManager(NodeRegistry registry, Path pluginDir) {
        this(registry, pluginDir, true);
    }

    // 생성자 오버로딩
    public PluginManager(NodeRegistry registry, Path pluginDir, boolean scanClassPath) {
        this.registry = registry;
        this.scanner = new PluginScanner(pluginDir);
        this.scanClassPath = scanClassPath;
    }

    public void loadPlugins() {

        if (this.scanClassPath) {
            // 기본 클래스패스에서 로드
            // 현재 애플리케이션 내부에 이미 포함된 NodeProvider들도 로드
            this.loadFromServiceLoader(Thread.currentThread().getContextClassLoader());
        }

        // plugins/ 디렉토리 자르 스캔
        for (Path jar : this.scanner.scanJars()) { // .jar 파일 목록 가져옴

            try {
                // 각 자르 마다 별도 ClassLoader 생성
                // 플러그인이 기존 클래스도 사용할 수 있도록. 하지만 자체 클래스는 독립적으로 유지
                PluginClassLoader classLoader = new PluginClassLoader(jar, Thread.currentThread().getContextClassLoader());

                this.classLoaders.add(classLoader);

                // 자르 안의 META-INF/services/... 파일 읽어서 구현체 자동 발견
                this.loadFromServiceLoader(classLoader);

                log.info("[PluginManager] JAR 로드 완료: {}", jar.getFileName());
            } catch (PluginException e) {
                // 유효하지 않은 자르 파일은 예외 후 나머지 플러그인은 정상 로드됨
                // 잘못된 자르는 PluginException을 잡아서 로그만 찍고 계속 진행함. 다음 자르는 정상 처리됨
                log.error("[PluginManager] JAR 로드 실패 - 건너뜀: {} ({})", jar.getFileName(), e.getMessage());
            }
        }
    }

    private void loadFromServiceLoader(ClassLoader classLoader) {

        // NodeProvider 구현체들을 자동으로 찾음
        ServiceLoader<NodeProvider> loader = ServiceLoader.load(NodeProvider.class, classLoader);

        // 발견된 provider 하나씩 처리
        for (NodeProvider provider : loader) {

            List<NodeDescriptor> descriptors = provider.getNodeDescriptors();

            if (Objects.isNull(descriptors) || descriptors.isEmpty()) {
                log.info("[PluginManager] NodeProvider가 빈 목록 리턴: {}", provider.getClass().getName());
                continue;
            }

            for (NodeDescriptor descriptor : descriptors) {

                // 필수값 체크
                if (descriptor.typeName() == null || descriptor.factory() == null) {
                    throw new PluginException("descriptor의 typeName 또는 factory가 null입니다.");
                }

                this.registry.register(descriptor.typeName(), descriptor.factory());
                log.info("[PluginManager] 노드 등록: {}", descriptor.typeName());
            }
        }
    }
}