package com.fbp.engine.plugin;

import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

// plugins/ 디렉토리 스캔, 자르 파일 탐색
@Slf4j
public class PluginScanner {

    private final Path pluginDir;

    public PluginScanner(Path pluginDir) {
        this.pluginDir = pluginDir;
    }

    // plugins/ 디렉토리에서 자르 파일 목록 리턴
    public List<Path> scanJars() {

        List<Path> jars = new ArrayList<>();

        if(!Files.exists(this.pluginDir)) {
            log.info("[PluginScanner] plugins/ 디렉토리 없음 - 스캔 건너뜀");
            return jars;
        }

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(this.pluginDir, "*.jar")) {

            for(Path jar : stream) {
                jars.add(jar);
                log.info("[PluginScanner] JAR 발견: {}", jar.getFileName());
            }
        } catch (IOException e) {
            throw new PluginException("플러그인 디렉토리 스캔 실패", e);
        }

        return jars;
    }
}
