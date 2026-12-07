/* SPDX-License-Identifier: Apache-2.0 */
package com.pixelmc.hub;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Custom Chinese acoustic sound events for the fortune-slip reveal ritual. */
public final class HubSounds {
    private static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, PixelMCHub.MOD_ID);

    public static final RegistryObject<SoundEvent> FORTUNE_PAPER_SLIDE =
            register("fortune.paper_slide");
    public static final RegistryObject<SoundEvent> FORTUNE_UNSEAL_SUPREME =
            register("fortune.unseal_supreme");
    public static final RegistryObject<SoundEvent> FORTUNE_UNSEAL_CALM =
            register("fortune.unseal_calm");
    public static final RegistryObject<SoundEvent> FORTUNE_SEAL_STAMP =
            register("fortune.seal_stamp");

    private HubSounds() {}

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUND_EVENTS.register(
                name,
                () ->
                        SoundEvent.createVariableRangeEvent(
                                new ResourceLocation(PixelMCHub.MOD_ID, name)));
    }

    public static void register(IEventBus modBus) {
        SOUND_EVENTS.register(modBus);
    }
}
