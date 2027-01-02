# 测试检查 Agent（发布门禁）

safe15 起，每次修改都必须先通过测试检查，没问题才发布。本文件是
负责测试检查的 agent 的职责说明；CI 门禁是它的强制执行部分。

## 门禁怎么工作

- `.github/workflows/build.yml` 分两个 job：
  1. `test`（测试检查）：发布契约测试（`kotlin-tv/tools/test_*.py`）+
     核心单元测试（`:core:test`）+ Android lint（`:app:lintDebug`）+
     调试包构建（`:app:assembleDebug`）。
  2. `build`（正式构建与发布）：`needs: test`，测试不全绿就不会
     构建、不会发布 Release，电视也不会收到更新提示。
- `.github/workflows/kotlin-native.yml`（Verify）照常在每次推送运行：
  契约测试 + 核心单元测试 + lint + 两种调试包（legacy true/false）。
- 只改 CI/测试/文档的推送不重复发布 App（paths-ignore）。

## 每次修改的检查清单（测试 agent 逐项执行）

1. 本地先编译：全量 Kotlin 编译（排除未发布的 WindowColorMode/HDR），
   不让 CI 当第一个编译器；改名/删除界面元素时搜全部引用（含焦点链）。
2. 核心逻辑改动补单元测试（`kotlin-tv/core/src/test`），尤其是修过的
   回归（如横幅叠加、热度空白），测试进 `:core:test` 随门禁运行。
3. 推送后盯两个工作流：Verify 与 Build and release 都成功才算发布；
   中间轮次的失败邮件要在交付时说明，不是新故障。
4. 发布后核对 Release APK：版本号/versionCode 递增、SHA-256 与
   update.json 一致、权限无新增（或已说明）、同签名可覆盖安装。
5. 更新记录（版本更新历史）加本版条目，日期为发布日；不编造数据，
   本机功能与云端功能如实标注。
6. 交付时给电视逐项验证清单（按需求编号），等用户实机反馈；
   未验证项如实说未验证，不声称已修复。

## 不发布的情况

- 任一测试/lint/构建失败：先修，不绕过、不禁用检查、不删测试凑绿。
- 上游界面测试（`:app:testDebugUnitTest`）断言改版前界面，已移出
  流水线但文件保留，原因见 Verify 工作流注释；其余检查不许移出。
