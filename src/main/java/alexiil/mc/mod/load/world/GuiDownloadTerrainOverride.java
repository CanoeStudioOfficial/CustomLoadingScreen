package alexiil.mc.mod.load.world;

import net.minecraft.client.gui.GuiDownloadTerrain;
import net.minecraft.client.resources.I18n;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Terrain-download screen shown when joining a world, using {@link WorldLoadingBackground}. */
@SideOnly(Side.CLIENT)
public class GuiDownloadTerrainOverride extends GuiDownloadTerrain {

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        WorldLoadingBackground.render(this.mc, this.width, this.height);
        this.drawCenteredString(this.fontRenderer, WorldLoadingBackground.getAnimatedLoadingText(), this.width / 2,
            this.height / 2 - 12, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer, I18n.format("multiplayer.downloadingTerrain"), this.width / 2,
            this.height / 2 + 4, 0xFFFFFF);
    }
}
