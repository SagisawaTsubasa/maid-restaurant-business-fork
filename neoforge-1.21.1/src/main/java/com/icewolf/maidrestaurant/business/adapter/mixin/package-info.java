/**
 * mixin 注入面（R7 整包禁区）：本包=mixin 配置声明包，禁留非 mixin 类——凡被
 * maid_restaurant_business.mixins.json 声明的包整包只能放 @Mixin 类（放普通类=生产
 * 形态类变换失败=服端启动崩）。新 mixin 落本包须同步：①mixins.json mixins/client 数组
 * ②对应宿主锚点 javap/反编译实证 ③注册面=selfCheck 结构锚（Wp2 钉P3 仅守首件 mixin
 * 与包声明——R2-fix T7/F-8262 文书对齐；Wp5 mixins 件数精确集钉 P8f2 已于 055d 退役=
 * 用户裁砍钉口径 2026-12-05，mixin 完整性由 runServer distinct Mixing 门承担）。
 */
package com.icewolf.maidrestaurant.business.adapter.mixin;
