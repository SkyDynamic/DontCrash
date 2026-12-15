package io.github.skydynamic.dontcrash.mc.mixin;

import net.minecraft.client.gui.screens.TitleScreen;

import io.github.skydynamic.dontcrash.mc.DontCrashClient;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public class TitleScreenMixin {
    @Inject(method = "init()V", at = @At("TAIL"))
    private void dontcrash$showReports(CallbackInfo info) {
        DontCrashClient.onTitleScreen();
    }
}
