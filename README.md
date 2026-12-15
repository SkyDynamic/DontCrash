# DontCrash

DontCrash 是一个 Fabric 模组。它在 mod 初始化失败时保存报告并让启动继续，也会处理 Fabric 在解析阶段就会拒绝启动的几类冲突。

## 注入方式

把 mod jar 同时作为 Java agent 传入时，DontCrash 在 `premain` 获得 `Instrumentation`，并在 `FabricLoaderImpl.setup()` 入口挂一个转换。此时 Loader 还没扫描 `mods`，所以改文件名会影响本次启动：

```text
-javaagent:<DontCrash jar 的绝对路径>
```

没有 agent 时，DontCrash 仍会通过 language adapter 的静态初始化安装入口崩溃保护。这里的注入点晚于依赖解析，无法处理下面的加载前冲突。

## 加载前处理

启动前会读取每个 jar 的 `fabric.mod.json`，按以下规则处理：

| 情况 | 行为 |
|---|---|
| 缺少前置，或前置版本不满足 | 禁用声明这个依赖的 jar，再重新检查。新的缺失依赖也会继续处理，直到结果稳定 |
| 多个 jar 使用同一个 mod id | 保留路径排序最前的一个，禁用其余副本 |
| `breaks` 声明了不兼容 | 不自动选边。服务端在控制台逐项询问，客户端在游戏启动前显示选择框 |

`breaks` 的选择会先全部收集，再统一改名。输入结束、超时放弃或没有图形环境时，本次启动停止，文件保持原样。冲突涉及 DontCrash 自身、命令行 mod 或 classpath mod 时，也会停止启动并说明原因，因为 agent 不能通过改名决定这些 mod 是否加载。

处理结果会写入日志。客户端进入标题界面前还会显示被禁用的 mod 和原因，并可以恢复。所有这些操作只作用于 `mods` 目录内的 jar。

## 禁用 mod

禁用会把 `name.jar` 改名为同目录的 `name.jar.disable`。Fabric 不会加载这个文件。恢复时去掉 `.disable`；如果原文件名已经存在，恢复会失败，不会覆盖。

旧版本使用的 `mods/.dontcrash-disabled` 目录会在启动时迁回，文件加上 `.disable` 后缀。

## 加载崩溃

初始化 entrypoint 和 Mixin 配置装载失败由字节码补丁拦下。启用 agent 的服务端会问是否继续启动：

```text
加载阶段 entrypoint:main 遇到崩溃，已记录。
继续启动服务器? [Y/n]，10 秒后继续:
```

十秒内没有输入、输入结束后没有内容或按回车都会继续启动。选择 `n` 会先保存报告，再以非零状态退出。

行为可以在 `config/dontcrash/config.json` 中修改：

```json
{
  "server": {
    "onCrash": "ask"
  }
}
```

`onCrash` 的取值：

- `ask`：默认值，询问一次，超时继续。同一个进程只问一次。
- `continue`：直接继续，不询问。
- `stop`：不询问，保存报告后退出。

配置文件缺失时会写入默认值。格式错误或取值未知时会记录警告，并按 `ask` 处理，原文件不会被改写。

服务端控制台输入会在加载期间按字节缓冲。提示只取走完整的行；等待超时后，未读取的内容仍会交给后面的服务器控制台。

## 没有启用 agent

这种启动方式只保留加载后的崩溃保护，不提供服务端选择，也不会询问是否继续。

每次启动都会在日志中写出当前 jar 对应的参数。 第一次进入标题界面时会弹出提示，显示参数和“复制参数”按钮。复制后提示会保留，并说明要把参数粘贴到启动器的自定义 JVM 参数中。弹窗按游戏目录只出现一次。

提示状态保存在 `config/dontcrash/state.json`，与用户配置分开。

## 安装

1. 把对应版本的 jar 放进实例的 `mods` 目录。
2. 在启动器的自定义 JVM 参数中加上 `-javaagent:<jar 的绝对路径>`。路径含空格时，DontCrash 生成的参数会给路径加引号。
3. 服务端启动脚本要使用同一个参数。没有图形界面时，也可以先运行下面的 preflight 命令。

仓库里的 `scripts/preflight.ps1` 可以在拉起游戏前单独检查这些冲突，并返回退出码，适合启动器集成。

## 构建

需要 JDK 25 运行 Gradle 和编译 26.x，工具链中还要有 JDK 17 和 21：

```powershell
.\gradlew.bat :core:test
.\gradlew.bat build
.\gradlew.bat :v1_21_01:build
```

需要填写`gradle.properties`中的以下内容或新建`local.properties`并填写以下内容：

```properties
org.gradle.java.home=C:/Program Files/Java/Java25
org.gradle.java.installations.paths=C:/Program Files/Java/Java17,C:/Program Files/Java/Java21,C:/Program Files/Java/Java25
```

> 注意！！需要填写真实的JDK地址，不要直接一股脑复制。


产物位于 `versions/<版本>/build/libs/dontcrash-<mc>-<version>.jar`。

## 验证

```powershell
# 单元测试
.\gradlew.bat :core:test

# 检查所有打包产物：manifest、依赖合并、元数据、mixin class 版本
pwsh -File scripts/verify-jars.ps1

# 打包 jar 的真实服务端运行
pwsh -File scripts/run-fabric-server.ps1 -Version v1_21_01
pwsh -File scripts/run-fabric-server.ps1 -Version v1_21_01 -Agent

# 界面预览
.\gradlew.bat :core:test --tests "io.github.skydynamic.dontcrash.ui.UiPreviewTest" -Pdontcrash.preview=docs/screenshots/ui-preview.png
```

## 目录

```text
core/                     版本无关的实现：agent、启动前处理、补丁、归因、报告、禁用和界面模型
versions/<ver>/           每个版本的界面与 Mixin 适配
testmods/                 故意崩溃的测试 mod
scripts/                  构建、启动和验收脚本
docs/                     限制和验证记录
```
