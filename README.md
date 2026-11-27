# 女仆餐厅：营业中 · Maid Restaurant: Business (V5.0 桥梁版)

> 车万女仆（Touhou Little Maid）× 女仆餐厅（Maid Restaurant）× 下单了（Order to Cook）三方联动附属。V5.0=注入形态桥梁：让女仆真正经营一家装备 OTC 设备的餐厅——营业总开关、特殊订单纸、铃单真 OTC 单付费线、账本四账、侍者全链（含洗碗/收盘/补货）。

A Touhou Little Maid × Maid Restaurant × Order to Cook bridge addon (V5.0, injection form): maids run a restaurant equipped with Order to Cook machines.

## V5.0 形态（注入，2026-11-26 终裁）

- 前置 maid_restaurant [0.5.2,) / OTC ordertocook [1.3.6,) / TLM [1.5.3,) 全为 mandatory 运行时依赖；本模组=独立模组，通过前置公开 API + mixin 注入扩展前置能力，零源码吸收（「上游」一词废止：女仆餐厅=前置非上游）。
- 森罗物语：厨房不声明依赖（2026-11-27 裁：森罗=女仆餐厅的前置，依赖意图由前置自身声明传导）；`libs/` 内 kaleidoscopecookery-1.6.0 jar 仅为 runtime 素材。
- 架构=三层+组合根：门面 presentation / 跑腿 adapter / 账房 domain 单向依赖，账房禁碰前置/OTC/TLM；mixin 补丁收口跑腿层+GUI/client 两类例外。设计权威=wiki 0.5 章。

## 目录

| 目录 | MC 版本 | 加载器 | 状态 |
|---|---|---|---|
| `neoforge-1.21.1/` | 1.21.1 | NeoForge 21.1+ | V5.0 净基线施工中（WP0 基座） |

- 版本号由 `neoforge-1.21.1/gradle.properties` 的 `mod_version` 管理（V5.0=0.5.0），`neoforge.mods.toml` / `pack.mcmeta` 经 `processResources` 占位符注入，代码零硬编码版本。
- 前置/OTC/TLM/geckolib/森罗 jar 走 `neoforge-1.21.1/libs/` 本地件，compile 接线=`build.gradle` `files(...)` 精确白名单（名单外一律不进 classpath）；升级依赖须与 `neoforge.mods.toml` versionRange 联动改两处。
- 功能特性节随 WP 面落地渐进回填（净基线时点=零注册零 mixin 入口 stub）。

## 分支与代际（R24 版本分离）

- `v5.0-neo`=V5.0 净基线施工线（纯 V5 文件，本 README 所在树）。
- `v5-bridge-neo`=V4.1 冻结参照（6ce0563）；`backup/v5-beta-wip-20261127`=前次 WP0+α 施工全史（参照蓝本）；其余 `backup/*`=各历史恢复点。

## 开发

- 构建：`neoforge-1.21.1/` 下 `gradlew.bat build`（Java 21；NeoForge 21.1.251 与生产部署对齐）。
- 无头验证：`gradlew.bat runServer`（净世界零本侧红字为 WP 门判据）。
