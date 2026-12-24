package com.generatorlab.standalone.mixin;

import com.generatorlab.standalone.StandaloneNoiseTab;
import net.minecraft.client.gui.components.tabs.MenuTabBar;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Adds the standalone vanilla create-world noise page. */
@Mixin(CreateWorldScreen.class)
public class StandaloneCreateWorldScreenMixin {
    @Redirect(method = "init",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/components/tabs/MenuTabBar$Builder;addTabs([Lnet/minecraft/client/gui/components/tabs/Tab;)Lnet/minecraft/client/gui/components/tabs/MenuTabBar$Builder;"))
    private MenuTabBar.Builder glab$addNoiseTab(MenuTabBar.Builder builder, Tab[] tabs) {
        return builder.addTabs(tabs).addTab(new StandaloneNoiseTab());
    }
}
