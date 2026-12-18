package com.qiqi.li.logging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 模块命名的 Logger 集合 —— 纯命名，无封装：输出行为（级别 / appender）由 log4j2 配置决定。
 *
 * <p>名字固定为 {@code living_item.<模块>}，是「按模块过滤 / 调级」的配置锚点，且不随类重命名漂移；
 * 对照 {@code LogUtils.getLogger()} 以调用类全名为 logger 名。约定（选模块 / 级别 / 限频 / 排查开关）
 * 见 docs/guides/logging.md。日志级别 / 限频见 {@code FailureThrottle}（高频告警必须走它）。</p>
 * <p>
 * Logger 名称：
 * <ul>
 *   <li>{@code living_item.perf} - 性能指标</li>
 *   <li>{@code living_item.teleport} - 传送事件</li>
 *   <li>{@code living_item.container} - 容器操作 / 传输 / 槽位原语</li>
 *   <li>{@code living_item.map} - 地图事件</li>
 *   <li>{@code living_item.ender} - 末影箱/通道</li>
 *   <li>{@code living_item.mixin} - Mixin 调试</li>
 *   <li>{@code living_item.general} - 通用 / 生命周期</li>
 * </ul>
 */
public final class ModLog {

    public static final Logger PERF      = LoggerFactory.getLogger("living_item.perf");
    public static final Logger TELEPORT  = LoggerFactory.getLogger("living_item.teleport");
    public static final Logger CONTAINER = LoggerFactory.getLogger("living_item.container");
    public static final Logger MAP       = LoggerFactory.getLogger("living_item.map");
    public static final Logger ENDER     = LoggerFactory.getLogger("living_item.ender");
    public static final Logger MIXIN     = LoggerFactory.getLogger("living_item.mixin");
    public static final Logger GENERAL   = LoggerFactory.getLogger("living_item.general");

    private ModLog() {}
}