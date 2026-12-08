/**
 * fork 行为类包（结构树 v3「★唯一新包 adapter/behavior」；WP6 落位）。
 *
 * <p>包纪律：成员=「都是壳，判断逻辑调账房/桥」（wiki 0.5.2 结构树标注）——继承前置
 * MaidCheckRateTask 节流基类（0.5.6 采纳账 CheckRate 三件白拿），挂载=TaskChef/
 * TaskWaiter {@code createBrainTasks} mixin 注入（0.5.8 ⑫；DS I-9）。依赖规矩①
 * （跑腿层单向）：本包属 adapter 跑腿层——可调 domain 端口与 compat 桥，禁被上层反向
 * import；业务判定不在本层展开（OrderScore 挑纸分/CountertopAutomationApi 判齐/
 * captureAtCounter 翻译单点均外调）。</p>
 *
 * <p>已落位（WP6 主题 2/3+WP4' 勘误批）：ChefTakeOrderTask（厨师·接单）、WaiterPlateTask（侍者·
 * 装盘）、WaiterRestockTask（侍者·包装架补货=D④）、DisposeOrderTask（过期纸处置=厨师+侍者
 * 双族挂载，V4.1 fork8 回收链直迁裁形——F-9147 stop-gap 兑现）。已落位（WP12+R1-fix 订正）:
 * WaiterGreetTask（接待——两段机+绑店权威，本批 R1-fix 订正）/WaiterCollectTask（收盘——
 * 机锚圈扫）/WaiterDishwashTask（洗碗两相）/minPlatesToWashOf 消费点（洗碗下限 D③）。
 * 断点待落（后续主题，续作门在册）：WaiterPackTask（打包——速递站=WP7 块依赖+
 * V2DeliveryBehavior 送包裹腿回植；打包面不入本注=OTC 原生链承载 WP11 腿②定谳维持）。</p>
 */
package com.icewolf.maidrestaurant.business.adapter.behavior;
