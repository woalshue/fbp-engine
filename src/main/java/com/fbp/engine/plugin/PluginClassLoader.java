package com.fbp.engine.plugin;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;

// URLClassLoader 확장 - 외부 자르 로드
public class PluginClassLoader extends URLClassLoader {

    public PluginClassLoader(Path jarPath, ClassLoader parent) throws PluginException {

        super(toUrls(jarPath), parent);

        // jarPath가 실제로 존재하는지 검증
        if(!jarPath.toFile().exists()) {
            throw new PluginException("JAR 파일이 존재하지 않습니다: " + jarPath);
        }
    }

    private static URL[] toUrls(Path jarPath) throws PluginException {

        try {
            return new URL[]{jarPath.toUri().toURL()};
        } catch (Exception e) {
            throw new PluginException("JAR 경로 반환 실패: " + jarPath, e);
        }
    }
}