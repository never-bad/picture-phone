# 盘点方法（inventory）

> 本文件定义存量仓库的只读盘点：怎么列目录、怎么识别模块与文档来源、怎么控制范围。产出直接映射到 `doc/存量项目/盘点.html`。

## 1 发现规则

- **逐层 BFS**：一层一层列目录，禁止 `find -R`、`ls -R` 或一次性递归读取。
- 忽略：`.git`、`node_modules`、`vendor`、`dist`、`build`、`target`、`venv`、`.venv`、`coverage`、`.next`、`.idea`、`.vscode`。
- 读取 `.gitignore` 与 `.harnessignore`（如有），命中即跳过。
- 不跟随符号链接，避免死循环。
- 只统计**代码目录**：目录内无源码且子树无源码时不入表；纯测试目录（`tests/`、`__tests__/`、`testdata/`）标记但不作为试点。

## 2 安全闸

| 条件 | 动作 |
|---|---|
| 目录数 >15 | 暂停，让用户圈定本轮范围 |
| 候选模块 >5 | 暂停，让用户选 1–3 个试点 |
| 命中禁止读取目录 | 直接跳过并记入「风险与盲区」 |
| 单仓库 >50 万行 | 只做顶层模块盘点，细节留到试点 |

## 3 技术栈探测

从根目录及一级模块的清单文件判断，**不靠目录名猜**：

| 清单文件 | 结论 |
|---|---|
| `package.json` | Node 前端/后端；看 `dependencies` 区分框架 |
| `pom.xml` / `build.gradle` | Java / Kotlin；看 parent 与插件判断框架 |
| `go.mod` | Go |
| `pyproject.toml` / `requirements.txt` / `setup.py` | Python |
| `*.csproj` / `*.sln` | .NET |
| `Cargo.toml` | Rust |
| `Makefile` / `CMakeLists.txt` | C/C++ |
| `docker-compose.yml` / `Dockerfile` / `k8s/` | 部署形态 |

## 4 文档来源探测

逆向填充的原料，按对象找：

| 对象 | 优先来源 |
|---|---|
| 数据库 | `*.sql` DDL、`migrations/`、Flyway/Liquibase 脚本、ORM 实体（Entity/Model/`@Table`/`schema.prisma`） |
| 接口 | `*Controller`、`*Resource`、`router/`、`routes/`、`handlers/`、网关路由配置、OpenAPI/Swagger 文件 |
| 前端入口 | 路由表、菜单配置、权限点常量 |
| 配置 | `application.yml`、`.env.example`、`config/`、`docker-compose.yml` |
| 部署 | `Dockerfile`、`k8s/`、`deploy/`、CI 配置 |
| 测试 | `src/test`、`tests/`、`test/`、`*.spec.*`、`playwright.config.*`、`pytest.ini`、`pom.xml` 测试依赖 |

## 5 模块边界判定

按以下优先级取，取到即停：

1. 构建单元（独立 `pom.xml` / `package.json` / `go.mod` / `pyproject.toml`）。
2. 部署单元（独立 Dockerfile / 服务配置）。
3. 顶层业务目录（`src/main/java/.../<domain>`、`app/<module>`）。

模块名用**真实目录名**，不翻译、不重命名；文档路径里的 `<module>` 与真实目录保持同名，方便互查。

## 6 每模块摘要（子代理返回格式）

模块多时派子代理，每个模块返回一份 JSON，主代理合并：

```json
{
  "module": "真实目录名",
  "path": "相对仓库根的路径",
  "stack": ["Java 8", "Spring Boot 2.7", "MyBatis"],
  "entrypoints": ["path#Lx 入口类/路由文件"],
  "data_sources": ["path#Lx DDL/实体"],
  "api_sources": ["path#Lx 路由/控制器"],
  "docs_exist": ["已有的 README/设计文档路径"],
  "busy_score": "近 90 天提交次数或 high/medium/low",
  "risks": ["读不到/疑似废弃/强耦合"],
  "unknowns": ["无法确认的问题，一句话"]
}
```

要求：

- 数组里每条都带 `path`；没有就填空数组，**不要编**。
- 不确定的进 `unknowns`，不进结论。
- 子代理失败或超时：该模块标「(待补)」，继续下一个，不整体中断。

## 7 映射到盘点页

| 盘点页段 | 数据来源 |
|---|---|
| 摘要卡 | 模块数、试点建议、风险数、`unknowns` 总数 |
| 模块清单 | JSON 的 `module/path/stack/busy_score/docs_exist` |
| 文档来源 | `data_sources` / `api_sources` / 配置位置 |
| 风险与盲区 | `risks` + 禁止读取目录 |
| 待确认 | `unknowns` + 复核阶段新增的 B 类 |

## 8 常用只读命令

```bash
# 列一层目录（不递归）
ls -1 <path>

# 只数各顶层目录的文件量，用于估规模
git ls-files | awk -F/ '{print $1}' | sort | uniq -c | sort -rn

# 近 90 天改动次数（繁忙度参考）
git log --since="90 days ago" --name-only --pretty=format: | grep -v '^$' | cut -d/ -f1 | sort | uniq -c | sort -rn
```

Windows PowerShell 等价命令按需替换，原则不变：**只读、限量、不递归全量**。