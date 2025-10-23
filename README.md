# HDFS File Manager (Java SDK)

## 项目简介
这是一个使用 Hadoop Java SDK 实现的 HDFS 文件管理器，提供以下基础能力：
- 连接管理：建立/关闭 HDFS 连接
- 文件上传：本地 -> HDFS
- 文件下载：HDFS -> 本地
- 文件/目录删除
- 目录递归遍历
- 目录统计（文件数/目录数/总大小）

不包含自定义 Web UI；请使用 Hadoop 自带的 NameNode Web UI 验证效果（通常是 http://<namenode-host>:9870 ）。

## 项目结构
```
HDFSFileManager/
├─ pom.xml
├─ README.md
└─ src/
	├─ main/java/com/bigdata/hdfs/HDFSFileManager.java   # 主类与演示 main()
	└─ main/resources/logback.xml                        # 日志配置
```

## 环境前提
- JDK 8+
- Maven 3+
- 已部署并启动的 Hadoop/HDFS（本地或远程）
- 能访问到 NameNode 的 Web UI 以验证（例如 http://localhost:9870 ）

## 构建
可选命令（二选一）：

```
# 构建可运行的 Uber JAR（包含依赖）
mvn -q -e -DskipTests package

# 或仅编译并使用 exec 运行
mvn -q -e -DskipTests compile
```

## 运行
运行前可设置环境变量 `HDFS_URI`（也可作为第一个命令行参数传入）。示例：

```
export HDFS_URI=hdfs://localhost:9000
mvn -q -e -DskipTests exec:java -Dexec.mainClass=com.bigdata.hdfs.HDFSFileManager

# 或使用打包的 JAR（包含依赖）
java -jar target/hdfs-file-manager-1.0.0-shaded.jar
```

程序会执行以下演示流程：
1. 连接 HDFS（通过 HDFS_URI 或默认 hdfs://localhost:9000）
2. 寻找本地测试文件，按顺序查找 `./test.txt`、`../test.txt`、`../../test.txt`，如果都找不到则自动生成一个临时文件
3. 构造HDFS目标路径，格式为 `/user/<当前系统用户>/hdfs-file-manager-demo-<时间戳>`
4. 上传测试文件到 `/user/<当前系统用户>/hdfs-file-manager-demo-<时间戳>/test.txt`
5. 递归遍历该目录并打印目录结构
6. 下载文件到本地 `target/downloads/test.txt`
7. 统计目录信息，包括文件数量、目录数量和总大小
8. 输出NameNode Web UI链接，便于查看验证
9. 根据参数决定是否等待一段时间以便在Web UI中查看
10. 递归删除该演示目录（除非使用--keep参数保留）

## 目录统计说明

程序在执行过程中会输出类似以下的目录统计信息：

```
目录统计: DirectoryStats{fileCount=1, directoryCount=1, totalSize=1692}
```

这个统计信息是对演示目录的统计，目录路径格式为：`/user/{用户名}/hdfs-file-manager-demo-{时间戳}`

统计内容包括：
- `fileCount`：目录中文件的数量
- `directoryCount`：目录中子目录的数量
- `totalSize`：目录中所有文件的总大小（以字节为单位）

例如，如果输出为 `DirectoryStats{fileCount=1, directoryCount=1, totalSize=1692}`，表示：
- 有 1 个文件（即上传的 test.txt）
- 有 1 个目录（即演示目录本身）
- 文件总大小为 1692 字节

## 通过 Web UI 验证
为方便验证，提供两个可选开关：
- `--sleep=<秒>`：删除前暂停一段时间，便于打开 Web UI 检查
- `--keep`：跳过删除步骤，保留演示目录

也可用环境变量控制：
- `HDFS_DEMO_SLEEP_SECONDS` 指定暂停秒数
- `HDFS_DEMO_KEEP=true` 跳过删除

示例：
```
# 暂停 60 秒再删
mvn -q -e -DskipTests exec:java -Dexec.mainClass=com.bigdata.hdfs.HDFSFileManager -Dexec.args="hdfs://localhost:9000 --sleep=60"

# 保留目录不删除
mvn -q -e -DskipTests exec:java -Dexec.mainClass=com.bigdata.hdfs.HDFSFileManager -Dexec.args="hdfs://localhost:9000 --keep"

# 等效的环境变量用法
export HDFS_URI=hdfs://localhost:9000
export HDFS_DEMO_SLEEP_SECONDS=60
export HDFS_DEMO_KEEP=true
mvn -q -e -DskipTests exec:java -Dexec.mainClass=com.bigdata.hdfs.HDFSFileManager
```

运行日志会打印可访问的 Web UI 链接（默认端口 9870），例如：
```
可在 NameNode Web UI 查看: http://localhost:9870/explorer.html#/user/<user>/hdfs-file-manager-demo-<时间戳>
```
打开后确认：
- 目录下存在 `test.txt`，大小与日志中打印一致
- 如使用 `--keep`，可手工在 Web UI 中删除（或稍后再次运行程序删除）

## 常见问题
- 连接失败：检查 HDFS 是否已启动、`HDFS_URI` 是否正确、网络连通性是否正常
- 权限问题：确保当前系统用户在 HDFS 中有 `/user/<user>` 目录的读写权限
- 配置加载：代码使用显式 `fs.defaultFS` 进行连接；如需加载现有 `core-site.xml`/`hdfs-site.xml`，可将其放入 classpath 并在构造时 `configuration.addResource(...)`

## 许可证
Apache-2.0（Hadoop 组件遵循其各自许可证）