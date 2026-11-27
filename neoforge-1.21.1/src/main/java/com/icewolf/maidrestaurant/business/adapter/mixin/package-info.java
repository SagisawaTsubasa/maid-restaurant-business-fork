/**
 * mixin 注入面（R7 整包禁区）：本包=mixin 配置声明包，禁留非 mixin 类——凡被
 * maid_restaurant_business.mixins.json 声明的包整包只能放 @Mixin 类（放普通类=生产
 * 形态类变换失败=服端启动崩）。新 mixin 落本包须同步：①mixins.json mixins/client 数组
 * ②对应宿主锚点 javap/反编译实证 ③SelfCheckV5Wp2 钉P3 注册面钉。
 */
package com.icewolf.maidrestaurant.business.adapter.mixin;
