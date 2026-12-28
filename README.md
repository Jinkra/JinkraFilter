# JinkraFilter

聊天脏话打码并公屏提示，多次踢出；敏感词不许发送。

## 要求

Paper 1.20 以上（Leaf、Purpur 等同系核心也可以），Java 17 以上。

## 说明

| 情况 | 效果 |
| --- | --- |
| 公屏说脏话 | 一个字换成一个 `✱` 后照常发出，最多连着 4 个，再上公屏提示。120 秒内第 3 次踢出服务器，管理员也一样 |
| 私聊说脏话 | 同样打码，只提示本人，不计次数 |
| 说敏感词 | 公屏、私聊都发不出去，只提示本人 |

- 能认出夹符号、夹空格、重复字母、全角、繁体和 `sh1t` 这类写法。
- 英文要整个单词才算，`usb` 不会当成 `sb`。正常词碰巧含有脏话的，加到 `allow` 里就放行。
- 经过代理时，踢人是直接断开，不是送回大厅。

配置在 `plugins/JinkraFilter/config.yml`，词库、提示文字、次数都在里面。有几个子服就有几份，要一起改。

| 指令 | 作用 |
| --- | --- |
| `/jfilter` | 重新加载配置 |
| `/jfilter test 一句话` | 看这句话会变成什么样 |

需要 `jinkrafilter.admin` 权限，默认 OP 有。

### 给 ✱ 上色

插件只负责换字，颜色由显示聊天的插件决定。用 TrChat 时，在 `function.yml` 的 `Custom` 下加一段，再执行 `/trchat reload`：

```yaml
  censor:
    priority: 210
    pattern: '✱+'
    display:
      text: '&#FF7A8C{0}'
```

同时把 TrChat 的 `filter.yml` 里 `Enable.Chat` 改成 `false`，免得过滤两遍。用 [JinkraChat](https://github.com/Jinkra/JinkraChat) 显示的子服不用设置。

## 安装

从 [Releases](https://github.com/Jinkra/JinkraFilter/releases) 下载 `JinkraFilter.jar`，放进服务器的 `plugins` 文件夹，重启。

## 编译

需要 JDK 25 以上。把依赖放进 `libs` 文件夹：

- `libraries`：启动过一次的 Paper 或 Leaf 1.21.11 服务端生成的依赖文件夹，整个复制过来

```powershell
powershell -ExecutionPolicy Bypass -File build.ps1 -Jdk "JDK 所在的文件夹"
```

成品是 `dist\JinkraFilter.jar`。

© Made by [Jinkra](https://jinkra.slatt.cn)
