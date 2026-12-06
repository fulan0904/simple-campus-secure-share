package com.campus.share;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * 校园学习资料安全共享系统 入口。
 */
@SpringBootApplication
public class ShareApplication {

    public static void main(String[] args) throws IOException {
        // H2 文件模式不会自动创建父目录，需提前确保数据/上传目录存在
        Files.createDirectories(Paths.get("data"));
        Files.createDirectories(Paths.get("uploads"));
        SpringApplication.run(ShareApplication.class, args);
    }
}
