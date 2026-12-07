package com.pixelmc.hub;

import com.pixelmc.hub.client.ClientBootstrap;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(PixelMCHub.MOD_ID)
public final class PixelMCHub {
    public static final String MOD_ID = "pixelmc_hub";

    public PixelMCHub() {
        HubSounds.register(FMLJavaModLoadingContext.get().getModEventBus());
        com.pixelmc.hub.network.HubNetwork.initialize();
        com.pixelmc.hub.network.HubAvatarBridge.initialize();
        DistExecutor.safeRunWhenOn(Dist.CLIENT, () -> ClientBootstrap::initialize);
    }
}
