package alexiil.mc.mod.load.world;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenWorking;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** World-loading screen ("Loading world") that uses {@link WorldLoadingBackground}. */
@SideOnly(Side.CLIENT)
public class GuiWorkingOverride extends GuiScreenWorking {

    private String title = "";
    private String stage = "";
    private int progress;
    private boolean doneWorking;

    @Override
    public void displaySavingString(String message) {
        this.resetProgressAndMessage(message);
    }

    @Override
    public void resetProgressAndMessage(String message) {
        this.title = message;
        this.displayLoadingString("Working...");
    }

    @Override
    public void displayLoadingString(String message) {
        this.stage = message;
        this.setLoadingProgress(0);
    }

    @Override
    public void setLoadingProgress(int progress) {
        this.progress = progress;
    }

    @Override
    public void setDoneWorking() {
        this.doneWorking = true;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (this.doneWorking) {
            if (!this.mc.isConnectedToRealms()) {
                this.mc.displayGuiScreen((GuiScreen) null);
            }
            return;
        }

        WorldLoadingBackground.render(this.mc, this.width, this.height);
        int textY = this.height / 2 - 20;
        this.drawCenteredString(this.fontRenderer, WorldLoadingBackground.getAnimatedLoadingText(), this.width / 2,
            textY, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer, this.stage.isEmpty() ? this.title : this.stage, this.width / 2,
            textY + 16, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer, this.progress + "%", this.width / 2, textY + 32, 0xFFFFFF);
    }
}
