package com.bigdata.hdfs;

import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.fs.*;
import org.apache.hadoop.io.IOUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * HDFS 文件管理器
 * 提供基本的 HDFS 文件操作功能
 */
public class HDFSFileManager {
    private static final Logger logger = LoggerFactory.getLogger(HDFSFileManager.class);

    private FileSystem fileSystem;
    private Configuration configuration;

    /**
     * 构造函数，初始化 HDFS 连接
     * @param hdfsUri HDFS 的 URI，例如 "hdfs://localhost:9000"
     */
    public HDFSFileManager(String hdfsUri) throws IOException {
        // 1. 创建 Configuration 对象
        configuration = new Configuration();
        // 2. 设置 HDFS URI
        if (hdfsUri != null && !hdfsUri.isEmpty()) {
            configuration.set("fs.defaultFS", hdfsUri);
        }
        // 3. 获取 FileSystem 实例
        try {
            String fsUri = configuration.get("fs.defaultFS", hdfsUri);
            fileSystem = FileSystem.get(URI.create(fsUri), configuration);
            logger.info("已连接到 HDFS: {}", fsUri);
        } catch (IOException e) {
            logger.error("连接 HDFS 失败: {}", hdfsUri, e);
            throw e;
        }
    }

    /**
     * 上传本地文件到 HDFS
     * @param localPath 本地文件路径
     * @param hdfsPath HDFS 目标路径
     * @param overwrite 是否覆盖已存在的文件
     * @return 上传是否成功
     */
    public boolean uploadFile(String localPath, String hdfsPath, boolean overwrite) {
        Path src = new Path(localPath);
        Path dst = new Path(hdfsPath);
        try {
            java.nio.file.Path lp = Paths.get(localPath);
            if (!Files.exists(lp) || !Files.isRegularFile(lp)) {
                logger.warn("本地文件不存在或不是普通文件: {}", localPath);
                return false;
            }

            // 创建 HDFS 目标目录（如果不存在）
            Path parent = dst.getParent();
            if (parent != null && !fileSystem.exists(parent)) {
                boolean mk = fileSystem.mkdirs(parent);
                logger.debug("创建 HDFS 目录 {} -> {}", parent, mk);
            }

            // 如果目标已存在并且不允许覆盖
            if (fileSystem.exists(dst)) {
                if (!overwrite) {
                    logger.warn("目标已存在且不允许覆盖: {}", hdfsPath);
                    return false;
                } else {
                    // 尝试删除后再复制，避免某些情况下权限或类型冲突
                    fileSystem.delete(dst, false);
                }
            }

            // 执行文件上传
            fileSystem.copyFromLocalFile(false, true, src, dst);
            logger.info("上传成功: {} -> {}", localPath, hdfsPath);
            return true;
        } catch (IOException e) {
            logger.error("上传文件失败: {} -> {}", localPath, hdfsPath, e);
            return false;
        }
    }

    /**
     * 从 HDFS 下载文件到本地
     * @param hdfsPath HDFS 文件路径
     * @param localPath 本地目标路径
     * @param overwrite 是否覆盖已存在的文件
     * @return 下载是否成功
     */
    public boolean downloadFile(String hdfsPath, String localPath, boolean overwrite) {
        Path src = new Path(hdfsPath);
        java.nio.file.Path lp = Paths.get(localPath);
        try {
            if (!fileSystem.exists(src) || fileSystem.getFileStatus(src).isDirectory()) {
                logger.warn("HDFS 路径不存在或不是文件: {}", hdfsPath);
                return false;
            }

            // 创建本地目标目录
            java.nio.file.Path parent = lp.getParent();
            if (parent != null && !Files.exists(parent)) {
                Files.createDirectories(parent);
            }

            if (Files.exists(lp)) {
                if (!overwrite) {
                    logger.warn("本地目标已存在且不允许覆盖: {}", localPath);
                    return false;
                } else {
                    Files.delete(lp);
                }
            }

            try (FSDataInputStream in = fileSystem.open(src);
                 OutputStream out = Files.newOutputStream(lp)) {
                IOUtils.copyBytes(in, out, configuration, false);
            }
            logger.info("下载成功: {} -> {}", hdfsPath, localPath);
            return true;
        } catch (IOException e) {
            logger.error("下载文件失败: {} -> {}", hdfsPath, localPath, e);
            return false;
        }
    }

    /**
     * 删除 HDFS 中的文件或目录
     * @param hdfsPath HDFS 路径
     * @param recursive 是否递归删除（用于目录）
     * @return 删除是否成功
     */
    public boolean deleteFile(String hdfsPath, boolean recursive) {
        Path p = new Path(hdfsPath);
        try {
            if (!fileSystem.exists(p)) {
                logger.warn("路径不存在: {}", hdfsPath);
                return false;
            }
            boolean ok = fileSystem.delete(p, recursive);
            logger.info("删除{}: {} -> {}", recursive ? "(递归)" : "", hdfsPath, ok);
            return ok;
        } catch (IOException e) {
            logger.error("删除失败: {}", hdfsPath, e);
            return false;
        }
    }

    /**
     * 递归列出目录中的所有文件和子目录
     * @param hdfsPath HDFS 目录路径
     * @param depth 当前递归深度（用于格式化输出）
     */
    public void listDirectory(String hdfsPath, int depth) {
        Path root = new Path(hdfsPath);
        try {
            if (!fileSystem.exists(root)) {
                logger.warn("路径不存在: {}", hdfsPath);
                return;
            }

            FileStatus status = fileSystem.getFileStatus(root);
            String indent = repeat("  ", depth);
            if (status.isDirectory()) {
                logger.info("{}[D] {}", indent, root);
                FileStatus[] statuses = fileSystem.listStatus(root);
                if (statuses != null) {
                    for (FileStatus s : statuses) {
                        listDirectory(s.getPath().toString(), depth + 1);
                    }
                }
            } else {
                logger.info("{}[F] {} ({} bytes)", indent, root, status.getLen());
            }
        } catch (IOException e) {
            logger.error("遍历目录失败: {}", hdfsPath, e);
        }
    }

    private static String repeat(String s, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(s);
        return sb.toString();
    }

    /**
     * 统计目录信息
     * @param hdfsPath HDFS 目录路径
     * @return DirectoryStats 对象，包含统计信息
     */
    public DirectoryStats getDirectoryStats(String hdfsPath) {
        Path p = new Path(hdfsPath);
        try {
            if (!fileSystem.exists(p)) {
                logger.warn("路径不存在: {}", hdfsPath);
                return new DirectoryStats(0, 0, 0);
            }
            ContentSummary cs = fileSystem.getContentSummary(p);
            return new DirectoryStats(cs.getFileCount(), cs.getDirectoryCount(), cs.getLength());
        } catch (IOException e) {
            logger.error("获取目录统计失败: {}", hdfsPath, e);
            return new DirectoryStats(0, 0, 0);
        }
    }

    /**
     * 关闭 HDFS 连接
     */
    public void close() {
        if (fileSystem != null) {
            try {
                fileSystem.close();
                logger.info("已关闭 HDFS 连接");
            } catch (IOException e) {
                logger.warn("关闭 HDFS 连接时出错", e);
            }
        }
    }

    /**
     * 目录统计信息类
     */
    public static class DirectoryStats {
        private final long fileCount;
        private final long directoryCount;
        private final long totalSize;

        public DirectoryStats(long fileCount, long directoryCount, long totalSize) {
            this.fileCount = fileCount;
            this.directoryCount = directoryCount;
            this.totalSize = totalSize;
        }

        public long getFileCount() {
            return fileCount;
        }

        public long getDirectoryCount() {
            return directoryCount;
        }

        public long getTotalSize() {
            return totalSize;
        }

        @Override
        public String toString() {
            return "DirectoryStats{" +
                    "fileCount=" + fileCount +
                    ", directoryCount=" + directoryCount +
                    ", totalSize=" + totalSize +
                    '}';
        }
    }

    /**
     * 主方法，用于测试 HDFS 文件管理器
     */
    public static void main(String[] args) {
        HDFSFileManager manager = null;
        try {
            // 1) 解析 HDFS URI
            String hdfsUri = System.getenv().getOrDefault("HDFS_URI", "hdfs://localhost:9000");
            if (args != null && args.length > 0 && args[0] != null && !args[0].trim().isEmpty() && !args[0].startsWith("--")) {
                hdfsUri = args[0].trim();
            }

            // 解析可选参数：--keep 与 --sleep=秒，或通过环境变量控制
            boolean keep = "true".equalsIgnoreCase(System.getenv().getOrDefault("HDFS_DEMO_KEEP", "false"));
            int sleepSeconds = parseIntOrDefault(System.getenv().getOrDefault("HDFS_DEMO_SLEEP_SECONDS", "0"), 0);
            if (args != null) {
                for (String a : args) {
                    if (a == null) continue;
                    String s = a.trim();
                    if (s.equals("--keep") || s.equals("--retain") || s.equals("-k")) {
                        keep = true;
                    } else if (s.startsWith("--sleep=")) {
                        sleepSeconds = parseIntOrDefault(s.substring("--sleep=".length()), sleepSeconds);
                    }
                }
            }

            manager = new HDFSFileManager(hdfsUri);

            // 2) 本地示例文件
            String[] candidates = new String[]{"./test.txt", "../test.txt", "../../test.txt"};
            String localSample = null;
            for (String c : candidates) {
                if (Files.exists(Paths.get(c))) {
                    localSample = c;
                    break;
                }
            }
            if (localSample == null) {
                // 创建一个临时示例文件
                java.nio.file.Path gen = Paths.get("target/tmp/test.txt");
                Files.createDirectories(gen.getParent());
                Files.write(gen, ("Generated at " + LocalDateTime.now()).getBytes());
                localSample = gen.toString();
                logger.info("已生成示例文件: {}", localSample);
            }

            String user = System.getProperty("user.name", "hadoop");
            String timestamp = DateTimeFormatter.ofPattern("yyyyMMddHHmmss").format(LocalDateTime.now());
            String baseDir = "/user/" + user + "/hdfs-file-manager-demo-" + timestamp;

            String hdfsTarget = baseDir + "/test.txt";

            // 3) 上传
            manager.uploadFile(localSample, hdfsTarget, true);

            // 4) 遍历
            manager.listDirectory(baseDir, 0);

            // 5) 下载
            String downloadTo = "target/downloads/test.txt";
            manager.downloadFile(hdfsTarget, downloadTo, true);

            // 6) 统计
            DirectoryStats stats = manager.getDirectoryStats(baseDir);
            logger.info("目录统计: {}", stats);

            // 输出便于点击的 Web UI 路径提示
            try {
                java.net.URI parsed = java.net.URI.create(hdfsUri);
                String host = parsed.getHost() == null ? "localhost" : parsed.getHost();
                int webPort = 9870; // Hadoop 3 默认 Web 端口
                String ui = String.format("http://%s:%d/explorer.html#%s", host, webPort, baseDir);
                logger.info("可在 NameNode Web UI 查看: {}", ui);
            } catch (Exception ignore) {
                logger.info("可在 NameNode Web UI 查看 HDFS 路径: {}", baseDir);
            }

            // 如果指定了等待时间，则在删除前暂停，便于在 Web UI 验证
            if (sleepSeconds > 0) {
                logger.info("将在删除前等待 {} 秒以便在 Web UI 验证...", sleepSeconds);
                try { Thread.sleep(Math.max(0, sleepSeconds) * 1000L); } catch (InterruptedException ignored) {}
            }

            // 7) 删除或保留
            if (keep) {
                logger.info("按 --keep/环境变量要求保留目录: {}", baseDir);
            } else {
                manager.deleteFile(baseDir, true);
            }

            logger.info("示例流程完成。请通过 Hadoop NameNode Web UI 验证上述操作。");
        } catch (Exception e) {
            logger.error("程序执行出错", e);
        } finally {
            if (manager != null) {
                manager.close();
            }
        }
    }

    private static int parseIntOrDefault(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }
}
