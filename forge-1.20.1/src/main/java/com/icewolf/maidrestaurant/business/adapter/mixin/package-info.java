/**
 * mixin 注入面（R7 整包禁区）：本包=mixin 配置声明包，禁留非 mixin 类——凡被
 * maid_restaurant_business.mixins.json 声明的包整包只能放 @Mixin 类（放普通类=生产
 * 形态类变换失败=服端启动崩）。新 mixin 落本包须同步四件：①mixins.json mixins/client
 * 数组；②jar/jarJar manifest MixinConfigs 声明（build.gradle——Forge 47 无 mods.toml
 * [[mixins]] 支持，声明面=MANIFEST 属性，SelfCheckV5Wp2 钉P3 计数臂守双声明）；
 * ③对应宿主锚点 javap 实证（前置/OTC Forge jar 直读，禁引 Neo 反编译行号〔D2/D3 线差，
 * src-maid_restaurant-0.5.2 目录实为 1.21.1 前置〕）；④SelfCheckV5Wp2 钉P3 注册面钉。
 */
package com.icewolf.maidrestaurant.business.adapter.mixin;
