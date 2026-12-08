package com.icewolf.maidrestaurant.business.domain;

/**
 * 工作线 12 键（V5 直迁自 V4.1 冻结树 6b26e71 domain/LineKind——0.4 全键集合=10 fork 线键
 * +2 本体线键；G#9 十线覆盖=厨师 4+侍者 6）。
 *
 * <p>V5 订正（定稿批 2026-11-26）：工作顺序表已砍除——V4.1 javadoc「枚举常量序=默认工作
 * 顺序表」与 {@code WorkOrder} 优先级面不入 V5，枚举常量序无优先级语义；等级闸同步砍除
 * （⑩，LineGates 退役）后 {@link GateKind} 仅作线属性档位标记保留（V5 无闸消费面，
 * WP6 行为类按需取用）。</p>
 *
 * <p>本批（WP3 账本四账）消费面=仅 {@link Job} 值域：ShopLedger.writeOrderAttribute
 * 责任职业单源值域校验+R2-fixb 主题九 {@link Job#isJobWire} 值域白名单（写面/装载面
 * 两消费点，chef/waiter 字面量唯一源在 domain——R18 值域单源）。全键表真实
 * 消费者=WP6 行为任务（接单/接待/装盘/打包）线裁键。</p>
 */
public enum LineKind {

    /** 迎宾（含玩家点单桌分支）——侍者。 */
    GREET("迎宾", Job.WAITER, GateKind.AUTO),
    /** 选纸入台——厨师。 */
    FETCH_ORDER("选纸入台", Job.CHEF, GateKind.AUTO),
    /** 烹饪（本体线，只读占位——备料/烹制/取成品=本体原生段随烹饪请求走）。 */
    COOK("烹饪", Job.VANILLA, GateKind.COOK),
    /** 堂食服务线（装盘→送桌→吃完→收脏盘进背包）——侍者。 */
    DINE_SERVICE("堂食服务线", Job.WAITER, GateKind.DELIVERY),
    /** 打包配送线（打包装袋→送玩家点单桌/塞速递站）——侍者。 */
    PACK_DELIVERY("打包配送线", Job.WAITER, GateKind.DELIVERY),
    /** 落成品（烹饪完成事件派生：背包→纸绑操作台/冰箱）——厨师。 */
    DROP_PRODUCT("落成品", Job.CHEF, GateKind.NONE),
    /** 洗碗线（背包脏盘≥下限→投洗碗机→机洗→取净盘→归餐盘架）——侍者。 */
    DISHWASH("洗碗线", Job.WAITER, GateKind.DISHWASH),
    /** 包装架补货——侍者。 */
    RESTOCK("包装架补货", Job.WAITER, GateKind.NONE),
    /** 预制保库存（本体线，只读占位——圈末巡检单一来源）。 */
    PRECOOK("预制保库存", Job.VANILLA, GateKind.PRECOOK),
    /** 成品上架（搬运任务的厨师特例：冰箱现成成品插台不重做）——厨师。 */
    STOCK_PRODUCT("成品上架", Job.CHEF, GateKind.NONE),
    /** 过期处置-厨师（NPC/外卖单覆盖面）——厨师。 */
    DISPOSE_CHEF("过期处置-厨师", Job.CHEF, GateKind.NONE),
    /** 过期处置-侍者（玩家单覆盖面）——侍者。 */
    DISPOSE_WAITER("过期处置-侍者", Job.WAITER, GateKind.NONE);

    /** 承载职业（VANILLA=本体线，fork 不派发——wireName=null 不匹配任何候选）。 */
    public enum Job {
        CHEF("chef"), WAITER("waiter"), VANILLA(null);

        private final String wireName;

        Job(String wireName) {
            this.wireName = wireName;
        }

        /** 职业判定串（R18 值域单源；VANILLA=null）。 */
        public String wireName() {
            return wireName;
        }

        /**
         * 职业串值域白名单（R2-fixb 主题九单源化：字面量唯一源在本枚举，写面
         * {@code ShopLedger.writeOrderAttribute} 与装载白名单 {@code OrderAttributeTable}
         * 两消费点同判——R18 判据复制防）。VANILLA（null wireName）不入账。
         */
        public static boolean isJobWire(String v) {
            return CHEF.wireName.equals(v) || WAITER.wireName.equals(v);
        }
    }

    /** 线属性档位标记（⑩等级闸砍除后 V5 无闸消费面——WP6 行为类按需取用）。 */
    public enum GateKind {
        AUTO, COOK, DELIVERY, DISHWASH, PRECOOK, NONE
    }

    private final String zh;
    private final Job job;
    private final GateKind gate;

    LineKind(String zh, Job job, GateKind gate) {
        this.zh = zh;
        this.job = job;
        this.gate = gate;
    }

    /** 中文显示名（日志/失败原因区）。 */
    public String zhName() {
        return zh;
    }

    /** 承载职业。 */
    public Job job() {
        return job;
    }

    /** 线属性档位标记。 */
    public GateKind gate() {
        return gate;
    }

    /** 本体线判定（fork 不派发本体线）。 */
    public boolean isVanilla() {
        return job == Job.VANILLA;
    }
}
