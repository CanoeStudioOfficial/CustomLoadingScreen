package alexiil.mc.mod.load.world;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiDownloadTerrain;
import net.minecraft.client.gui.GuiScreen;

import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import alexiil.mc.mod.load.CustomLoadingScreen;

/** Swaps the vanilla in-game loading screens for the ones that draw {@link WorldLoadingBackground}. */
@SideOnly(Side.CLIENT)
public class WorldLoadingScreenHandler {

    private int loadingScreenWidth = -1;
    private int loadingScreenHeight = -1;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onGuiOpen(GuiOpenEvent event) {
        if (!CustomLoadingScreen.worldLoadingScreen) {
            return;
        }

        GuiScreen gui = event.getGui();

        // GuiDownloadTerrain is always created inline, so replacing it here cannot orphan an existing reference.
        // GuiScreenWorking is intentionally NOT replaced: callers (resource pack downloads) keep their own
        // reference, so its background is swapped by ClsTransformer instead.
        if (gui instanceof GuiDownloadTerrain && !(gui instanceof GuiDownloadTerrainOverride)) {
            event.setGui(new GuiDownloadTerrainOverride());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        ensureLoadingScreenRenderer(Minecraft.getMinecraft());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        ensureLoadingScreenRenderer(Minecraft.getMinecraft());
    }

    /**
     * Minecraft creates the vanilla renderer in its constructor and in resize(), so this reclaims it whenever the
     * window size changes.
     */
    private void ensureLoadingScreenRenderer(Minecraft minecraft) {
        if (!CustomLoadingScreen.worldLoadingScreen) {
            return;
        }

        int displayWidth = minecraft.displayWidth;
        int displayHeight = minecraft.displayHeight;

        if (minecraft.loadingScreen instanceof WorldLoadingRenderer) {
            WorldLoadingRenderer current = (WorldLoadingRenderer) minecraft.loadingScreen;
            if (current.matchesDisplaySize(displayWidth, displayHeight)) {
                // Minecraft.resize() already created one through the transformed constructor; adopt it instead of
                // allocating another framebuffer.
                this.loadingScreenWidth = displayWidth;
                this.loadingScreenHeight = displayHeight;
                return;
            }
            current.release();
        }

        if (this.loadingScreenWidth != displayWidth || this.loadingScreenHeight != displayHeight
            || !(minecraft.loadingScreen instanceof WorldLoadingRenderer)) {
            minecraft.loadingScreen = new WorldLoadingRenderer(minecraft);
            this.loadingScreenWidth = displayWidth;
            this.loadingScreenHeight = displayHeight;
        }
    }
}
