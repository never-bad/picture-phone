---
name: "code-review"
description: "代码审查 Skill。用于检查代码是否符合规则规范、是否与文档描述一致、是否需要回写文档。"
---

# Code Review Skill

## 触发

- 用户说"代码审查 / 审查代码 / 检查规范 / review"。
- 功能开发完成（frontend-feature / backend-feature）后，需要进行代码审查。
- 提交代码前，需要检查规范符合度和文档一致性。

## 权威依据（按需读取，不要复述）

通用依据（AGENTS.md、技术架构设计.md、领域术语.md）详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §1。本 Skill 追加：

- 业务方案卡：`doc/wiki/<域>/`；PRD 为面向用户的活文档：`doc/prd/`
- Java 网关规则：[rule/java-gateway-rule.md](../../../rule/java-gateway-rule.md)
- Java 微服务规则：[rule/java-service-rule.md](../../../rule/java-service-rule.md)
- Python 规则：[rule/python_rule.md](../../../rule/python_rule.md)
- Vue 规则：[rule/vue_rule.md](../../../rule/vue_rule.md)
- React 规则：[rule/react_rule.md](../../../rule/react_rule.md)
- API 规则：[rule/api_rule.md](../../../rule/api_rule.md)
- 数据库规则：[rule/db_rule.md](../../../rule/db_rule.md)
- **兜底档案**：[rule/retrospective_rule.md](../../../rule/retrospective_rule.md)（低频、环境、脚本类历史坑点）

## 执行流程

### Step 1：读取技术栈和规范

根据 `doc/技术架构设计.md` 的技术选型，加载对应的规则文档：
- Java 项目：加载 java-service-rule.md 或 java-gateway-rule.md
- Python 项目：加载 python_rule.md
- Vue 项目：加载 vue_rule.md
- React 项目：加载 react_rule.md

### Step 2：代码规范检查

按照规则文档检查代码：

| 检查维度 | 检查内容 |
|----------|----------|
| 代码风格 | 命名、格式、注释 |
| 项目结构 | 目录、包、文件命名 |
| API 规范 | 设计、参数校验、响应格式 |
| 数据库 | 表结构、字段命名、索引 |
| 安全 | 鉴权、敏感信息、SQL 注入防护 |
| 日志 | 级别、格式、异常日志 |
| 测试 | 单元、集成覆盖 |

### Step 3：文档一致性检查

检查代码实现与文档描述是否一致：

| 检查维度 | 检查内容 |
|----------|----------|
| 业务方案卡 | 功能与方案卡 / `_index.md` 一致性 |
| API 文档 | 接口与文档一致性 |
| 数据库文档 | 表结构与设计一致性 |
| 领域术语 | 术语与术语表一致性 |

### Step 4：兜底扫描（按需）

根据本次变更的文件类型，按需对照 [rule/retrospective_rule.md](../../../rule/retrospective_rule.md) 进行兜底检查：

| 变更类型 | 是否扫描档案 | 说明 |
|----------|--------------|------|
| 脚本文件（CI/CD、Shell、批处理） | **是** | 对照档案"脚本与迁移"章节 |
| 数据库迁移脚本（SQL、Flyway、Liquibase） | **是** | 对照档案"脚本与迁移"章节 |
| 环境配置（Dockerfile、Nginx、YAML） | **是** | 对照档案"环境与配置"章节 |
| E2E 测试脚本 | **是** | 对照档案"特定业务场景"章节 |
| 业务代码（Controller/Service/Component） | **否** | 高频通用坑已由技术规则覆盖，无需扫描档案 |

### Step 5：输出审查报告

根据审查结果提出建议：
- 修改代码：列出需修复的问题
- 回写文档：列出需更新的文档
- 可以继续：建议进入 test-runner

## 默认策略

通用策略详见 [rule/skill_common_rule.md](../../../rule/skill_common_rule.md) §2。本 Skill 专项策略：

- 严格按照规则文档进行审查，不降低标准
- 存量项目按 [rule/legacy_adoption_rule.md](../../../rule/legacy_adoption_rule.md) 执法：只审查**本次改动（diff）与新文件**；未触及的老代码按 `doc/现存约定.md`，不在本次审查中追溯整改。
- 代码与文档不一致时，优先检查代码是否正确实现了需求
- 审查报告必须包含具体问题和修复建议

## DoD

- [ ] 已加载对应技术栈的规则文档。
- [ ] 已完成代码规范检查（代码风格、项目结构、API、数据库、安全、日志、测试）。
- [ ] 已完成文档一致性检查（业务方案卡、API文档、数据库文档、领域术语）。
- [ ] **已对照 §3 扫描本次变更**（脚本/迁移/e2e/环境类变更重点核查）。
- [ ] 已输出代码审查报告，包含问题详情和修复建议。
- [ ] 存量项目：未把未触及的老代码纳入整改范围，偏差按例外登记处理。
- [ ] 已给出后续操作建议（修改代码/回写文档/继续测试）。

## 后续衔接

审查通过后进入 `test-runner`。需要修改代码时回到 `backend-feature` 或 `frontend-feature`。需要回写文档时进入 `docs-sync`。