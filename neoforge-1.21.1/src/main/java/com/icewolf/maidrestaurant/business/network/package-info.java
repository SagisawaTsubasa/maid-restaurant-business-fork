/**
 * 网络契约中立层（WP5——V4.1 package-info 直迁裁形）——fork 自有 wire 载荷结构单源：
 * 不依赖 adapter/domain/presentation 任何一层（三层依赖单向之外的契约底座——顶层包人人
 * 可引、不自引人）。payload 定义在此、注册在 adapter.network（CollectNetwork）、client
 * 状态消费在 adapter/client（CollectBarClient——F-9333 迁移）。
 */
package com.icewolf.maidrestaurant.business.network;
