package dev.andriy.akm;

import dev.andriy.akm.registry.ModItems;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(AKMMod.MOD_ID)
public class AKMMod {
    public static final String MOD_ID = "akm";

    public AKMMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModItems.register(modEventBus);
    }
}
