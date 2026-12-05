/**
 * 呈现层（三层之门面层 presentation——结构树 v3「玩家看的」）——WP5 装收款栏（A 路线
 * OTC 打单机 GUI 注入的 client 面；F-9333 该件迁 adapter/client 后本包暂空——层定义
 * 保留作后续 client 门面件落位锚）。依赖规则：只读领域状态投影、转递玩家命令（经
 * network 中立包→adapter 注册面），不产生业务决策；不 import adapter/domain 内部
 * （network 顶层契约包除外）。看板/公示栏=缓建（⑯定案）随 WP7 落位。
 */
package com.icewolf.maidrestaurant.business.presentation;
