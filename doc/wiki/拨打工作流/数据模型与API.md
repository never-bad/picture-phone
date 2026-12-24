# 拨打工作流 · 数据模型与 API

> 上游：[架构总览.md](./架构总览.md)。本文定义剧本数据结构（统一版）、粒度策略、离线缓存与 API 演进。

## 1. 统一步骤模型（WorkflowStep v2）

一期录制器产出的 Step 与二期执行引擎的 Step 是两套字段，**v2 统一为一个模型**：录制产出即执行输入，后台编辑改的也是同一份结构。

```json
{
  "id": "s1",                        // 步骤短 id，录制时自动生成 s1/s2/...，人工可改
  "goal": "打开微信搜索",             // 人读目标，上报与诊断用
  "match": {                         // 匹配特征（全部可选，命中 = 各字段 AND）
    "viewId": "com.tencent.mm:id/d98",
    "text": "测试",
    "desc": "搜索",
    "cls": "EditText",
    "clickable": true,
    "region": "top"                  // 预留：top/bottom/left/right，L3 区域收窄用
  },
  "refPoint": { "cx": 540, "cy": 120 },   // 录制时参考点（人工核对/L3 距离排序），回放不用
  "action": "click",                 // click | input | wait_page（v2 仅实现 click）
  "inputText": "",                   // action=input 时使用（如搜索框输入联系人名，见 §3 D2）
  "timeoutMs": 3500,                 // 该步等待目标出现的超时
  "onFail": "next_level"             // next_level | abort（v2 固定语义见执行引擎文档）
}
```

**录制器产出 → v2 的映射**：一期字段 t/viewId/text/desc/cls/clickable/cx/cy 直接落位（t 丢弃——执行不需要时间戳；goal 由录制顺序自动生成「步骤 N」家属可改）。

**版本与来源**：

```json
{
  "version": 2,
  "recordedAt": 1766482800000,
  "source": "recorded" | "manual",
  "sourceDeviceId": "xxx",           // 预留多设备（D1）
  "steps": [ ...WorkflowStep ]
}
```

存储位置不变：服务端 AppSetting key=`dial_workflow`；平板 LocalStore 离线缓存同结构。

## 2. 剧本粒度（⚠️ D1 待裁决）

| 方案 | 说明 | 评估 |
|------|------|------|
| **A. 全局一份（推荐，默认实现）** | 所有联系人共用一条「进微信→搜索→点视频通话」的模板；联系人差异由 `inputText`（搜索词）与 L1 记忆档案吸收 | 家人原型规模（≤10 联系人）路径高度一致；实现/编辑/心智成本最低；现有代码即此形态 |
| B. 按联系人多份 | 每联系人独立剧本，覆盖全局模板 | 联系人路径真有差异时才需要；管理端要加选择器，家属录制多遍 |

**裁决建议**：v2 落 A，但数据结构预留 `sourceDeviceId` 与 steps 内 `contactHint`（可选，标注该步与联系人相关的文字），未来升 B 是加法不是重构。

## 3. 搜索词注入（⚠️ D2 待裁决）

现有硬编码流程用「点最近列表条目」直达，不经过搜索框输入。剧本化后搜索步骤有两种做法：

| 方案 | 说明 | 评估 |
|------|------|------|
| **A. inputText 注入（推荐）** | 录制时在搜索框输入任意文本，执行时由引擎替换为目标联系人名（`inputText: "{{contact}}"` 占位符） | 剧本真正通用；`action=input` 需要无障碍 ACTION_SET_TEXT（微信 EditText 通常可用，需实测） |
| B. 沿用点击路径 | 剧本只录「点搜索→点结果条目」，不输入文字 | 兼容现状零风险；但结果列表受聊天排序影响，依赖 L1 档案兜底 |

**裁决建议**：A 为主（占位符 `{{contact}}`），录制时若 ACTION_SET_TEXT 不可用自动落 B 形态并标记该步 `onFail` 依赖 L1。

## 4. 平板离线缓存

- LocalStore 新增 `scriptCache`：Syncer 每轮同步把服务端剧本原文落盘（含 version）。
- 拨打时：读缓存；网络可用且后台 version 更新则先更新再拨（不阻塞，超时 1s 直接用缓存）。
- 缓存为空 → 灰度开关自动视为关，走 CallEngine 硬编码流程。

## 5. API 演进

| 接口 | 一期（已有） | v2 变更 |
|------|--------------|---------|
| `POST /api/device/upload_workflow` | `{deviceId, recordedAt, steps[]}` | body 升级为完整剧本对象（含 version/sourceDeviceId）；服务端做冲突裁决（见架构总览 §4） |
| `POST /api/admin/query_workflow` | 返回 steps | 返回完整剧本对象 + 本地缓存 version 对照 |
| `POST /api/admin/save_workflow` | 整组替换 | 增 `adopt` 模式：采纳修订建议（旧特征→新特征 patch，由服务端合并，家属不直接碰 JSON） |
| `POST /api/device/report` | 心跳/指令回报/拨打事件 | 增 `workflow_events[]`：每步执行结果（stepId/level/耗时/成败）；全败时增截图（二期 C，经 L4 通道） |
| （新）`POST /api/agent/locate` | — | L4 视觉定位代理（契约见智能体服务文档） |

**向后兼容**：旧 steps（一期字段）服务端入库时升格为 v2（补 id/goal/match 包装）；平板读剧本时对缺字段走默认值。
