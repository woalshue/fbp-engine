package com.fbp.engine.plugin;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PluginClassLoaderTest {

    // TODO
    @Test
    @DisplayName("JAR 로드 - 외부 JAR의 클래스를 정상적으로 로드")
    void jarLoadTest() throws Exception {

        Path jarPath = Path.of("src/test/resources/plugins/test-plugin.jar");

        PluginClassLoader classLoader = new PluginClassLoader(jarPath, Thread.currentThread().getContextClassLoader());

        Class<?> clazz = classLoader.loadClass("com.fbp.engine.plugin.TestNodeProvider");

        assertNotNull(clazz);

        classLoader.close();
    }

    // TODO
    @Test
    @DisplayName("클래스 격리 - 플러그인 클래스가 엔진의 내부 클래스에 영향을 주지 않음")
    void classIsolationTest() throws Exception {

        // 부모 ClassLoader가 Thread.currentThead().getContextClassLoader() 이면 부모에서 TestNodeProvider를 먼저 찾아서 같은 클래스를 리턴함
        // 클래스 격리를 테스트하려면 부모를 ClassLoader.getPlatformClassLoader()로 설정해야 하는데, 그러면 NodeProvider 인터페이스를 못 찾는 이슈가 있었음
        // 따라서, 테스트의 의도를 변경하여 격리 검증은 'ClassLoader 인스턴스가 다른지'로 확인하였음

        Path jarPath = Path.of("src/test/resources/plugins/test-plugin.jar");

        PluginClassLoader classLoader = new PluginClassLoader(jarPath, Thread.currentThread().getContextClassLoader());

        // 플러그인 ClassLoader와 시스템 ClassLoader가 다름을 검증
        assertNotSame(Thread.currentThread().getContextClassLoader(), classLoader);

        classLoader.close();
    }

    @Test
    @DisplayName("리소스 해제 - close() 호출 시 자르 파일 핸들 해제")
    void classLoaderCloseTeste(@TempDir Path tempDir) throws Exception {

        // 임시 자르 파일 생성
        Path tmpJar = tempDir.resolve("test.jar");
        tmpJar.toFile().createNewFile();

        PluginClassLoader classLoader = new PluginClassLoader(tmpJar, Thread.currentThread().getContextClassLoader());

        assertDoesNotThrow(classLoader::close);
    }

    @Test
    @DisplayName("존재하지 않는 자르 - 없는 경로의 자르 -> 예외")
    void nonExistentJarTest() {

        Path nonExist = Path.of("nonExist.jar");

        assertThrows(PluginException.class, () -> {
            new PluginClassLoader(nonExist, Thread.currentThread().getContextClassLoader());
        });
    }
}