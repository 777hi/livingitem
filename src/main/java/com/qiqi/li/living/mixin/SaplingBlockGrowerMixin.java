package com.qiqi.li.living.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.qiqi.li.living.domain.sapling.GrowerAccess;

import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.grower.TreeGrower;

/**
 * 读出 {@code SaplingBlock.treeGrower}（protected final）—— 原版没有公开 getter。
 *
 * <p>成功与否是**响的**：字段若在版本升级中消失，mixin 在启动期报错，而不是安静地少认一种树苗。
 * 单元测试环境不加载 mixin，{@link GrowerAccess} 会自动退回反射。</p>
 */
@Mixin(SaplingBlock.class)
public interface SaplingBlockGrowerMixin extends GrowerAccess.SaplingSource {

    @Override
    @Accessor("treeGrower")
    TreeGrower living_item$treeGrower();
}
