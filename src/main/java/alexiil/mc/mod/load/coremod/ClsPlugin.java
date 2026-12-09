package alexiil.mc.mod.load.coremod;

import java.io.File;
import java.util.Map;

import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;

import alexiil.mc.mod.load.Translation;

@IFMLLoadingPlugin.MCVersion("1.12.2")
@IFMLLoadingPlugin.TransformerExclusions({ "alexiil.mc.mod.load.coremod" })
@IFMLLoadingPlugin.SortingIndex(Integer.MAX_VALUE - 80)
public class ClsPlugin implements IFMLLoadingPlugin {
    @Override
    public String[] getASMTransformerClass() {
        return new String[] { ClsTransformer.class.getName() };
    }

    @Override
    public String getModContainerClass() {
        return null;
    }

    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> data) {
        warmUpAngelicaGlClasses();
        if (!Translation.scanUrlsForTranslations()) {
            File coremodLocation = (File) data.get("coremodLocation");
            if (coremodLocation == null) {
                coremodLocation = new File("./../bin/");
            }
            // Assume this is a dev environment, and that the build dir is in bin, and the test dir has the same parent
            // as
            // the bin dir...
            Translation.scanFileForTranslations(coremodLocation);
        }
        Translation.setTranslator();
    }

    @Override
    public String getAccessTransformerClass() {
        return null;
    }

    /** Works around a class loading race between the splash thread and the main thread when Angelica's GL state
     * manager lazily defines its streaming classes. Defining them here, before the splash thread starts, avoids the
     * ConcurrentModificationException inside ChickenASM that would otherwise crash the splash thread. */
    private static void warmUpAngelicaGlClasses() {
        String[] classNames = {
            "com.gtnewhorizons.angelica.glsm.GLStateManager",
            "com.gtnewhorizons.angelica.glsm.GLSMDraws",
            "com.gtnewhorizons.angelica.glsm.GLSMBuffers",
            "com.gtnewhorizons.angelica.glsm.ffp.FfpExtendedAttribs",
            "com.gtnewhorizons.angelica.glsm.ffp.FfpExtendedAttribs$Key",
            "com.gtnewhorizons.angelica.glsm.streaming.GlStreamingRing",
            "com.gtnewhorizons.angelica.glsm.streaming.PersistentStreamingBuffer",
            "com.gtnewhorizons.angelica.glsm.streaming.TessellatorStreamingDrawer"
        };
        ClassLoader loader = ClsPlugin.class.getClassLoader();
        for (String name : classNames) {
            try {
                // Only define the class (running transformers); do not run any static initialiser that may need a GL
                // context.
                Class.forName(name, false, loader);
            } catch (Throwable ignored) {
                // Angelica (or one of these classes) is not installed; nothing to do.
            }
        }
    }
}
