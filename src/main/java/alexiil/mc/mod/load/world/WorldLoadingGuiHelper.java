package alexiil.mc.mod.load.world;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import alexiil.mc.mod.load.CustomLoadingScreen;

/**
 * Draws {@link WorldLoadingBackground} behind vanilla GUIs whose code is injected by {@code ClsTransformer}.
 *
 * <p>Vanilla {@link net.minecraft.client.gui.GuiScreenWorking} is kept as-is instead of being replaced, because
 * callers such as resource pack downloads hold their own reference and would stop updating a swapped screen.</p>
 */
@SideOnly(Side.CLIENT)
public final class WorldLoadingGuiHelper {

    private WorldLoadingGuiHelper() {}

    /** Called wherever {@code GuiScreenWorking.drawScreen} would draw its default dark background. */
    public static void drawWorkingBackground(GuiScreen screen) {
        if (screen == null || !CustomLoadingScreen.worldLoadingScreen) {
            if (screen != null) {
                screen.drawDefaultBackground();
            }
            return;
        }

        WorldLoadingBackground.render(Minecraft.getMinecraft(), screen.width, screen.height);
        // Vanilla draws "Working..." at y=70 and "stage n%" at y=90. Shift those two lines into the middle so the
        // layout matches the other world loading screens.
        GlStateManager.translate(0.0F, screen.height / 2 - 90.0F, 0.0F);
    }
}
